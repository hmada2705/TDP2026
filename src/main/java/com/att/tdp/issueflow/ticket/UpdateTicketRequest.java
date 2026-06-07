package com.att.tdp.issueflow.ticket;

import java.time.Instant;

/**
 * All fields optional - only non-null ones are applied.
 * Use {@link java.util.Optional} wrappers would be over-engineering here; null = "leave as is"
 * is sufficient since every field is nullable in the domain except title/status/etc.,
 * and PATCH semantics mean "send only what changes".
 */
public record UpdateTicketRequest(
        String title,
        String description,
        TicketStatus status,
        TicketPriority priority,
        Long assigneeId,
        Instant dueDate
) {
}
