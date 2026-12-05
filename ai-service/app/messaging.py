"""Glue aio-pika : consommation de ai.ticket-created (retries puis DLQ) et relais de l'outbox vers smartops.events."""
import asyncio
import logging

import aio_pika

from app.config import Settings
from app.events import EXCHANGE, QUEUE, TicketCreatedHandler, parse_envelope, relay_once

log = logging.getLogger("smartops.messaging")


class AmqpPublisher:
    def __init__(self, exchange: aio_pika.abc.AbstractExchange):
        self._exchange = exchange

    async def publish(self, routing_key: str, body: bytes, message_id: str, correlation_id: str | None) -> None:
        message = aio_pika.Message(body=body, content_type="application/json", message_id=message_id,
                                   correlation_id=correlation_id, delivery_mode=aio_pika.DeliveryMode.PERSISTENT)
        await self._exchange.publish(message, routing_key=routing_key)  # attend la confirmation du broker


class RabbitService:
    MAX_ATTEMPTS = 3

    def __init__(self, settings: Settings, handler: TicketCreatedHandler, session_factory):
        self._settings = settings
        self._handler = handler
        self._factory = session_factory

    async def run(self) -> None:
        """Boucle de connexion : le service IA démarre même si RabbitMQ est absent et se reconnecte seul."""
        while True:
            try:
                connection = await aio_pika.connect_robust(self._settings.rabbitmq_url, timeout=10)
                async with connection:
                    channel = await connection.channel()
                    await channel.set_qos(prefetch_count=10)
                    exchange = await channel.get_exchange(EXCHANGE, ensure=False)
                    queue = await channel.get_queue(QUEUE, ensure=False)
                    await queue.consume(self._on_message)
                    log.info("Consommation de %s démarrée", QUEUE)
                    await self._relay_loop(AmqpPublisher(exchange))
            except asyncio.CancelledError:
                raise
            except Exception as exc:
                log.warning("RabbitMQ indisponible (%s) : nouvelle tentative dans 5 s", exc)
                await asyncio.sleep(5)

    async def _relay_loop(self, publisher: AmqpPublisher) -> None:
        broker_down = False
        while True:
            try:
                await relay_once(self._factory, publisher)
                if broker_down:
                    broker_down = False
                    log.info("RabbitMQ de nouveau joignable : événements en attente publiés")
            except asyncio.CancelledError:
                raise
            except Exception as exc:
                if not broker_down:
                    broker_down = True
                    log.warning("Publication impossible (%s) : les événements restent dans l'outbox", exc)
            await asyncio.sleep(1)

    async def _on_message(self, message: aio_pika.abc.AbstractIncomingMessage) -> None:
        try:
            event = parse_envelope(message.body)
            for attempt in range(1, self.MAX_ATTEMPTS + 1):
                try:
                    await asyncio.to_thread(self._handler.handle, event)
                    break
                except Exception:
                    if attempt == self.MAX_ATTEMPTS:
                        raise
                    log.warning("Traitement de %s en échec (essai %d/%d)", event.event_id, attempt, self.MAX_ATTEMPTS)
                    await asyncio.sleep(2 ** (attempt - 1))
            await message.ack()
        except Exception:
            log.exception("Message rejeté vers la DLQ")
            await message.reject(requeue=False)
