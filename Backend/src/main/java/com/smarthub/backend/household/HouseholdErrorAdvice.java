package com.smarthub.backend.household;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Odmowy z {@link HubGuard} w kazdym kontrolerze jako {"error": "..."} z kodem 401/403. */
@RestControllerAdvice
public class HouseholdErrorAdvice {

    @ExceptionHandler(HouseholdException.class)
    public ResponseEntity<Map<String, String>> onError(HouseholdException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("error", e.getMessage()));
    }
}
