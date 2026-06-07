package com.att.tdp.issueflow.project;

import com.att.tdp.issueflow.security.AuthenticatedUser;
import com.att.tdp.issueflow.ticket.AutoAssignmentService;
import com.att.tdp.issueflow.ticket.AutoAssignmentService.WorkloadEntry;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final AutoAssignmentService autoAssignmentService;

    @GetMapping
    public List<ProjectResponse> getAll() {
        return projectService.findAllActive().stream().map(ProjectResponse::from).toList();
    }

    @GetMapping("/deleted")
    @PreAuthorize("hasRole('ADMIN')")
    public List<ProjectResponse> getAllDeleted() {
        return projectService.findAllDeleted().stream().map(ProjectResponse::from).toList();
    }

    @GetMapping("/{projectId}")
    public ProjectResponse getById(@PathVariable Long projectId) {
        return ProjectResponse.from(projectService.getActiveById(projectId));
    }

    @PostMapping
    public ProjectResponse create(@Valid @RequestBody CreateProjectRequest request,
                                  @AuthenticationPrincipal AuthenticatedUser principal) {
        return ProjectResponse.from(projectService.create(request, principal.getId()));
    }

    @PatchMapping("/{projectId}")
    public ProjectResponse update(@PathVariable Long projectId,
                                  @Valid @RequestBody UpdateProjectRequest request,
                                  @AuthenticationPrincipal AuthenticatedUser principal) {
        return ProjectResponse.from(projectService.update(projectId, request, principal.getId()));
    }

    @DeleteMapping("/{projectId}")
    public void softDelete(@PathVariable Long projectId, @AuthenticationPrincipal AuthenticatedUser principal) {
        projectService.softDelete(projectId, principal.getId());
    }

    @PostMapping("/{projectId}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public ProjectResponse restore(@PathVariable Long projectId, @AuthenticationPrincipal AuthenticatedUser principal) {
        return ProjectResponse.from(projectService.restore(projectId, principal.getId()));
    }

    @GetMapping("/{projectId}/workload")
    public List<WorkloadEntry> workload(@PathVariable Long projectId) {
        projectService.getActiveById(projectId);
        return autoAssignmentService.workloadForProject(projectId);
    }
}
