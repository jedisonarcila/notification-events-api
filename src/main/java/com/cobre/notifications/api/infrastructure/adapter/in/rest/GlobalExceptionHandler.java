package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.core.domain.exception.ConflictException;
import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import com.cobre.notifications.api.core.domain.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Translates domain exceptions into the HTTP contract defined in contracts/openapi.yaml. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NotFoundException e) {
        // Covers both "does not exist" and "belongs to another client" (A01) — logged the same
        // way on purpose, since the HTTP response is also identical for both cases.
        log.info("Returning 404: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(new ErrorResponse("NOT_FOUND", e.getMessage()));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflict(ConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(new ErrorResponse("CONFLICT", e.getMessage()));
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ErrorResponse> handleInvalidRequest(InvalidRequestException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(new ErrorResponse("INVALID_REQUEST", e.getMessage()));
    }

   @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
        // Loguea el stack trace (esto debe quedarse siempre).
        log.error("Error no controlado procesando la petición", e);

        // ===== DEBUG TEMPORAL — REVERTIR ANTES DE ENTREGAR =====
        // Devuelve el detalle real de la excepción en la respuesta para depurar.
        // NO dejar en producción: expone información interna (riesgo de seguridad).
        String debugDetail = e.getClass().getSimpleName() + ": " + e.getMessage();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(new ErrorResponse("INTERNAL_ERROR", debugDetail));
        // ===== FIN DEBUG TEMPORAL =====

        // Versión de producción (restaurar después):
        // return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        //     .body(new ErrorResponse("INTERNAL_ERROR", "An unexpected error occurred"));
    }
}
