package com.att.tdp.issueflow.ticket;

public enum TicketPriority {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL;

    public TicketPriority next() {
        return this == CRITICAL ? CRITICAL : values()[ordinal() + 1];
    }
}
