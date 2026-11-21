package com.smartops.apigateway.support;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** Lit une clé publique RSA au format PEM (X.509, « BEGIN PUBLIC KEY »). */
public final class PublicKeyLoader {

    private PublicKeyLoader() {
    }

    public static RSAPublicKey load(Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            return parse(new String(in.readAllBytes(), StandardCharsets.US_ASCII));
        } catch (IOException e) {
            throw new IllegalStateException("Clé publique JWT illisible : " + resource, e);
        }
    }

    public static RSAPublicKey parse(String pem) {
        try {
            String base64 = pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(base64);
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Clé publique JWT invalide (format PEM X.509 attendu)", e);
        }
    }
}
