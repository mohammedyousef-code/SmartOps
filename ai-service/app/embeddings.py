import hashlib
import math
from collections import Counter
from typing import Protocol

import httpx

from app.config import Settings
from app.text import tokens


class EmbeddingUnavailable(Exception):
    """Le service d'embeddings est indisponible : recherche vectorielle impossible, le reste continue."""


class Embedder(Protocol):
    dimensions: int

    def embed(self, texts: list[str]) -> list[list[float]]: ...


class HashingEmbedder:
    """Embeddings lexicaux locaux (« hashing trick »), sans clé API ni modèle à télécharger.

    Chaque mot (et chaque paire de mots) est projeté sur une dimension par hachage, pondéré par 1 + log(fréquence),
    puis le vecteur est normalisé. La similarité reflète le vocabulaire commun (pas le sens) : suffisant pour retrouver
    des passages de documentation technique, et utilisable hors ligne. Un vrai modèle d'embeddings s'active via
    EMBEDDING_PROVIDER=openai_compatible.
    """

    def __init__(self, dimensions: int = 384):
        self.dimensions = dimensions

    def embed(self, texts: list[str]) -> list[list[float]]:
        return [self._embed_one(text) for text in texts]

    def _embed_one(self, text: str) -> list[float]:
        words = tokens(text)
        features = Counter(words)
        features.update(f"{a}_{b}" for a, b in zip(words, words[1:]))
        vector = [0.0] * self.dimensions
        for feature, count in features.items():
            digest = hashlib.md5(feature.encode("utf-8")).digest()
            index = int.from_bytes(digest[:4], "big") % self.dimensions
            sign = 1.0 if digest[4] % 2 == 0 else -1.0
            vector[index] += sign * (1.0 + math.log(count))
        norm = math.sqrt(sum(v * v for v in vector))
        return [v / norm for v in vector] if norm else vector


class OpenAICompatibleEmbedder:
    """API « /embeddings » compatible OpenAI (clé et modèle fournis par variables d'environnement)."""

    def __init__(self, base_url: str, api_key: str, model: str, dimensions: int, timeout: float = 20.0,
                 client: httpx.Client | None = None):
        self.dimensions = dimensions
        self._model = model
        self._url = base_url.rstrip("/") + "/embeddings"
        self._headers = {"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"}
        self._client = client or httpx.Client(timeout=timeout)

    def embed(self, texts: list[str]) -> list[list[float]]:
        vectors: list[list[float]] = []
        for start in range(0, len(texts), 64):
            batch = texts[start:start + 64]
            try:
                response = self._client.post(self._url, headers=self._headers, json={"model": self._model, "input": batch})
                response.raise_for_status()
                data = sorted(response.json()["data"], key=lambda item: item["index"])
            except (httpx.HTTPError, KeyError, ValueError, TypeError) as exc:
                raise EmbeddingUnavailable(f"Service d'embeddings indisponible ({type(exc).__name__})") from exc
            vectors.extend(item["embedding"] for item in data)
        return vectors


def build_embedder(settings: Settings) -> Embedder:
    if settings.embedding_provider == "openai_compatible" and settings.embedding_api_key:
        return OpenAICompatibleEmbedder(settings.embedding_base_url, settings.embedding_api_key,
                                        settings.embedding_model, settings.embedding_dimensions)
    return HashingEmbedder(settings.embedding_dimensions)
