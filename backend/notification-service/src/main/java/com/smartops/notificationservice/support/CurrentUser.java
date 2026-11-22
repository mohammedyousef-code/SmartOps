package com.smartops.notificationservice.support;

import org.springframework.security.oauth2.jwt.Jwt;

/** Utilisateur authentifié, extrait du JWT émis par le user-service. */
public record CurrentUser(Long id, String email, String role) {

    public static CurrentUser from(Jwt jwt) {
        return new CurrentUser(Long.valueOf(jwt.getSubject()), jwt.getClaimAsString("email"),
                jwt.getClaimAsString("role"));
    }

    public boolean isAdmin() { return "ADMIN".equals(role); }
    public boolean isManager() { return "MANAGER".equals(role); }
    public boolean isTechnician() { return "TECHNICIAN".equals(role); }
    public boolean isStaff() { return isAdmin() || isManager(); }
}
