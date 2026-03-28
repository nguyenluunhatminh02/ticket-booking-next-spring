package com.minh.ticket_booking.auth.exception;

import org.springframework.http.HttpStatus;

public class ResourceAlreadyExistsException extends AuthException {
    public ResourceAlreadyExistsException(String resourceName, String fieldName, Object fieldValue) {
        super(String.format("%s already exists with %s: '%s'", resourceName, fieldName, fieldValue), HttpStatus.CONFLICT, "RESOURCE_EXISTS");
    }
    public ResourceAlreadyExistsException(String message) {
        super(message, HttpStatus.CONFLICT, "RESOURCE_EXISTS");
    }
}
