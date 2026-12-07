package com.ambergris.ambergris.exception;

/** A business rule violation that a form or redirect can present to the user. */
public class BusinessConflictException extends RuntimeException {
    private final String code;
    private final String field;

    public BusinessConflictException(String code, String field, String message) {
        super(message);
        this.code = code;
        this.field = field;
    }

    public String code() { return code; }
    public String field() { return field; }
}
