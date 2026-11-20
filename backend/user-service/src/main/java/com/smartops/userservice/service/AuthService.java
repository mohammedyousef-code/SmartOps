package com.smartops.userservice.service;

import com.smartops.userservice.config.JwtProperties;
import com.smartops.userservice.domain.RefreshToken;
import com.smartops.userservice.domain.User;
import com.smartops.userservice.dto.LoginRequest;
import com.smartops.userservice.dto.TokenResponse;
import com.smartops.userservice.dto.UserSummary;
import com.smartops.userservice.exception.AccountDisabledException;
import com.smartops.userservice.exception.InvalidCredentialsException;
import com.smartops.userservice.exception.InvalidTokenException;
import com.smartops.userservice.repository.RefreshTokenRepository;
import com.smartops.userservice.repository.UserRepository;
import com.smartops.userservice.security.JwtService;
import com.smartops.userservice.security.TokenHasher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties properties;
    private final SecureRandom random = new SecureRandom();
    /** Hash factice : on fait toujours un calcul BCrypt, même si l'email n'existe pas (anti timing attack). */
    private final String dummyHash;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder, JwtService jwtService, JwtProperties properties) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
        this.dummyHash = passwordEncoder.encode("mot-de-passe-factice");
    }

    @Transactional
    public TokenResponse login(LoginRequest request) {
        Optional<User> found = users.findByEmailIgnoreCase(request.email().trim());
        if (found.isEmpty()) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw new InvalidCredentialsException();
        }
        User user = found.get();
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        if (!user.isActive()) {
            throw new AccountDisabledException();
        }
        log.info("Connexion réussie pour l'utilisateur {}", user.getId());
        return issueTokens(user);
    }

    /**
     * Rotation du refresh token : l'ancien est révoqué, un nouveau est émis.
     * Si un token DÉJÀ révoqué est présenté, on suppose un vol : toutes les sessions de l'utilisateur sont révoquées.
     * noRollbackFor : la révocation doit être enregistrée même si on lève l'exception.
     */
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public TokenResponse refresh(String rawToken) {
        RefreshToken stored = refreshTokens.findByTokenHash(TokenHasher.sha256Hex(rawToken))
                .orElseThrow(InvalidTokenException::new);
        User user = stored.getUser();

        if (stored.isRevoked()) {
            refreshTokens.revokeAllForUser(user.getId());
            log.warn("Réutilisation d'un refresh token révoqué (utilisateur {}) : toutes ses sessions sont révoquées",
                    user.getId());
            throw new InvalidTokenException();
        }
        if (stored.getExpiresAt().isBefore(Instant.now()) || !user.isActive()) {
            throw new InvalidTokenException();
        }

        stored.setRevoked(true);
        return issueTokens(user);
    }

    /** Idempotent : un token inconnu ou déjà révoqué ne provoque pas d'erreur. */
    @Transactional
    public void logout(String rawToken) {
        refreshTokens.findByTokenHash(TokenHasher.sha256Hex(rawToken))
                .ifPresent(token -> token.setRevoked(true));
    }

    @Transactional(readOnly = true)
    public UserSummary me(Long userId) {
        return users.findById(userId)
                .map(UserSummary::from)
                .orElseThrow(InvalidTokenException::new);
    }

    private TokenResponse issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = generateRefreshToken();
        Instant expiresAt = Instant.now().plus(properties.refreshTokenTtl());
        refreshTokens.save(new RefreshToken(user, TokenHasher.sha256Hex(rawRefreshToken), expiresAt));
        return new TokenResponse(accessToken, rawRefreshToken, "Bearer",
                properties.accessTokenTtl().toSeconds(), UserSummary.from(user));
    }

    /** 256 bits aléatoires, encodés en Base64 URL-safe. */
    private String generateRefreshToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
