package com.smartops.notificationservice.service;

/** Abstraction de l'envoi d'email (SMTP en pratique, substituable dans les tests). */
public interface EmailSender {

    /** @throws RuntimeException si l'envoi échoue. */
    void send(String to, String subject, String body);
}
