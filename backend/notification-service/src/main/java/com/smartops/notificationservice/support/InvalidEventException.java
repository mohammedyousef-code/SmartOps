package com.smartops.notificationservice.support;

/** Message RabbitMQ illisible ou incomplet (« message empoisonné ») : après les retries, il part en DLQ. */
public class InvalidEventException extends RuntimeException {
    public InvalidEventException(String message) {
        super(message);
    }

    public InvalidEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
