package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Auto-Scheduling Escalation Level on Tickets (PDF §3.7).
 *
 * Each run looks at non-DONE tickets whose dueDate has passed:
 *  - if priority is below CRITICAL, it is promoted one level (LOW->MEDIUM->HIGH->CRITICAL),
 *    and `is_overdue` stays false (it isn't CRITICAL yet);
 *  - once a ticket IS CRITICAL and still overdue, `is_overdue` is set to true and the
 *    ticket is never escalated further (idempotent).
 *
 * Read literally from the PDF: "When a ticket reaches CRITICAL and is still overdue,
 * its is_overdue flag is set to true" - i.e. the flag only flips for CRITICAL+overdue
 * tickets, not for every overdue ticket. Documented as an explicit interpretation.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EscalationScheduler {

    private final TicketRepository ticketRepository;
    private final AuditLogService auditLogService;

    @Scheduled(fixedRateString = "${issueflow.escalation.interval-ms}")
    @Transactional
    public void escalateOverdueTickets() {
        List<Ticket> overdue = ticketRepository.findByDueDateBeforeAndStatusNotAndDeletedAtIsNull(
                Instant.now(), TicketStatus.DONE);

        for (Ticket ticket : overdue) {
            if (ticket.getPriority() != TicketPriority.CRITICAL) {
                TicketPriority before = ticket.getPriority();
                ticket.setPriority(ticket.getPriority().next());
                ticketRepository.save(ticket);
                auditLogService.record(AuditAction.AUTO_ESCALATE, AuditEntityType.TICKET, ticket.getId(),
                        Actor.SYSTEM, null,
                        "Escalated ticket " + ticket.getId() + " priority " + before + " -> " + ticket.getPriority()
                                + " (overdue since " + ticket.getDueDate() + ")");
            } else if (!ticket.isOverdue()) {
                ticket.setOverdue(true);
                ticketRepository.save(ticket);
                auditLogService.record(AuditAction.AUTO_ESCALATE, AuditEntityType.TICKET, ticket.getId(),
                        Actor.SYSTEM, null,
                        "Ticket " + ticket.getId() + " is CRITICAL and overdue - marked is_overdue=true");
            }
            // CRITICAL and already marked overdue: idempotent, nothing more to do.
        }
    }
}
