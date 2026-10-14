package com.researchlm.research.application.service;

import com.researchlm.research.application.dto.ProjectDtos;
import com.researchlm.research.application.mapper.ResearchMapper;
import com.researchlm.research.domain.Visibility;
import com.researchlm.research.infrastructure.persistence.entity.ProjectEntity;
import com.researchlm.research.infrastructure.persistence.repository.ProjectRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchNotebookRepository;
import com.researchlm.shared.exception.BadRequestException;
import com.researchlm.shared.exception.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ProjectApplicationService {

    private final ProjectRepository projectRepository;
    private final ResearchNotebookRepository notebookRepository;
    private final ResearchMapper mapper;

    public ProjectApplicationService(ProjectRepository projectRepository,
                                     ResearchNotebookRepository notebookRepository,
                                     ResearchMapper mapper) {
        this.projectRepository = projectRepository;
        this.notebookRepository = notebookRepository;
        this.mapper = mapper;
    }

    @Transactional
    public ProjectDtos.ProjectView createProject(UUID ownerId, ProjectDtos.CreateProjectCommand command) {
        if (command.name() == null || command.name().isBlank()) {
            throw new BadRequestException("Project name is required");
        }

        ProjectEntity project = new ProjectEntity();
        project.setOwnerId(ownerId);
        project.setName(command.name().trim());
        project.setDescription(command.description());
        project.setVisibility(command.visibility() == null ? Visibility.PRIVATE : command.visibility());
        project.setCreatedBy(ownerId);
        project.setUpdatedBy(ownerId);

        return mapper.toProjectView(projectRepository.save(project));
    }

    @Transactional(readOnly = true)
    public List<ProjectDtos.ProjectView> listProjects(UUID ownerId) {
        return projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(ownerId)
                .stream()
                .map(mapper::toProjectView)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ProjectDtos.ProjectView> listProjectsPage(UUID ownerId, int page, int size) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt"));
        return projectRepository.findByOwnerIdAndDeletedAtIsNull(ownerId, pageRequest)
                .map(mapper::toProjectView);
    }

    @Transactional(readOnly = true)
    public ProjectDtos.ProjectView getProject(UUID ownerId, UUID projectId) {
        ProjectEntity project = projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(projectId, ownerId)
                .orElseThrow(() -> new NotFoundException("Project not found"));
        return mapper.toProjectView(project);
    }

    @Transactional
    public void softDeleteProject(UUID ownerId, UUID projectId) {
        ProjectEntity project = projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(projectId, ownerId)
                .orElseThrow(() -> new NotFoundException("Project not found"));
        project.setDeletedAt(java.time.OffsetDateTime.now());
        project.setUpdatedBy(ownerId);
        projectRepository.save(project);

        var notebooks = notebookRepository.findByProjectIdAndDeletedAtIsNull(projectId);
        var now = java.time.OffsetDateTime.now();
        notebooks.forEach(notebook -> {
            notebook.setDeletedAt(now);
            notebook.setUpdatedBy(ownerId);
        });
        notebookRepository.saveAll(notebooks);
    }
}
