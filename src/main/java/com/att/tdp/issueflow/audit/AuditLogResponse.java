package com.att.tdp.issueflow.audit;

import java.time.Instant;

public record AuditLogResponse(
        Long id,
        AuditAction action,
        AuditEntityType entityType,
        Long entityId,
        Long performedBy,
        Actor actor,
        Instant timestamp
) {
    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(log.getId(), log.getAction(), log.getEntityType(), log.getEntityId(),
                log.getPerformedBy(), log.getActor(), log.getTimestamp());
    }
}
