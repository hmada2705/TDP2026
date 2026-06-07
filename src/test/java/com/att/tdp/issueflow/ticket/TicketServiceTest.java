package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.BusinessRuleException;
import com.att.tdp.issueflow.common.NotFoundException;
import com.att.tdp.issueflow.project.Project;
import com.att.tdp.issueflow.project.ProjectService;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private TicketDependencyRepository dependencyRepository;
    @Mock private ProjectService projectService;
    @Mock private UserRepository userRepository;
    @Mock private AutoAssignmentService autoAssignmentService;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private TicketService ticketService;

    private Ticket ticket;

    @BeforeEach
    void setUp() {
        ticket = Ticket.builder()
                .id(1L)
                .title("Fix bug")
                .status(TicketStatus.TODO)
                .priority(TicketPriority.MEDIUM)
                .type(TicketType.BUG)
                .projectId(10L)
                .overdue(false)
                .build();
    }

    private void stubSaveReturnsArgument() {
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void rejectsAnyUpdateOnceTicketIsDone() {
        ticket.setStatus(TicketStatus.DONE);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));

        UpdateTicketRequest request = new UpdateTicketRequest("New title", null, null, null, null, null);

        assertThatThrownBy(() -> ticketService.update(1L, request, 99L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("DONE");

        verify(ticketRepository, never()).save(any());
    }

    @Test
    void rejectsBackwardStatusTransition() {
        ticket.setStatus(TicketStatus.IN_REVIEW);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));

        UpdateTicketRequest request = new UpdateTicketRequest(null, null, TicketStatus.TODO, null, null, null);

        assertThatThrownBy(() -> ticketService.update(1L, request, 99L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("forward");
    }

    @Test
    void rejectsSkippingAStatusInTheLifecycle() {
        ticket.setStatus(TicketStatus.TODO);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));

        UpdateTicketRequest request = new UpdateTicketRequest(null, null, TicketStatus.IN_REVIEW, null, null, null);

        assertThatThrownBy(() -> ticketService.update(1L, request, 99L))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void blocksTransitionToDoneWhenUnresolvedBlockersExist() {
        ticket.setStatus(TicketStatus.IN_REVIEW);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));

        Ticket blocker = Ticket.builder().id(2L).status(TicketStatus.IN_PROGRESS).build();
        TicketDependency dependency = new TicketDependency();
        dependency.setTicketId(1L);
        dependency.setBlockedById(2L);

        when(dependencyRepository.findByTicketId(1L)).thenReturn(List.of(dependency));
        when(ticketRepository.findById(2L)).thenReturn(Optional.of(blocker));

        UpdateTicketRequest request = new UpdateTicketRequest(null, null, TicketStatus.DONE, null, null, null);

        assertThatThrownBy(() -> ticketService.update(1L, request, 99L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("blocked");

        verify(ticketRepository, never()).save(argThat(t -> t.getStatus() == TicketStatus.DONE));
    }

    @Test
    void allowsTransitionToDoneWhenAllBlockersAreResolved() {
        stubSaveReturnsArgument();
        ticket.setStatus(TicketStatus.IN_REVIEW);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));

        Ticket blocker = Ticket.builder().id(2L).status(TicketStatus.DONE).build();
        TicketDependency dependency = new TicketDependency();
        dependency.setTicketId(1L);
        dependency.setBlockedById(2L);

        when(dependencyRepository.findByTicketId(1L)).thenReturn(List.of(dependency));
        when(ticketRepository.findById(2L)).thenReturn(Optional.of(blocker));

        UpdateTicketRequest request = new UpdateTicketRequest(null, null, TicketStatus.DONE, null, null, null);

        Ticket updated = ticketService.update(1L, request, 99L);

        assertThat(updated.getStatus()).isEqualTo(TicketStatus.DONE);
    }

    @Test
    void manualPriorityChangeResetsTheOverdueFlag() {
        stubSaveReturnsArgument();
        ticket.setPriority(TicketPriority.CRITICAL);
        ticket.setOverdue(true);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));

        UpdateTicketRequest request = new UpdateTicketRequest(null, null, null, TicketPriority.HIGH, null, null);

        Ticket updated = ticketService.update(1L, request, 99L);

        assertThat(updated.getPriority()).isEqualTo(TicketPriority.HIGH);
        assertThat(updated.isOverdue()).isFalse();
    }

    @Test
    void createTriggersAutoAssignmentWhenNoAssigneeProvided() {
        Project project = new Project();
        project.setId(10L);
        when(projectService.getActiveById(10L)).thenReturn(project);
        when(autoAssignmentService.autoAssign(eq(10L), any())).thenReturn(42L);
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> {
            Ticket t = inv.getArgument(0);
            if (t.getId() == null) t.setId(5L);
            return t;
        });

        CreateTicketRequest request = new CreateTicketRequest(
                "Title", "desc", TicketStatus.TODO, TicketPriority.LOW, TicketType.BUG, 10L, null, null);

        Ticket created = ticketService.create(request, 1L);

        assertThat(created.getAssigneeId()).isEqualTo(42L);
        verify(autoAssignmentService).autoAssign(eq(10L), anyLong());
    }

    @Test
    void createDoesNotAutoAssignWhenAssigneeExplicitlyProvided() {
        stubSaveReturnsArgument();
        Project project = new Project();
        project.setId(10L);
        when(projectService.getActiveById(10L)).thenReturn(project);
        when(userRepository.findById(7L)).thenReturn(Optional.of(new User()));

        CreateTicketRequest request = new CreateTicketRequest(
                "Title", "desc", TicketStatus.TODO, TicketPriority.LOW, TicketType.BUG, 10L, 7L, null);

        Ticket created = ticketService.create(request, 1L);

        assertThat(created.getAssigneeId()).isEqualTo(7L);
        verifyNoInteractions(autoAssignmentService);
    }

    @Test
    void getActiveByIdThrowsNotFoundForMissingTicket() {
        when(ticketRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ticketService.getActiveById(99L))
                .isInstanceOf(NotFoundException.class);
    }
}
