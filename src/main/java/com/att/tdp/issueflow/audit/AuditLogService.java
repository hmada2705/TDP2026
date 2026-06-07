package com.att.tdp.issueflow.audit;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Append-only audit trail. Every state-changing service method calls {@link #record}
 * explicitly (both for user-triggered actions and system-triggered ones such as
 * AUTO_ASSIGN / AUTO_ESCALATE), so the log stays an obvious, easy-to-verify side effect
 * rather than hidden AOP magic.
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditAction action, AuditEntityType entityType, Long entityId,
                       Actor actor, Long performedBy, String details) {
        AuditLog log = AuditLog.builder()
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .actor(actor)
                .performedBy(performedBy)
                .details(details)
                .build();
        repository.save(log);
    }

    public List<AuditLog> search(AuditEntityType entityType, Long entityId, AuditAction action, Actor actor) {
        Specification<AuditLog> spec = Specification.where(null);
        if (entityType != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("entityType"), entityType));
        }
        if (entityId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("entityId"), entityId));
        }
        if (action != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("action"), action));
        }
        if (actor != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("actor"), actor));
        }
        return repository.findAll(spec);
    }
}
