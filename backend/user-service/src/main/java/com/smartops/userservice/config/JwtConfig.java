package com.smartops.userservice.config;

import com.smartops.userservice.security.RsaKeyProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.nio.file.Path;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    /**
     * Si smartops.jwt.public-key-export-dir est renseigné (Docker), la clé publique y est copiée pour les
     * autres services ; la clé privée reste dans keys-dir, visible du user-service uniquement.
     */
    @Bean
    public RsaKeyProvider rsaKeyProvider(JwtProperties properties,
                                         @Value("${smartops.jwt.public-key-export-dir:}") String exportDir) {
        RsaKeyProvider provider = new RsaKeyProvider(Path.of(properties.keysDir()));
        if (!exportDir.isBlank()) {
            provider.exportPublicKey(Path.of(exportDir));
        }
        return provider;
    }

    /** Valide signature (clé publique), expiration et émetteur des tokens reçus. */
    @Bean
    public JwtDecoder jwtDecoder(RsaKeyProvider keys, JwtProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keys.publicKey()).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }
}
