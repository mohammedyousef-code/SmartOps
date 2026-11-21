package com.smartops.userservice.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Charge la paire de clés RSA (private.pem en PKCS#8, public.pem en X.509) depuis un dossier.
 * Si les fichiers n'existent pas, une paire est générée et sauvegardée (pratique en développement).
 * En production, les clés sont fournies de l'extérieur (secret), jamais générées au démarrage.
 */
public class RsaKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(RsaKeyProvider.class);

    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;

    public RsaKeyProvider(Path keysDir) {
        try {
            Path privateFile = keysDir.resolve("private.pem");
            Path publicFile = keysDir.resolve("public.pem");
            KeyFactory factory = KeyFactory.getInstance("RSA");
            RSAPrivateKey loadedPrivate;
            RSAPublicKey loadedPublic;

            if (Files.exists(privateFile) && Files.exists(publicFile)) {
                loadedPrivate = (RSAPrivateKey) factory.generatePrivate(new PKCS8EncodedKeySpec(readPem(privateFile)));
                loadedPublic = (RSAPublicKey) factory.generatePublic(new X509EncodedKeySpec(readPem(publicFile)));
                log.info("Clés JWT chargées depuis {}", keysDir.toAbsolutePath());
            } else {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                KeyPair pair = generator.generateKeyPair();
                loadedPrivate = (RSAPrivateKey) pair.getPrivate();
                loadedPublic = (RSAPublicKey) pair.getPublic();
                Files.createDirectories(keysDir);
                writePem(privateFile, "PRIVATE KEY", loadedPrivate.getEncoded());
                writePem(publicFile, "PUBLIC KEY", loadedPublic.getEncoded());
                log.warn("Nouvelle paire de clés JWT générée dans {} (développement uniquement)", keysDir.toAbsolutePath());
            }
            this.privateKey = loadedPrivate;
            this.publicKey = loadedPublic;
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Impossible de charger ou de générer les clés JWT", e);
        }
    }

    public RSAPrivateKey privateKey() {
        return privateKey;
    }

    public RSAPublicKey publicKey() {
        return publicKey;
    }

    /**
     * Copie la clé PUBLIQUE (jamais la privée) dans un dossier partagé avec les autres services,
     * qui n'ont besoin que de vérifier les signatures.
     */
    public void exportPublicKey(Path directory) {
        try {
            Files.createDirectories(directory);
            writePem(directory.resolve("public.pem"), "PUBLIC KEY", publicKey.getEncoded());
            log.info("Clé publique JWT exportée vers {}", directory.toAbsolutePath());
        } catch (IOException e) {
            throw new IllegalStateException("Impossible d'exporter la clé publique JWT", e);
        }
    }

    private static byte[] readPem(Path file) throws IOException {
        String pem = Files.readString(file, StandardCharsets.US_ASCII)
                .replaceAll("-----[A-Z ]+-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(pem);
    }

    private static void writePem(Path file, String type, byte[] der) throws IOException {
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der);
        String pem = "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n";
        Files.writeString(file, pem, StandardCharsets.US_ASCII);
    }
}
