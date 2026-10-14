package com.researchlm.research.api;

import com.researchlm.research.application.dto.ProjectDtos;
import com.researchlm.research.application.service.ProjectApplicationService;
import com.researchlm.research.domain.Visibility;
import com.researchlm.shared.api.PageResponse;
import com.researchlm.shared.security.support.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects")
@Validated
@PreAuthorize("hasAnyRole('USER','ADMIN')")
public class ProjectController {

    private final ProjectApplicationService projectService;
    private final CurrentUser currentUser;

    public ProjectController(ProjectApplicationService projectService, CurrentUser currentUser) {
        this.projectService = projectService;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<ProjectDtos.ProjectView> createProject(@Valid @RequestBody CreateProjectRequest request,
                                                                 Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        ProjectDtos.ProjectView created = projectService.createProject(
                userId,
                new ProjectDtos.CreateProjectCommand(request.name(), request.description(), request.visibility())
        );
        return ResponseEntity.created(URI.create("/api/v1/projects/" + created.id())).body(created);
    }

    @GetMapping
    public ResponseEntity<PageResponse<ProjectDtos.ProjectView>> listProjects(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            Authentication authentication
    ) {
        UUID userId = currentUser.id(authentication);
        var projectPage = projectService.listProjectsPage(userId, page, size);
        return ResponseEntity.ok(new PageResponse<>(
                projectPage.getContent(),
                projectPage.getNumber(),
                projectPage.getSize(),
                projectPage.getTotalElements()
        ));
    }

    @GetMapping("/{projectId}")
    public ResponseEntity<ProjectDtos.ProjectView> getProject(@PathVariable UUID projectId,
                                                               Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        return ResponseEntity.ok(projectService.getProject(userId, projectId));
    }

    @DeleteMapping("/{projectId}")
    public ResponseEntity<Void> deleteProject(@PathVariable UUID projectId,
                                              Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        projectService.softDeleteProject(userId, projectId);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    public record CreateProjectRequest(
            @NotBlank @Size(max = 180) String name,
            @Size(max = 5000) String description,
            Visibility visibility
    ) {}
}
