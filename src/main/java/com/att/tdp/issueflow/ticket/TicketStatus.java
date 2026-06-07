package com.att.tdp.issueflow.ticket;

public enum TicketStatus {
    TODO,
    IN_PROGRESS,
    IN_REVIEW,
    DONE;

    /** Whether moving from this status to {@code target} is a forward (allowed) transition. */
    public boolean canTransitionTo(TicketStatus target) {
        return target.ordinal() == this.ordinal() + 1;
    }
}
