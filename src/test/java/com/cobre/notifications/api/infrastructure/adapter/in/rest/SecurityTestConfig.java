package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import static org.mockito.Mockito.mock;

/**
 * Supplies a {@link JwtDecoder} bean for {@code @WebMvcTest} slices so the resource-server filter
 * chain can be built without contacting a real JWKS endpoint. Tests never actually invoke this
 * decoder: {@code SecurityMockMvcRequestPostProcessors.jwt()} injects an already-authenticated
 * principal directly, bypassing token decoding entirely.
 */
@TestConfiguration
public class SecurityTestConfig {

    @Bean
    public JwtDecoder jwtDecoder() {
        return mock(JwtDecoder.class);
    }
}
