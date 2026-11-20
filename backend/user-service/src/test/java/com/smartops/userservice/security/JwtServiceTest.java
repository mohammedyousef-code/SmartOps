package com.smartops.userservice.security;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.smartops.userservice.config.JwtProperties;
import com.smartops.userservice.domain.Role;
import com.smartops.userservice.domain.User;

class JwtServiceTest {

    @TempDir
    Path keysDir;

    @TempDir
    Path otherKeysDir;

    private JwtProperties properties() {
        return new JwtProperties(keysDir.toString(), "test-issuer", Duration.ofMinutes(15), Duration.ofDays(7));
    }

    private User technician() {
        User user = new User("Alice@Example.com", "hash", "Alice", "Test", Role.TECHNICIAN, null);
        ReflectionTestUtils.setField(user, "id", 42L);
        return user;
    }

    @Test
    void generatedTokenIsValidAndCarriesExpectedClaims() {
        RsaKeyProvider keys = new RsaKeyProvider(keysDir);
        JwtService service = new JwtService(keys, properties());

        String token = service.generateAccessToken(technician());

        JwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keys.publicKey()).build();
        Jwt jwt = decoder.decode(token);
        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("test-issuer");
        assertThat(jwt.<String>getClaim("role")).isEqualTo("TECHNICIAN");
        assertThat(jwt.<String>getClaim("email")).isEqualTo("alice@example.com");
        assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt());
    }

    @Test
    void keysArePersistedAndReloadedIdentically() {
        RsaKeyProvider first = new RsaKeyProvider(keysDir);
        RsaKeyProvider second = new RsaKeyProvider(keysDir);

        assertThat(second.publicKey().getModulus()).isEqualTo(first.publicKey().getModulus());
        assertThat(second.privateKey().getPrivateExponent()).isEqualTo(first.privateKey().getPrivateExponent());
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        RsaKeyProvider keys = new RsaKeyProvider(keysDir);
        RsaKeyProvider otherKeys = new RsaKeyProvider(otherKeysDir);
        String token = new JwtService(keys, properties()).generateAccessToken(technician());

        JwtDecoder decoderWithWrongKey = NimbusJwtDecoder.withPublicKey(otherKeys.publicKey()).build();

        assertThatThrownBy(() -> decoderWithWrongKey.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void sha256HashIsDeterministicAndHas64HexCharacters() {
        String hash = TokenHasher.sha256Hex("abc");

        assertThat(hash).hasSize(64).isEqualTo(TokenHasher.sha256Hex("abc"));
        assertThat(hash).isNotEqualTo(TokenHasher.sha256Hex("abd"));
    }
}
