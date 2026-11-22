package com.smartops.userservice.service;

import com.smartops.userservice.domain.PasswordResetToken;
import com.smartops.userservice.domain.User;
import com.smartops.userservice.exception.BadRequestException;
import com.smartops.userservice.repository.PasswordResetTokenRepository;
import com.smartops.userservice.repository.RefreshTokenRepository;
import com.smartops.userservice.repository.UserRepository;
import com.smartops.userservice.security.TokenHasher;
import com.smartops.userservice.support.Events;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/**
 * Mot de passe oublié. Le jeton (256 bits aléatoires) n'est jamais stocké en clair : seul son hash est en base.
 * L'email part via l'événement notification.requested (RabbitMQ -> notification-service -> SMTP).
 */
@Service
public class PasswordResetService {

    static final String INVALID_LINK = "Lien de réinitialisation invalide ou expiré";
    private static final Duration TOKEN_TTL = Duration.ofMinutes(30);

    private final UserRepository users;
    private final PasswordResetTokenRepository resetTokens;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final OutboxService outbox;
    private final String resetUrl;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(UserRepository users, PasswordResetTokenRepository resetTokens,
                                RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder,
                                OutboxService outbox,
                                @Value("${smartops.frontend.reset-url:http://localhost:5173/reset-password}") String resetUrl) {
        this.users = users;
        this.resetTokens = resetTokens;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.outbox = outbox;
        this.resetUrl = resetUrl;
    }

    /** Ne révèle jamais si l'email existe : le contrôleur répond toujours 202. */
    @Transactional
    public void request(String email) {
        users.findByEmailIgnoreCase(email.trim()).filter(User::isActive).ifPresent(user -> {
            resetTokens.invalidateAllForUser(user.getId());
            String rawToken = generateToken();
            resetTokens.save(new PasswordResetToken(user, TokenHasher.sha256Hex(rawToken),
                    Instant.now().plus(TOKEN_TTL)));

            String body = "Bonjour " + user.getFirstName() + ",\n\n"
                    + "Une réinitialisation de votre mot de passe SmartOps a été demandée.\n"
                    + "Utilisez ce lien (valable " + TOKEN_TTL.toMinutes() + " minutes, usage unique) :\n"
                    + resetUrl + "?token=" + rawToken + "\n\n"
                    + "Si vous n'êtes pas à l'origine de cette demande, ignorez ce message : votre mot de passe reste inchangé.";
            outbox.record("NotificationRequested", "notification.requested", user.getId(), Events.data(
                    "type", "PASSWORD_RESET",
                    "recipientEmail", user.getEmail(),
                    "recipientName", user.getFirstName() + " " + user.getLastName(),
                    "subject", "Réinitialisation de votre mot de passe SmartOps",
                    "body", body));
        });
    }

    @Transactional
    public void confirm(String rawToken, String newPassword) {
        PasswordResetToken token = resetTokens.findByTokenHash(TokenHasher.sha256Hex(rawToken))
                .orElseThrow(() -> new BadRequestException(INVALID_LINK));
        if (token.isUsed() || token.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException(INVALID_LINK);
        }
        User user = token.getUser();
        if (!user.isActive()) {
            throw new BadRequestException(INVALID_LINK);
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        resetTokens.invalidateAllForUser(user.getId());
        token.setUsed(true);
        refreshTokens.revokeAllForUser(user.getId());   // toutes les sessions existantes sont fermées
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
