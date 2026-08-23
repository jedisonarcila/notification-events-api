package com.cobre.notifications.api.infrastructure.adapter.in.rest;

/** JSON error body shape, matching contracts/openapi.yaml's Error schema. */
public record ErrorResponse(String code, String message) {
}
