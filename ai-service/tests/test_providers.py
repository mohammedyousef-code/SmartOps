import httpx
import pytest

from app.config import Settings
from app.llm.base import PermanentLLMError, TransientLLMError
from app.llm.providers import AnthropicProvider, NoProvider, OpenAICompatibleProvider, build_provider


def client_for(handler):
    return httpx.Client(transport=httpx.MockTransport(handler))


def test_openai_compatible_request_and_response_parsing():
    seen = {}

    def handler(request: httpx.Request) -> httpx.Response:
        seen["url"], seen["auth"], seen["json"] = str(request.url), request.headers["authorization"], request.read()
        return httpx.Response(200, json={"choices": [{"message": {"content": "bonjour"}}],
                                         "usage": {"prompt_tokens": 12, "completion_tokens": 3}})

    provider = OpenAICompatibleProvider("https://api.example.com/v1/", "sk-test", "model-x", 5, client_for(handler))
    result = provider.complete("système", "question", json_mode=True)
    assert result.text == "bonjour" and (result.prompt_tokens, result.completion_tokens) == (12, 3)
    assert seen["url"] == "https://api.example.com/v1/chat/completions" and seen["auth"] == "Bearer sk-test"
    assert b'"response_format"' in seen["json"] and b'"model-x"' in seen["json"]


def test_anthropic_request_and_response_parsing():
    seen = {}

    def handler(request: httpx.Request) -> httpx.Response:
        seen["headers"] = request.headers
        return httpx.Response(200, json={"content": [{"type": "text", "text": "salut"}], "usage": {"input_tokens": 9, "output_tokens": 2}})

    provider = AnthropicProvider("key", "claude-x", 5, client=client_for(handler))
    result = provider.complete("sys", "user")
    assert result.text == "salut" and (result.prompt_tokens, result.completion_tokens) == (9, 2)
    assert seen["headers"]["x-api-key"] == "key" and seen["headers"]["anthropic-version"] == "2023-06-01"


@pytest.mark.parametrize("status,error", [(429, TransientLLMError), (500, TransientLLMError), (503, TransientLLMError),
                                          (401, PermanentLLMError), (400, PermanentLLMError)])
def test_http_status_classification(status, error):
    provider = OpenAICompatibleProvider("https://x", "k", "m", 5, client_for(lambda r: httpx.Response(status, json={})))
    with pytest.raises(error):
        provider.complete("s", "u")


def test_timeouts_and_network_errors_are_transient():
    def boom(request):
        raise httpx.ConnectTimeout("délai dépassé")

    with pytest.raises(TransientLLMError):
        OpenAICompatibleProvider("https://x", "k", "m", 5, client_for(boom)).complete("s", "u")


def test_malformed_response_is_transient():
    provider = OpenAICompatibleProvider("https://x", "k", "m", 5, client_for(lambda r: httpx.Response(200, json={"oops": 1})))
    with pytest.raises(TransientLLMError):
        provider.complete("s", "u")


def test_provider_selection_from_settings():
    assert isinstance(build_provider(Settings(llm_provider="none")), NoProvider)
    assert isinstance(build_provider(Settings(llm_provider="openai_compatible", llm_api_key="")), NoProvider)  # pas de clé = pas d'appel
    assert build_provider(Settings(llm_provider="openai_compatible", llm_api_key="k")).name == "openai_compatible"
    assert build_provider(Settings(llm_provider="anthropic", llm_api_key="k")).name == "anthropic"
    with pytest.raises(ValueError):
        build_provider(Settings(llm_provider="inconnu", llm_api_key="k"))
