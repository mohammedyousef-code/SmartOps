import logging
import time
from collections.abc import Callable
from dataclasses import dataclass

from app.llm.base import LLMProvider, LLMResult, LLMUnavailable, PermanentLLMError, TransientLLMError
from app.llm.providers import NoProvider
from app.metrics import LLM_LATENCY, LLM_REQUESTS, LLM_TOKENS

log = logging.getLogger("smartops.llm")


@dataclass
class UsageRecord:
    provider: str
    model: str
    purpose: str
    prompt_tokens: int
    completion_tokens: int
    latency_ms: int
    success: bool
    error: str | None = None


class CircuitBreaker:
    """Ouvre le circuit après N échecs consécutifs ; laisse repasser un essai après `reset_seconds` (état semi-ouvert)."""

    def __init__(self, failure_threshold: int, reset_seconds: float, clock: Callable[[], float] = time.monotonic):
        self._threshold = failure_threshold
        self._reset = reset_seconds
        self._clock = clock
        self._failures = 0
        self._opened_at: float | None = None

    @property
    def state(self) -> str:
        if self._opened_at is None:
            return "CLOSED"
        return "HALF_OPEN" if self._clock() - self._opened_at >= self._reset else "OPEN"

    def allow(self) -> bool:
        return self.state != "OPEN"

    def record_success(self) -> None:
        self._failures = 0
        self._opened_at = None

    def record_failure(self) -> None:
        self._failures += 1
        if self._failures >= self._threshold or self.state == "HALF_OPEN":
            self._opened_at = self._clock()


class ResilientLLM:
    """Timeouts (portés par le fournisseur), essais limités avec attente croissante, circuit breaker, suivi des tokens.

    N'expose qu'une erreur à l'appelant : LLMUnavailable, qui déclenche le repli (règles, extraits).
    """

    def __init__(self, provider: LLMProvider, max_retries: int, breaker: CircuitBreaker,
                 usage_recorder: Callable[[UsageRecord], None] | None = None,
                 sleep: Callable[[float], None] = time.sleep, base_delay: float = 0.5):
        self.provider = provider
        self._max_retries = max_retries
        self.breaker = breaker
        self._record = usage_recorder or (lambda _record: None)
        self._sleep = sleep
        self._base_delay = base_delay

    @property
    def configured(self) -> bool:
        return not isinstance(self.provider, NoProvider)

    @property
    def available(self) -> bool:
        """Configuré ET circuit non ouvert (permet d'éviter un appel voué à l'échec)."""
        return self.configured and self.breaker.allow()

    def complete(self, system: str, user: str, purpose: str, *, json_mode: bool = False, max_tokens: int = 700) -> LLMResult:
        if not self.configured:
            raise LLMUnavailable("Aucun fournisseur LLM configuré")
        if not self.breaker.allow():
            LLM_REQUESTS.labels(self.provider.name, purpose, "circuit_open").inc()
            raise LLMUnavailable("Circuit ouvert : fournisseur LLM temporairement suspendu")

        attempts = self._max_retries + 1
        for attempt in range(1, attempts + 1):
            started = time.monotonic()
            try:
                result = self.provider.complete(system, user, json_mode=json_mode, max_tokens=max_tokens)
            except (TransientLLMError, PermanentLLMError) as exc:
                self._finish(purpose, started, None, str(exc))
                permanent = isinstance(exc, PermanentLLMError)
                if permanent or attempt == attempts:
                    self.breaker.record_failure()
                    raise LLMUnavailable(f"Fournisseur LLM indisponible ({exc})") from exc
                log.warning("Appel LLM en échec (essai %d/%d) : %s", attempt, attempts, exc)
                self._sleep(self._base_delay * (2 ** (attempt - 1)))
                continue
            self._finish(purpose, started, result, None)
            self.breaker.record_success()
            return result
        raise LLMUnavailable("Fournisseur LLM indisponible")  # pragma: no cover

    def _finish(self, purpose: str, started: float, result: LLMResult | None, error: str | None) -> None:
        latency = time.monotonic() - started
        provider = self.provider.name
        LLM_LATENCY.labels(provider).observe(latency)
        LLM_REQUESTS.labels(provider, purpose, "success" if error is None else "error").inc()
        if result is not None:
            LLM_TOKENS.labels(provider, "prompt").inc(result.prompt_tokens)
            LLM_TOKENS.labels(provider, "completion").inc(result.completion_tokens)
        try:
            self._record(UsageRecord(provider, self.provider.model, purpose,
                                     result.prompt_tokens if result else 0, result.completion_tokens if result else 0,
                                     int(latency * 1000), error is None, error[:300] if error else None))
        except Exception:  # le suivi ne doit jamais casser un appel
            log.exception("Enregistrement de la consommation LLM impossible")
