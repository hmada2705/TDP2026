package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EscalationSchedulerTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private AuditLogService auditLogService;

    private EscalationScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new EscalationScheduler(ticketRepository, auditLogService);
    }

    private void stubSaveReturnsArgument() {
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Ticket overdueTicket(TicketPriority priority, boolean overdue) {
        return Ticket.builder()
                .id(1L)
                .title("T")
                .status(TicketStatus.IN_PROGRESS)
                .priority(priority)
                .type(TicketType.BUG)
                .projectId(10L)
                .dueDate(Instant.now().minus(1, ChronoUnit.DAYS))
                .overdue(overdue)
                .build();
    }

    @Test
    void promotesNonCriticalOverdueTicketsByOneLevelAndLeavesOverdueFlagFalse() {
        stubSaveReturnsArgument();
        Ticket ticket = overdueTicket(TicketPriority.MEDIUM, false);
        when(ticketRepository.findByDueDateBeforeAndStatusNotAndDeletedAtIsNull(any(), eq(TicketStatus.DONE)))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.HIGH);
        assertThat(ticket.isOverdue()).isFalse();
        verify(auditLogService).record(eq(com.att.tdp.issueflow.audit.AuditAction.AUTO_ESCALATE), any(), eq(1L),
                eq(com.att.tdp.issueflow.audit.Actor.SYSTEM), isNull(), anyString());
    }

    @Test
    void marksCriticalOverdueTicketAsOverdueWithoutFurtherEscalation() {
        stubSaveReturnsArgument();
        Ticket ticket = overdueTicket(TicketPriority.CRITICAL, false);
        when(ticketRepository.findByDueDateBeforeAndStatusNotAndDeletedAtIsNull(any(), eq(TicketStatus.DONE)))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.CRITICAL);
        assertThat(ticket.isOverdue()).isTrue();
        verify(ticketRepository, times(1)).save(ticket);
    }

    @Test
    void isIdempotentForTicketsAlreadyMarkedCriticalAndOverdue() {
        Ticket ticket = overdueTicket(TicketPriority.CRITICAL, true);
        when(ticketRepository.findByDueDateBeforeAndStatusNotAndDeletedAtIsNull(any(), eq(TicketStatus.DONE)))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        verify(ticketRepository, never()).save(any());
        verifyNoInteractions(auditLogService);
    }
}
