package com.att.tdp.issueflow.project;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.NotFoundException;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    public List<Project> findAllActive() {
        return projectRepository.findByDeletedAtIsNull();
    }

    public List<Project> findAllDeleted() {
        return projectRepository.findByDeletedAtIsNotNull();
    }

    public Project getActiveById(Long id) {
        return projectRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> NotFoundException.of("Project", id));
    }

    public Project getById(Long id) {
        return projectRepository.findById(id).orElseThrow(() -> NotFoundException.of("Project", id));
    }

    @Transactional
    public Project create(CreateProjectRequest request, Long performedBy) {
        User owner = userRepository.findById(request.ownerId())
                .orElseThrow(() -> NotFoundException.of("User", request.ownerId()));

        Project project = Project.builder()
                .name(request.name())
                .description(request.description())
                .ownerId(owner.getId())
                .build();
        project = projectRepository.save(project);
        auditLogService.record(AuditAction.CREATE, AuditEntityType.PROJECT, project.getId(), Actor.USER, performedBy,
                "Created project '" + project.getName() + "'");
        return project;
    }

    @Transactional
    public Project update(Long id, UpdateProjectRequest request, Long performedBy) {
        Project project = getActiveById(id);
        if (request.name() != null && !request.name().isBlank()) {
            project.setName(request.name());
        }
        if (request.description() != null) {
            project.setDescription(request.description());
        }
        project = projectRepository.save(project);
        auditLogService.record(AuditAction.UPDATE, AuditEntityType.PROJECT, project.getId(), Actor.USER, performedBy,
                "Updated project '" + project.getName() + "'");
        return project;
    }

    @Transactional
    public void softDelete(Long id, Long performedBy) {
        Project project = getActiveById(id);
        project.setDeletedAt(Instant.now());
        projectRepository.save(project);
        auditLogService.record(AuditAction.DELETE, AuditEntityType.PROJECT, project.getId(), Actor.USER, performedBy,
                "Soft-deleted project '" + project.getName() + "'");
    }

    @Transactional
    public Project restore(Long id, Long performedBy) {
        Project project = projectRepository.findById(id).orElseThrow(() -> NotFoundException.of("Project", id));
        if (!project.isDeleted()) {
            return project;
        }
        project.setDeletedAt(null);
        project = projectRepository.save(project);
        auditLogService.record(AuditAction.RESTORE, AuditEntityType.PROJECT, project.getId(), Actor.USER, performedBy,
                "Restored project '" + project.getName() + "'");
        return project;
    }
}
