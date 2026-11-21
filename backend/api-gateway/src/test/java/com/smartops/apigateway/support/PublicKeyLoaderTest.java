package com.smartops.apigateway.support;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublicKeyLoaderTest {

    private static String toPem(byte[] der) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der);
        return "-----BEGIN PUBLIC KEY-----\n" + body + "\n-----END PUBLIC KEY-----\n";
    }

    @Test
    void parsesAPemEncodedPublicKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();

        RSAPublicKey parsed = PublicKeyLoader.parse(toPem(pair.getPublic().getEncoded()));

        assertThat(parsed.getModulus()).isEqualTo(((RSAPublicKey) pair.getPublic()).getModulus());
    }

    @Test
    void rejectsGarbage() {
        assertThatThrownBy(() -> PublicKeyLoader.parse("-----BEGIN PUBLIC KEY-----\nnot-a-key\n-----END PUBLIC KEY-----"))
                .isInstanceOf(IllegalStateException.class);
    }
}
