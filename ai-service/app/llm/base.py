from dataclasses import dataclass
from typing import Protocol


@dataclass
class LLMResult:
    text: str
    prompt_tokens: int = 0
    completion_tokens: int = 0


class LLMError(Exception):
    """Erreur de base du fournisseur LLM."""


class TransientLLMError(LLMError):
    """Timeout, 429, 5xx, connexion impossible : un nouvel essai a un sens."""


class PermanentLLMError(LLMError):
    """Clé invalide, requête refusée... : inutile de réessayer."""


class LLMUnavailable(LLMError):
    """Le fournisseur est indisponible (après essais, circuit ouvert ou non configuré). L'appelant doit se replier."""


class LLMProvider(Protocol):
    name: str
    model: str

    def complete(self, system: str, user: str, *, json_mode: bool = False, max_tokens: int = 700) -> LLMResult: ...
