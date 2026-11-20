package com.smartops.userservice.exception;

public class AccountDisabledException extends RuntimeException {
    public AccountDisabledException() {
        super("Compte désactivé");
    }
}
