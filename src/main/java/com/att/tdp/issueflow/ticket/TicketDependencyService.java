package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.BusinessRuleException;
import com.att.tdp.issueflow.common.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketDependencyService {

    private final TicketDependencyRepository dependencyRepository;
    private final TicketRepository ticketRepository;
    private final AuditLogService auditLogService;

    public List<Ticket> listBlockers(Long ticketId) {
        requireActiveTicket(ticketId);
        return dependencyRepository.findByTicketId(ticketId).stream()
                .map(dep -> requireActiveTicket(dep.getBlockedById()))
                .toList();
    }

    @Transactional
    public void addDependency(Long ticketId, Long blockedById, Long performedBy) {
        if (ticketId.equals(blockedById)) {
            throw new BusinessRuleException("A ticket cannot depend on itself");
        }
        Ticket ticket = requireActiveTicket(ticketId);
        Ticket blocker = requireActiveTicket(blockedById);

        if (!ticket.getProjectId().equals(blocker.getProjectId())) {
            throw new BusinessRuleException("Both tickets must belong to the same project");
        }
        if (dependencyRepository.existsByTicketIdAndBlockedById(ticketId, blockedById)) {
            return;
        }

        TicketDependency dependency = new TicketDependency();
        dependency.setTicketId(ticketId);
        dependency.setBlockedById(blockedById);
        dependencyRepository.save(dependency);

        auditLogService.record(AuditAction.CREATE, AuditEntityType.TICKET_DEPENDENCY, ticket.getId(), Actor.USER, performedBy,
                "Ticket " + ticketId + " is now blocked by ticket " + blockedById);
    }

    @Transactional
    public void removeDependency(Long ticketId, Long blockerId, Long performedBy) {
        requireActiveTicket(ticketId);
        TicketDependency dependency = dependencyRepository.findByTicketIdAndBlockedById(ticketId, blockerId)
                .orElseThrow(() -> new NotFoundException("Ticket " + ticketId + " has no dependency on blocker " + blockerId));
        dependencyRepository.delete(dependency);

        auditLogService.record(AuditAction.DELETE, AuditEntityType.TICKET_DEPENDENCY, ticketId, Actor.USER, performedBy,
                "Removed dependency: ticket " + ticketId + " no longer blocked by ticket " + blockerId);
    }

    private Ticket requireActiveTicket(Long ticketId) {
        return ticketRepository.findByIdAndDeletedAtIsNull(ticketId)
                .orElseThrow(() -> NotFoundException.of("Ticket", ticketId));
    }
}
