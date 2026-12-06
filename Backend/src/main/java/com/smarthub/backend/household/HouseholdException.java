package com.smarthub.backend.household;

import org.springframework.http.HttpStatus;

/** Blad domenowy z kodem HTTP i komunikatem po polsku (do pokazania w UI). */
public class HouseholdException extends RuntimeException {

    private final HttpStatus status;

    public HouseholdException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

    static HouseholdException forbidden(String message) {
        return new HouseholdException(HttpStatus.FORBIDDEN, message);
    }

    static HouseholdException badRequest(String message) {
        return new HouseholdException(HttpStatus.BAD_REQUEST, message);
    }

    static HouseholdException notFound(String message) {
        return new HouseholdException(HttpStatus.NOT_FOUND, message);
    }

    static HouseholdException unauthorized(String message) {
        return new HouseholdException(HttpStatus.UNAUTHORIZED, message);
    }
}
