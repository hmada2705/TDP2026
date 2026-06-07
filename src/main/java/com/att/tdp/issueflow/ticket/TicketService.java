package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.BusinessRuleException;
import com.att.tdp.issueflow.common.NotFoundException;
import com.att.tdp.issueflow.project.Project;
import com.att.tdp.issueflow.project.ProjectService;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketRepository ticketRepository;
    private final TicketDependencyRepository dependencyRepository;
    private final ProjectService projectService;
    private final UserRepository userRepository;
    private final AutoAssignmentService autoAssignmentService;
    private final AuditLogService auditLogService;

    public List<Ticket> findByProject(Long projectId) {
        projectService.getActiveById(projectId);
        return ticketRepository.findByProjectIdAndDeletedAtIsNull(projectId);
    }

    public List<Ticket> findDeletedByProject(Long projectId) {
        return ticketRepository.findByProjectIdAndDeletedAtIsNotNull(projectId);
    }

    public Ticket getActiveById(Long id) {
        return ticketRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(() -> NotFoundException.of("Ticket", id));
    }

    public Ticket getById(Long id) {
        return ticketRepository.findById(id).orElseThrow(() -> NotFoundException.of("Ticket", id));
    }

    @Transactional
    public Ticket create(CreateTicketRequest request, Long performedBy) {
        Project project = projectService.getActiveById(request.projectId());

        Long assigneeId = request.assigneeId();
        if (assigneeId != null) {
            requireUserExists(assigneeId);
        }

        Ticket ticket = Ticket.builder()
                .title(request.title())
                .description(request.description())
                .status(request.status())
                .priority(request.priority())
                .type(request.type())
                .projectId(project.getId())
                .assigneeId(assigneeId)
                .dueDate(request.dueDate())
                .overdue(false)
                .build();
        ticket = ticketRepository.save(ticket);

        // Auto-assignment only triggers on creation when assigneeId is absent (PDF §3.8).
        if (assigneeId == null) {
            Long autoAssignedId = autoAssignmentService.autoAssign(project.getId(), ticket.getId());
            if (autoAssignedId != null) {
                ticket.setAssigneeId(autoAssignedId);
                ticket = ticketRepository.save(ticket);
            }
        }

        auditLogService.record(AuditAction.CREATE, AuditEntityType.TICKET, ticket.getId(), Actor.USER, performedBy,
                "Created ticket '" + ticket.getTitle() + "' in project " + project.getId());
        return ticket;
    }

    @Transactional
    public Ticket update(Long id, UpdateTicketRequest request, Long performedBy) {
        Ticket ticket = getActiveById(id);

        if (ticket.getStatus() == TicketStatus.DONE) {
            throw new BusinessRuleException("Ticket " + id + " is DONE and can no longer be updated");
        }

        if (request.title() != null && !request.title().isBlank()) {
            ticket.setTitle(request.title());
        }
        if (request.description() != null) {
            ticket.setDescription(request.description());
        }
        if (request.dueDate() != null) {
            ticket.setDueDate(request.dueDate());
        }
        if (request.assigneeId() != null) {
            requireUserExists(request.assigneeId());
            ticket.setAssigneeId(request.assigneeId());
        }
        if (request.priority() != null) {
            ticket.setPriority(request.priority());
            // A manual priority change resets the auto-escalation state (PDF §3.7).
            ticket.setOverdue(false);
        }
        if (request.status() != null && request.status() != ticket.getStatus()) {
            applyStatusTransition(ticket, request.status());
        }

        ticket = ticketRepository.save(ticket);
        auditLogService.record(AuditAction.UPDATE, AuditEntityType.TICKET, ticket.getId(), Actor.USER, performedBy,
                "Updated ticket '" + ticket.getTitle() + "'");
        return ticket;
    }

    private void applyStatusTransition(Ticket ticket, TicketStatus target) {
        if (!ticket.getStatus().canTransitionTo(target)) {
            throw new BusinessRuleException("Ticket status can only move forward: " + ticket.getStatus() + " -> "
                    + target + " is not allowed (lifecycle is TODO -> IN_PROGRESS -> IN_REVIEW -> DONE)");
        }
        if (target == TicketStatus.DONE) {
            List<Long> unresolvedBlockers = dependencyRepository.findByTicketId(ticket.getId()).stream()
                    .map(TicketDependency::getBlockedById)
                    .map(this::getById)
                    .filter(blocker -> blocker.getStatus() != TicketStatus.DONE)
                    .map(Ticket::getId)
                    .toList();
            if (!unresolvedBlockers.isEmpty()) {
                throw new BusinessRuleException("Ticket " + ticket.getId()
                        + " cannot move to DONE: it is still blocked by unresolved tickets " + unresolvedBlockers);
            }
        }
        ticket.setStatus(target);
    }

    @Transactional
    public void softDelete(Long id, Long performedBy) {
        Ticket ticket = getActiveById(id);
        ticket.setDeletedAt(Instant.now());
        ticketRepository.save(ticket);
        auditLogService.record(AuditAction.DELETE, AuditEntityType.TICKET, ticket.getId(), Actor.USER, performedBy,
                "Soft-deleted ticket '" + ticket.getTitle() + "'");
    }

    @Transactional
    public Ticket restore(Long id, Long performedBy) {
        Ticket ticket = getById(id);
        if (!ticket.isDeleted()) {
            return ticket;
        }
        ticket.setDeletedAt(null);
        ticket = ticketRepository.save(ticket);
        auditLogService.record(AuditAction.RESTORE, AuditEntityType.TICKET, ticket.getId(), Actor.USER, performedBy,
                "Restored ticket '" + ticket.getTitle() + "'");
        return ticket;
    }

    private User requireUserExists(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> NotFoundException.of("User", userId));
    }
}
