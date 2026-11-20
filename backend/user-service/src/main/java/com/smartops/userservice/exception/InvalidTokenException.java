package com.smartops.userservice.exception;

/** Refresh token inconnu, expiré, révoqué ou utilisateur désactivé. */
public class InvalidTokenException extends RuntimeException {
    public InvalidTokenException() {
        super("Jeton invalide ou expiré");
    }
}
