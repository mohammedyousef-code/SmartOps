import asyncio
import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, Response
from prometheus_client import CONTENT_TYPE_LATEST, generate_latest
from sqlalchemy import text
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.api import router
from app.config import Settings, get_settings
from app.container import Container, build_container
from app.messaging import RabbitService

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s [%(name)s] %(message)s")
log = logging.getLogger("smartops.main")


def create_app(settings: Settings | None = None, container: Container | None = None) -> FastAPI:
    settings = settings or get_settings()
    container = container or build_container(settings)

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        task = None
        if settings.messaging_enabled:
            service = RabbitService(settings, container.handler, container.session_factory)
            task = asyncio.create_task(service.run())
        else:
            log.info("RABBITMQ_HOST absent : messagerie désactivée (API seule)")
        yield
        if task:
            task.cancel()
            await asyncio.gather(task, return_exceptions=True)

    app = FastAPI(title="SmartOps AI Service", version="0.1.0", lifespan=lifespan)
    app.state.settings = settings
    app.state.container = container
    app.include_router(router)

    def problem(status: int, title: str, detail, **extra) -> JSONResponse:
        return JSONResponse({"title": title, "status": status, "detail": detail, **extra}, status_code=status,
                            media_type="application/problem+json")

    @app.exception_handler(StarletteHTTPException)
    async def http_error(_: Request, exc: StarletteHTTPException):
        titles = {401: "Authentification requise", 403: "Accès refusé", 404: "Ressource introuvable", 503: "Service temporairement indisponible"}
        return problem(exc.status_code, titles.get(exc.status_code, "Erreur"), exc.detail)

    @app.exception_handler(RequestValidationError)
    async def validation_error(_: Request, exc: RequestValidationError):
        errors = {".".join(str(p) for p in e["loc"][1:]) or str(e["loc"][0]): e["msg"] for e in exc.errors()}
        return problem(422, "Requête invalide", "Certains champs sont invalides", errors=errors)

    @app.get("/health/live", include_in_schema=False)
    def live():
        return {"status": "UP"}

    @app.get("/health", include_in_schema=False)
    def health():
        components: dict = {}
        try:
            with container.engine.connect() as connection:
                connection.execute(text("SELECT 1"))
            components["database"] = "UP"
        except Exception:
            components["database"] = "DOWN"
        components["vectorStore"] = "UP" if container.store.ping() else "DOWN"
        components["llm"] = ("UP" if container.llm.available else "DEGRADED") if container.llm.configured else "NOT_CONFIGURED"
        components["messaging"] = "ENABLED" if settings.messaging_enabled else "DISABLED"
        status = "DOWN" if components["database"] == "DOWN" else ("UP" if components["vectorStore"] == "UP" else "DEGRADED")
        return JSONResponse({"status": status, "components": components}, status_code=503 if status == "DOWN" else 200)

    @app.get("/metrics", include_in_schema=False)
    def metrics():
        return Response(generate_latest(), media_type=CONTENT_TYPE_LATEST)

    return app
