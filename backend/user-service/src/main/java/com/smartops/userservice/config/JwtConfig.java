package com.smartops.userservice.config;

import com.smartops.userservice.security.RsaKeyProvider;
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

    @Bean
    public RsaKeyProvider rsaKeyProvider(JwtProperties properties) {
        return new RsaKeyProvider(Path.of(properties.keysDir()));
    }

    /** Valide signature (clé publique), expiration et émetteur des tokens reçus. */
    @Bean
    public JwtDecoder jwtDecoder(RsaKeyProvider keys, JwtProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keys.publicKey()).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }
}
