package com.att.tdp.issueflow.common;

/** Raised on conflicting state, e.g. duplicate username/email or a concurrent-update clash. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
