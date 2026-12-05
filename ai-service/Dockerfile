FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /srv
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY alembic.ini .
COPY alembic ./alembic
COPY app ./app
RUN useradd --system --uid 1001 appuser && mkdir -p /srv/storage && chown appuser /srv/storage
USER appuser
EXPOSE 8000
HEALTHCHECK --interval=15s --timeout=5s --retries=10 --start-period=40s \
  CMD python -c "import urllib.request,sys; sys.exit(0 if urllib.request.urlopen('http://localhost:8000/health/live', timeout=3).status == 200 else 1)"
# Migrations Alembic puis démarrage ; un seul worker (le consommateur RabbitMQ et le relais outbox tournent dans le processus)
CMD ["sh", "-c", "alembic upgrade head && uvicorn app.main:create_app --factory --host 0.0.0.0 --port 8000"]
