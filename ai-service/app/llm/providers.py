from collections.abc import Callable

import httpx

from app.config import Settings
from app.llm.base import LLMProvider, LLMResult, LLMUnavailable, PermanentLLMError, TransientLLMError


def _raise_for_status(response: httpx.Response) -> None:
    if response.status_code == 429 or response.status_code >= 500:
        raise TransientLLMError(f"HTTP {response.status_code}")
    if response.status_code >= 400:
        raise PermanentLLMError(f"HTTP {response.status_code}")


def _post(client: httpx.Client, url: str, headers: dict, payload: dict) -> dict:
    try:
        response = client.post(url, headers=headers, json=payload)
    except (httpx.TimeoutException, httpx.TransportError) as exc:
        raise TransientLLMError(type(exc).__name__) from exc
    _raise_for_status(response)
    try:
        return response.json()
    except ValueError as exc:
        raise TransientLLMError("Réponse non JSON") from exc


class OpenAICompatibleProvider:
    """API « chat/completions » (OpenAI, Mistral, Groq, OpenRouter, Together, Gemini compat., Ollama distant...)."""

    name = "openai_compatible"

    def __init__(self, base_url: str, api_key: str, model: str, timeout: float, client: httpx.Client | None = None):
        self.model = model
        self._url = base_url.rstrip("/") + "/chat/completions"
        self._headers = {"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"}
        self._client = client or httpx.Client(timeout=timeout)

    def complete(self, system: str, user: str, *, json_mode: bool = False, max_tokens: int = 700) -> LLMResult:
        payload: dict = {
            "model": self.model,
            "temperature": 0.2,
            "max_tokens": max_tokens,
            "messages": [{"role": "system", "content": system}, {"role": "user", "content": user}],
        }
        if json_mode:
            payload["response_format"] = {"type": "json_object"}
        data = _post(self._client, self._url, self._headers, payload)
        try:
            text = data["choices"][0]["message"]["content"] or ""
        except (KeyError, IndexError, TypeError) as exc:
            raise TransientLLMError("Réponse inattendue du fournisseur") from exc
        usage = data.get("usage") or {}
        return LLMResult(text, int(usage.get("prompt_tokens", 0)), int(usage.get("completion_tokens", 0)))


class AnthropicProvider:
    """API Messages d'Anthropic (Claude)."""

    name = "anthropic"

    def __init__(self, api_key: str, model: str, timeout: float, base_url: str = "https://api.anthropic.com", client: httpx.Client | None = None):
        self.model = model
        self._url = base_url.rstrip("/") + "/v1/messages"
        self._headers = {"x-api-key": api_key, "anthropic-version": "2023-06-01", "content-type": "application/json"}
        self._client = client or httpx.Client(timeout=timeout)

    def complete(self, system: str, user: str, *, json_mode: bool = False, max_tokens: int = 700) -> LLMResult:
        payload = {"model": self.model, "max_tokens": max_tokens, "temperature": 0.2, "system": system,
                   "messages": [{"role": "user", "content": user}]}
        data = _post(self._client, self._url, self._headers, payload)
        try:
            text = "".join(block.get("text", "") for block in data["content"] if block.get("type") == "text")
        except (KeyError, TypeError, AttributeError) as exc:
            raise TransientLLMError("Réponse inattendue du fournisseur") from exc
        usage = data.get("usage") or {}
        return LLMResult(text, int(usage.get("input_tokens", 0)), int(usage.get("output_tokens", 0)))


class NoProvider:
    """Aucun LLM configuré : le service fonctionne entièrement en mode dégradé (règles + extraits)."""

    name = "none"
    model = "-"

    def complete(self, system: str, user: str, *, json_mode: bool = False, max_tokens: int = 700) -> LLMResult:
        raise LLMUnavailable("Aucun fournisseur LLM configuré")


class FakeProvider:
    """Fournisseur de test / démonstration : réponse fixe ou calculée."""

    name = "fake"
    model = "fake-1"

    def __init__(self, responder: Callable[[str, str], str] | str = "{}"):
        self._responder = responder
        self.calls: list[tuple[str, str]] = []

    def complete(self, system: str, user: str, *, json_mode: bool = False, max_tokens: int = 700) -> LLMResult:
        self.calls.append((system, user))
        text = self._responder(system, user) if callable(self._responder) else self._responder
        return LLMResult(text, prompt_tokens=len(system + user) // 4, completion_tokens=len(text) // 4)


def build_provider(settings: Settings) -> LLMProvider:
    kind = settings.llm_provider.lower()
    if kind in ("", "none"):
        return NoProvider()
    if not settings.llm_api_key and kind != "fake":
        return NoProvider()  # pas de clé : on ne tente aucun appel
    if kind == "openai_compatible":
        return OpenAICompatibleProvider(settings.llm_base_url, settings.llm_api_key, settings.llm_model, settings.llm_timeout_seconds)
    if kind == "anthropic":
        return AnthropicProvider(settings.llm_api_key, settings.llm_model, settings.llm_timeout_seconds)
    if kind == "fake":
        return FakeProvider()
    raise ValueError(f"LLM_PROVIDER inconnu : {settings.llm_provider}")
