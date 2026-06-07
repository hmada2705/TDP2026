package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.user.Role;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AutoAssignmentServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private TicketRepository ticketRepository;
    @Mock private AuditLogService auditLogService;

    private AutoAssignmentService service;

    private User developer(long id, String username, Instant createdAt) {
        return User.builder().id(id).username(username).role(Role.DEVELOPER).createdAt(createdAt).build();
    }

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        service = new AutoAssignmentService(userRepository, ticketRepository, auditLogService);
    }

    @Test
    void picksTheDeveloperWithTheFewestOpenTickets() {
        User alice = developer(1L, "alice", Instant.parse("2026-01-01T00:00:00Z"));
        User bob = developer(2L, "bob", Instant.parse("2026-01-02T00:00:00Z"));
        when(userRepository.findByRoleOrderByCreatedAtAscIdAsc(Role.DEVELOPER)).thenReturn(List.of(alice, bob));
        when(ticketRepository.countByProjectIdAndAssigneeIdAndStatusNotAndDeletedAtIsNull(10L, 1L, TicketStatus.DONE)).thenReturn(3L);
        when(ticketRepository.countByProjectIdAndAssigneeIdAndStatusNotAndDeletedAtIsNull(10L, 2L, TicketStatus.DONE)).thenReturn(1L);

        Optional<User> chosen = service.pickAssignee(10L);

        assertThat(chosen).isPresent();
        assertThat(chosen.get().getUsername()).isEqualTo("bob");
    }

    @Test
    void breaksTiesByRegistrationOrderThenById() {
        User alice = developer(1L, "alice", Instant.parse("2026-01-01T00:00:00Z"));
        User bob = developer(2L, "bob", Instant.parse("2026-01-01T00:00:00Z"));
        when(userRepository.findByRoleOrderByCreatedAtAscIdAsc(Role.DEVELOPER)).thenReturn(List.of(alice, bob));
        when(ticketRepository.countByProjectIdAndAssigneeIdAndStatusNotAndDeletedAtIsNull(eq(10L), anyLong(), eq(TicketStatus.DONE)))
                .thenReturn(2L);

        Optional<User> chosen = service.pickAssignee(10L);

        assertThat(chosen).isPresent();
        assertThat(chosen.get().getUsername()).isEqualTo("alice");
    }

    @Test
    void returnsEmptyWhenNoDevelopersExist() {
        when(userRepository.findByRoleOrderByCreatedAtAscIdAsc(Role.DEVELOPER)).thenReturn(List.of());

        Optional<User> chosen = service.pickAssignee(10L);

        assertThat(chosen).isEmpty();
        verifyNoInteractions(ticketRepository);
    }

    @Test
    void autoAssignReturnsNullAndSkipsAuditWhenNoDevelopersExist() {
        when(userRepository.findByRoleOrderByCreatedAtAscIdAsc(Role.DEVELOPER)).thenReturn(List.of());

        Long assigneeId = service.autoAssign(10L, 5L);

        assertThat(assigneeId).isNull();
        verifyNoInteractions(auditLogService);
    }

    @Test
    void autoAssignRecordsASystemAuditEntryWhenAssigned() {
        User alice = developer(1L, "alice", Instant.parse("2026-01-01T00:00:00Z"));
        when(userRepository.findByRoleOrderByCreatedAtAscIdAsc(Role.DEVELOPER)).thenReturn(List.of(alice));

        Long assigneeId = service.autoAssign(10L, 5L);

        assertThat(assigneeId).isEqualTo(1L);
        verify(auditLogService).record(eq(com.att.tdp.issueflow.audit.AuditAction.AUTO_ASSIGN),
                eq(com.att.tdp.issueflow.audit.AuditEntityType.TICKET), eq(5L),
                eq(com.att.tdp.issueflow.audit.Actor.SYSTEM), isNull(), anyString());
    }
}
