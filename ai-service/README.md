# SmartOps — service IA (FastAPI)

Classification des incidents, analyse de tickets, incidents similaires, RAG sur la documentation PDF.
**Le cœur de la plateforme fonctionne sans lui** : s'il est arrêté ou si le fournisseur LLM est indisponible,
les tickets continuent d'être créés et gérés ; l'IA se dégrade (règles + extraits de documents).

## Lancer en local (sans Docker)
```bash
python -m venv .venv && source .venv/bin/activate        # Windows : .venv\Scripts\activate
pip install -r requirements-dev.txt
pytest                                                    # 113 tests
AUTO_CREATE_TABLES=true uvicorn app.main:create_app --factory --port 8000
```

## Configuration (variables d'environnement)
| Variable | Défaut | Rôle |
|---|---|---|
| `DATABASE_URL` | `sqlite:///./ai.db` | MySQL en prod : `mysql+pymysql://smartops_ai:***@mysql:3306/smartops_ai_db` |
| `JWT_PUBLIC_KEY_PATH` | `../backend/user-service/keys/public.pem` | clé PUBLIQUE du user-service |
| `LLM_PROVIDER` | `none` | `none`, `openai_compatible` (OpenAI, Mistral, Groq, OpenRouter…), `anthropic` |
| `LLM_API_KEY` / `LLM_MODEL` / `LLM_BASE_URL` | — | clé jamais exposée au frontend ; sans clé : aucun appel |
| `EMBEDDING_PROVIDER` | `hash` | `hash` (local, sans clé) ou `openai_compatible` (+ `EMBEDDING_API_KEY`, `EMBEDDING_MODEL`) |
| `VECTOR_STORE` | `sql` | `sql` (dans MySQL), `chroma` (conteneur ChromaDB), `memory` (tests) |
| `RABBITMQ_HOST` | vide | vide = messagerie désactivée (API seule) |

## Endpoints (via la gateway)
`POST /ai/classify` · `GET /ai/tickets/{id}/analysis` · `POST /ai/rag/query` · `GET|POST /documents` · `DELETE /documents/{id}` ·
`GET /ai/usage` · `/health`, `/health/live`, `/metrics` (Prometheus)
