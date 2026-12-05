import pytest

from app.llm.base import LLMResult, LLMUnavailable, PermanentLLMError, TransientLLMError
from app.llm.providers import FakeProvider, NoProvider
from app.llm.resilient import CircuitBreaker, ResilientLLM, UsageRecord


class Flaky:
    name, model = "flaky", "m1"

    def __init__(self, errors, result=None):
        self.errors, self.calls = list(errors), 0
        self.result = result or LLMResult("ok", 10, 5)

    def complete(self, system, user, *, json_mode=False, max_tokens=700):
        self.calls += 1
        if self.errors:
            raise self.errors.pop(0)
        return self.result


def llm(provider, retries=2, threshold=3, clock=None, records=None):
    return ResilientLLM(provider, retries, CircuitBreaker(threshold, 30.0, clock or (lambda: 0.0)),
                        (records.append if records is not None else None), sleep=lambda _s: None)


def test_transient_errors_are_retried_then_succeed():
    provider = Flaky([TransientLLMError("HTTP 503"), TransientLLMError("timeout")])
    assert llm(provider).complete("s", "u", "classification").text == "ok"
    assert provider.calls == 3


def test_gives_up_after_the_retry_limit_with_a_single_error_type():
    provider = Flaky([TransientLLMError("HTTP 503")] * 10)
    with pytest.raises(LLMUnavailable):
        llm(provider, retries=2).complete("s", "u", "analysis")
    assert provider.calls == 3  # 1 essai + 2 réessais, jamais plus


def test_permanent_errors_are_not_retried():
    provider = Flaky([PermanentLLMError("HTTP 401")] * 5)
    with pytest.raises(LLMUnavailable):
        llm(provider).complete("s", "u", "analysis")
    assert provider.calls == 1


def test_circuit_opens_after_consecutive_failures_and_short_circuits_calls():
    provider = Flaky([PermanentLLMError("HTTP 500")] * 10)
    client = llm(provider, threshold=2)
    for _ in range(2):
        with pytest.raises(LLMUnavailable):
            client.complete("s", "u", "analysis")
    assert client.breaker.state == "OPEN" and not client.available
    calls_before = provider.calls
    with pytest.raises(LLMUnavailable, match="Circuit ouvert"):
        client.complete("s", "u", "analysis")
    assert provider.calls == calls_before  # aucun appel réseau tant que le circuit est ouvert


def test_circuit_goes_half_open_then_closes_on_success():
    now = [0.0]
    provider = Flaky([PermanentLLMError("x")] * 2)
    client = llm(provider, threshold=2, clock=lambda: now[0])
    for _ in range(2):
        with pytest.raises(LLMUnavailable):
            client.complete("s", "u", "analysis")
    assert client.breaker.state == "OPEN"
    now[0] = 31.0
    assert client.breaker.state == "HALF_OPEN"
    assert client.complete("s", "u", "analysis").text == "ok"
    assert client.breaker.state == "CLOSED"


def test_failed_probe_in_half_open_state_reopens_the_circuit():
    now = [0.0]
    breaker = CircuitBreaker(2, 30.0, lambda: now[0])
    breaker.record_failure()
    breaker.record_failure()
    now[0] = 31.0
    assert breaker.state == "HALF_OPEN"
    breaker.record_failure()
    assert breaker.state == "OPEN"


def test_token_usage_and_failures_are_recorded():
    records: list[UsageRecord] = []
    provider = Flaky([TransientLLMError("HTTP 429")], LLMResult("ok", 120, 30))
    llm(provider, records=records).complete("s", "u", "rag")
    assert [r.success for r in records] == [False, True]
    assert records[1].prompt_tokens == 120 and records[1].completion_tokens == 30 and records[1].purpose == "rag"
    assert records[0].error == "HTTP 429"


def test_usage_recorder_errors_never_break_a_call():
    def broken(_record):
        raise RuntimeError("base indisponible")

    client = ResilientLLM(FakeProvider("{}"), 1, CircuitBreaker(3, 30.0), broken, sleep=lambda _s: None)
    assert client.complete("s", "u", "analysis").text == "{}"


def test_no_provider_means_unavailable_without_trying():
    client = llm(NoProvider())
    assert not client.configured and not client.available
    with pytest.raises(LLMUnavailable):
        client.complete("s", "u", "analysis")
