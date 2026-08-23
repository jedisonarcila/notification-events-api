package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Builds a MockMvc request post-processor carrying a validated JWT with a given client_id claim. */
public final class TestJwt {

    private TestJwt() {
    }

    public static RequestPostProcessor withClientId(String clientId) {
        return SecurityMockMvcRequestPostProcessors.jwt()
            .jwt(jwt -> jwt.claim("client_id", clientId));
    }
}
