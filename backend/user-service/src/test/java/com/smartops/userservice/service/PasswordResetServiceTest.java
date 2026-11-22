package com.smartops.userservice.service;

import com.smartops.userservice.domain.PasswordResetToken;
import com.smartops.userservice.domain.Role;
import com.smartops.userservice.domain.User;
import com.smartops.userservice.exception.BadRequestException;
import com.smartops.userservice.repository.PasswordResetTokenRepository;
import com.smartops.userservice.repository.RefreshTokenRepository;
import com.smartops.userservice.repository.UserRepository;
import com.smartops.userservice.security.TokenHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    private static final String RESET_URL = "http://localhost:5173/reset-password";

    @Mock
    UserRepository users;
    @Mock
    PasswordResetTokenRepository resetTokens;
    @Mock
    RefreshTokenRepository refreshTokens;
    @Mock
    PasswordEncoder passwordEncoder;
    @Mock
    OutboxService outbox;

    PasswordResetService service;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(users, resetTokens, refreshTokens, passwordEncoder, outbox, RESET_URL);
    }

    private User user(boolean active) {
        User user = new User("sara@example.com", "oldhash", "Sara", "Idrissi", Role.EMPLOYEE, null);
        ReflectionTestUtils.setField(user, "id", 5L);
        user.setActive(active);
        return user;
    }

    @Test
    void unknownEmailDoesNothingAndRevealsNothing() {
        when(users.findByEmailIgnoreCase("inconnu@example.com")).thenReturn(Optional.empty());

        service.request("inconnu@example.com");

        verify(resetTokens, never()).save(any(PasswordResetToken.class));
        verify(outbox, never()).record(any(), any(), any(), anyMap());
    }

    @Test
    void inactiveAccountReceivesNoResetEmail() {
        when(users.findByEmailIgnoreCase("sara@example.com")).thenReturn(Optional.of(user(false)));

        service.request("sara@example.com");

        verify(outbox, never()).record(any(), any(), any(), anyMap());
    }

    @Test
    @SuppressWarnings("unchecked")
    void requestStoresOnlyTheHashAndPublishesAnEmailEventContainingTheLink() {
        when(users.findByEmailIgnoreCase("sara@example.com")).thenReturn(Optional.of(user(true)));

        service.request("sara@example.com");

        ArgumentCaptor<PasswordResetToken> stored = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(resetTokens).invalidateAllForUser(5L);
        verify(resetTokens).save(stored.capture());
        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(outbox).record(eq("NotificationRequested"), eq("notification.requested"), eq(5L), data.capture());

        String body = (String) data.getValue().get("body");
        assertThat(body).contains(RESET_URL + "?token=");
        String rawToken = body.substring(body.indexOf("?token=") + 7).split("\\s")[0];
        assertThat(rawToken).hasSizeGreaterThanOrEqualTo(40);
        assertThat(stored.getValue().getTokenHash()).isEqualTo(TokenHasher.sha256Hex(rawToken)).hasSize(64);
        assertThat(stored.getValue().getTokenHash()).isNotEqualTo(rawToken);
        assertThat(stored.getValue().getExpiresAt()).isBefore(Instant.now().plus(Duration.ofMinutes(31)));
        assertThat(data.getValue().get("recipientEmail")).isEqualTo("sara@example.com");
    }

    @Test
    void confirmChangesThePasswordClosesSessionsAndConsumesTheToken() {
        User user = user(true);
        PasswordResetToken token = new PasswordResetToken(user, TokenHasher.sha256Hex("raw-token"),
                Instant.now().plusSeconds(600));
        when(resetTokens.findByTokenHash(TokenHasher.sha256Hex("raw-token"))).thenReturn(Optional.of(token));
        when(passwordEncoder.encode("NouveauMdp12345")).thenReturn("newhash");

        service.confirm("raw-token", "NouveauMdp12345");

        assertThat(user.getPasswordHash()).isEqualTo("newhash");
        assertThat(token.isUsed()).isTrue();
        verify(refreshTokens).revokeAllForUser(5L);
    }

    @Test
    void confirmRejectsUnknownUsedAndExpiredTokens() {
        when(resetTokens.findByTokenHash(TokenHasher.sha256Hex("inconnu"))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.confirm("inconnu", "NouveauMdp12345")).isInstanceOf(BadRequestException.class);

        PasswordResetToken used = new PasswordResetToken(user(true), TokenHasher.sha256Hex("utilise"),
                Instant.now().plusSeconds(600));
        used.setUsed(true);
        when(resetTokens.findByTokenHash(TokenHasher.sha256Hex("utilise"))).thenReturn(Optional.of(used));
        assertThatThrownBy(() -> service.confirm("utilise", "NouveauMdp12345")).isInstanceOf(BadRequestException.class);

        PasswordResetToken expired = new PasswordResetToken(user(true), TokenHasher.sha256Hex("expire"),
                Instant.now().minusSeconds(5));
        when(resetTokens.findByTokenHash(TokenHasher.sha256Hex("expire"))).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.confirm("expire", "NouveauMdp12345")).isInstanceOf(BadRequestException.class);

        verify(passwordEncoder, never()).encode(any());
        verify(refreshTokens, never()).revokeAllForUser(any());
    }
}
