package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Extracts the client_id from the caller's validated JWT — the ONLY source of client_id this API
 * ever trusts (never a path or body value). Every controller method resolves it here and passes
 * it as the first argument into a use case.
 */
@Component
public class ClientIdResolver {

    private static final String CLIENT_ID_CLAIM = "client_id";

    public String resolve(Jwt jwt) {
        String clientId = jwt.getClaimAsString(CLIENT_ID_CLAIM);
        if (clientId == null || clientId.isBlank()) {
            throw new IllegalStateException("Authenticated token is missing the client_id claim");
        }
        return clientId;
    }
}
