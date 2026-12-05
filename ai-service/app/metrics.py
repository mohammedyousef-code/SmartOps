from prometheus_client import Counter, Histogram

LLM_REQUESTS = Counter("smartops_llm_requests_total", "Appels au fournisseur LLM", ["provider", "purpose", "outcome"])
LLM_TOKENS = Counter("smartops_llm_tokens_total", "Tokens consommés", ["provider", "kind"])
LLM_LATENCY = Histogram("smartops_llm_latency_seconds", "Latence des appels LLM", ["provider"])
ANALYSES = Counter("smartops_ticket_analyses_total", "Analyses de tickets", ["source"])
RAG_QUERIES = Counter("smartops_rag_queries_total", "Questions documentaires", ["outcome"])
EVENTS_HANDLED = Counter("smartops_events_handled_total", "Événements consommés", ["event_type", "outcome"])
