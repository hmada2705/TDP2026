package com.att.tdp.issueflow.common;

/**
 * Raised when a request is well-formed but violates a domain/business rule
 * (e.g. backward ticket-status transition, editing a DONE ticket, unresolved blockers).
 */
public class BusinessRuleException extends RuntimeException {
    public BusinessRuleException(String message) {
        super(message);
    }
}
