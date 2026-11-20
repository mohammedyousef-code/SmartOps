package com.smartops.userservice.exception;

/** Email inconnu ou mot de passe incorrect (message volontairement identique pour éviter l'énumération de comptes). */
public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException() {
        super("Identifiants invalides");
    }
}
