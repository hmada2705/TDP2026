package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.user.Role;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Selects the least-loaded DEVELOPER for a project when a ticket is created without
 * an explicit assignee (PDF §3.8).
 *
 * Assumption: the schema has no "project membership" concept, so "DEVELOPER users
 * linked to the project" is interpreted as "every DEVELOPER user in the system" -
 * any developer is a candidate for any project, with workload computed per-project.
 * This is documented in prompts.md / run.md.
 */
@Service
@RequiredArgsConstructor
public class AutoAssignmentService {

    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;
    private final AuditLogService auditLogService;

    public record WorkloadEntry(Long userId, String username, long openTicketCount) {
    }

    /** Workload = count of non-DONE tickets currently assigned to the user within the project. */
    public List<WorkloadEntry> workloadForProject(Long projectId) {
        List<User> developers = userRepository.findByRoleOrderByCreatedAtAscIdAsc(Role.DEVELOPER);
        return developers.stream()
                .map(dev -> new WorkloadEntry(dev.getId(), dev.getUsername(), countOpenTickets(projectId, dev.getId())))
                .sorted(Comparator.comparingLong(WorkloadEntry::openTicketCount))
                .toList();
    }

    /** Picks the least-loaded DEVELOPER for the project; ties broken by registration order (oldest first). */
    public Optional<User> pickAssignee(Long projectId) {
        List<User> developers = userRepository.findByRoleOrderByCreatedAtAscIdAsc(Role.DEVELOPER);
        if (developers.isEmpty()) {
            return Optional.empty();
        }
        return developers.stream()
                .min(Comparator.comparingLong((User u) -> countOpenTickets(projectId, u.getId()))
                        .thenComparing(User::getCreatedAt)
                        .thenComparing(User::getId));
    }

    /** Auto-assigns the given ticket (only called on creation, when no assigneeId was supplied). */
    public Long autoAssign(Long projectId, Long ticketId) {
        Optional<User> chosen = pickAssignee(projectId);
        chosen.ifPresent(user -> auditLogService.record(AuditAction.AUTO_ASSIGN, AuditEntityType.TICKET, ticketId,
                Actor.SYSTEM, null,
                "Auto-assigned ticket " + ticketId + " to '" + user.getUsername() + "' (least-loaded developer)"));
        return chosen.map(User::getId).orElse(null);
    }

    private long countOpenTickets(Long projectId, Long userId) {
        return ticketRepository.countByProjectIdAndAssigneeIdAndStatusNotAndDeletedAtIsNull(
                projectId, userId, TicketStatus.DONE);
    }
}
