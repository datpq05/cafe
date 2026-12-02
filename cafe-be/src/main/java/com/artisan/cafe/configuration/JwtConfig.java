package com.artisan.cafe.configuration;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.artisan.cafe.common.enums.JwtType;
import com.artisan.cafe.repository.CustomerRepository;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;

@Configuration
public class JwtConfig {

    private static SecretKey key(AppProperties props) {
        return new SecretKeySpec(props.getJwt().getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(AppProperties props) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key(props)));
    }

    @Bean
    JwtDecoder jwtDecoder(AppProperties props, CustomerRepository customers) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key(props)).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(props.getJwt().getIssuer()), token -> {
                    if (!JwtType.CUSTOMER.name().equals(token.getClaimAsString(JwtType.CLAIM))) {
                        return OAuth2TokenValidatorResult.success();
                    }
                    try {
                        long id = Long.parseLong(token.getSubject());
                        var issuedAt = token.getIssuedAt();
                        var customer = customers.findById(id);
                        // JWT iat is in whole seconds: tokens issued in the change second remain valid.
                        if (issuedAt != null && customer.isPresent()
                                && (customer.get().getPasswordChangedAt() == null
                                || issuedAt.getEpochSecond() >= customer.get().getPasswordChangedAt().toEpochSecond())) {
                            return OAuth2TokenValidatorResult.success();
                        }
                    } catch (NumberFormatException | NullPointerException ignored) {
                        // Invalid customer subject or missing timestamp must not authenticate.
                    }
                    return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
                }));
        return decoder;
    }
}
