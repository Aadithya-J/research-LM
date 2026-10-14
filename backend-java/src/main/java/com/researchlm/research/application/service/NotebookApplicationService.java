package com.researchlm.research.application.service;

import com.researchlm.research.application.dto.NotebookDtos;
import com.researchlm.research.application.dto.WorkflowDtos;
import com.researchlm.research.application.mapper.ResearchMapper;
import com.researchlm.research.domain.NotebookStatus;
import com.researchlm.research.infrastructure.persistence.entity.ChatEntity;
import com.researchlm.research.infrastructure.persistence.entity.FaqEntity;
import com.researchlm.research.infrastructure.persistence.entity.ProjectEntity;
import com.researchlm.research.infrastructure.persistence.entity.ResearchNotebookEntity;
import com.researchlm.research.infrastructure.persistence.entity.ResearchSourceEntity;
import com.researchlm.research.infrastructure.persistence.repository.ChatRepository;
import com.researchlm.research.infrastructure.persistence.repository.FaqRepository;
import com.researchlm.research.infrastructure.persistence.repository.NotebookOutputRepository;
import com.researchlm.research.infrastructure.persistence.repository.ProjectRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchNotebookRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchSourceRepository;
import com.researchlm.shared.exception.BadRequestException;
import com.researchlm.shared.exception.NotFoundException;
import com.researchlm.shared.api.CursorCodec;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.net.URI;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class NotebookApplicationService {

    private final ProjectRepository projectRepository;
    private final ResearchNotebookRepository notebookRepository;
    private final ResearchSourceRepository sourceRepository;
    private final ChatRepository chatRepository;
    private final NotebookOutputRepository notebookOutputRepository;
    private final FaqRepository faqRepository;
    private final WorkflowApplicationService workflowApplicationService;
    private final ResearchMapper mapper;

    public NotebookApplicationService(ProjectRepository projectRepository,
                                      ResearchNotebookRepository notebookRepository,
                                      ResearchSourceRepository sourceRepository,
                                      ChatRepository chatRepository,
                                      NotebookOutputRepository notebookOutputRepository,
                                      FaqRepository faqRepository,
                                      WorkflowApplicationService workflowApplicationService,
                                      ResearchMapper mapper) {
        this.projectRepository = projectRepository;
        this.notebookRepository = notebookRepository;
        this.sourceRepository = sourceRepository;
        this.chatRepository = chatRepository;
        this.notebookOutputRepository = notebookOutputRepository;
        this.faqRepository = faqRepository;
        this.workflowApplicationService = workflowApplicationService;
        this.mapper = mapper;
    }

    @Transactional
    @CachePut(cacheNames = "notebooks", key = "#ownerId.toString() + ':' + #result.id.toString()")
    public NotebookDtos.NotebookView createNotebook(UUID ownerId, NotebookDtos.CreateNotebookCommand command) {
        ProjectEntity project = projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(command.projectId(), ownerId)
                .orElseThrow(() -> new NotFoundException("Project not found"));

        if ((command.topic() == null || command.topic().isBlank()) && (command.sources() == null || command.sources().isEmpty())) {
            throw new BadRequestException("Either topic or sources must be provided");
        }
        if (command.topic() != null && !command.topic().isBlank() && command.topic().trim().length() < 3) {
            throw new BadRequestException("Topic must contain at least 3 characters");
        }

        ResearchNotebookEntity notebook = new ResearchNotebookEntity();
        notebook.setProjectId(project.getId());
        notebook.setOwnerId(ownerId);
        notebook.setTitle((command.title() == null || command.title().isBlank()) ? "Untitled Notebook" : command.title().trim());
        notebook.setTopic(command.topic() == null ? null : command.topic().trim());
        notebook.setStatus(NotebookStatus.IN_QUEUE);
        notebook.setStatusMessage("Notebook created and queued for processing");
        notebook.setCreatedBy(ownerId);
        notebook.setUpdatedBy(ownerId);
        notebook = notebookRepository.save(notebook);

        List<ResearchSourceEntity> sources = persistSources(ownerId, notebook.getId(), command.sources());

        ChatEntity chat = new ChatEntity();
        chat.setNotebookId(notebook.getId());
        chat.setTitle(notebook.getTitle());
        chat.setCreatedBy(ownerId);
        chat.setUpdatedBy(ownerId);
        chatRepository.save(chat);

        startNotebookResearchWorkflowIfNeeded(ownerId, notebook, command.topic(), sources);

        return mapper.toNotebookView(notebook, sources, null);
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "notebooks", key = "#ownerId.toString() + ':' + #notebookId.toString()")
    public NotebookDtos.NotebookView getNotebook(UUID ownerId, UUID notebookId) {
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(notebookId, ownerId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));

        List<ResearchSourceEntity> sources = sourceRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(notebookId);
        NotebookDtos.OutputView output = loadOutput(notebookId);
        return mapper.toNotebookView(notebook, sources, output);
    }

    @Transactional(readOnly = true)
    public List<NotebookDtos.NotebookView> listNotebooks(UUID ownerId, UUID projectId) {
        List<ResearchNotebookEntity> notebooks = (projectId == null)
                ? notebookRepository.findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(ownerId)
                : notebookRepository.findByProjectIdAndOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(projectId, ownerId);

        return notebooks.stream()
                .map(nb -> {
                    List<ResearchSourceEntity> sources = sourceRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(nb.getId());
                    NotebookDtos.OutputView output = loadOutput(nb.getId());
                    return mapper.toNotebookView(nb, sources, output);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<NotebookDtos.NotebookView> listNotebooksCursor(UUID ownerId,
                                                                 UUID projectId,
                                                                 CursorCodec.Cursor cursor,
                                                                 int size) {
        PageRequest pageRequest = PageRequest.of(0, size, Sort.by(
                Sort.Order.desc("updatedAt"), Sort.Order.desc("id")));
        List<ResearchNotebookEntity> notebooks = notebookRepository.findSliceByOwnerProjectAndCursor(
                ownerId,
                projectId,
                cursor == null ? null : cursor.updatedAt(),
                cursor == null ? null : cursor.id(),
                pageRequest
        );

        return notebooks.stream()
                .map(nb -> {
                    List<ResearchSourceEntity> sources = sourceRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(nb.getId());
                    NotebookDtos.OutputView output = loadOutput(nb.getId());
                    return mapper.toNotebookView(nb, sources, output);
                })
                .toList();
    }

    @Transactional
    @CacheEvict(cacheNames = "notebooks", key = "#ownerId.toString() + ':' + #notebookId.toString()")
    public NotebookDtos.NotebookView updateSources(UUID ownerId, UUID notebookId, NotebookDtos.UpdateSourcesCommand command) {
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(notebookId, ownerId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));

        if ((notebook.getTopic() == null || notebook.getTopic().isBlank())
                && (command.sources() == null || command.sources().isEmpty())) {
            throw new BadRequestException("Either topic or sources must be provided");
        }

        List<ResearchSourceEntity> existing = sourceRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(notebookId);
        OffsetDateTime now = OffsetDateTime.now();
        for (ResearchSourceEntity source : existing) {
            source.setDeletedAt(now);
            source.setUpdatedBy(ownerId);
        }
        sourceRepository.saveAll(existing);

        List<ResearchSourceEntity> newSources = persistSources(ownerId, notebookId, command.sources());

        notebook.setStatus(NotebookStatus.IN_QUEUE);
        notebook.setStatusMessage("Notebook sources updated and queued for processing");
        notebook.setUpdatedBy(ownerId);
        notebookRepository.save(notebook);

        startNotebookResearchWorkflowIfNeeded(ownerId, notebook, notebook.getTopic(), newSources);

        return mapper.toNotebookView(notebook, newSources, null);
    }

    @Transactional
    @CacheEvict(cacheNames = "notebooks", key = "#ownerId.toString() + ':' + #notebookId.toString()")
    public void retryNotebook(UUID ownerId, UUID notebookId) {
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(notebookId, ownerId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));

        notebook.setStatus(NotebookStatus.IN_QUEUE);
        notebook.setStatusMessage("Notebook queued for reprocessing");
        notebook.setUpdatedBy(ownerId);
        notebookRepository.save(notebook);

        List<ResearchSourceEntity> sources = sourceRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(notebookId);
        if ((notebook.getTopic() == null || notebook.getTopic().isBlank()) && sources.isEmpty()) {
            throw new BadRequestException("Notebook has no topic or sources to retry");
        }
        startNotebookResearchWorkflowIfNeeded(ownerId, notebook, notebook.getTopic(), sources);
    }

    @Transactional
    @CacheEvict(cacheNames = "notebooks", key = "#ownerId.toString() + ':' + #notebookId.toString()")
    public void softDeleteNotebook(UUID ownerId, UUID notebookId) {
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(notebookId, ownerId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));
        notebook.setDeletedAt(OffsetDateTime.now());
        notebook.setUpdatedBy(ownerId);
        notebookRepository.save(notebook);
    }

    @Transactional
    @CacheEvict(cacheNames = "notebooks", key = "#ownerId.toString() + ':' + #notebookId.toString()")
    public void startMindmapGeneration(UUID ownerId, UUID notebookId) {
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(notebookId, ownerId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));

        notebook.setStatus(NotebookStatus.IN_PROGRESS);
        notebook.setStatusMessage("Mindmap generation requested");
        notebook.setUpdatedBy(ownerId);
        notebookRepository.save(notebook);

        workflowApplicationService.start(
                new WorkflowDtos.StartWorkflowCommand(notebookId, WorkflowTypes.GENERATE_MINDMAP, null),
                ownerId
        );
    }

    @Transactional
    @CacheEvict(cacheNames = "notebooks", key = "#ownerId.toString() + ':' + #notebookId.toString()")
    public void startAudioOverviewGeneration(UUID ownerId, UUID notebookId) {
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(notebookId, ownerId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));

        notebook.setStatus(NotebookStatus.IN_PROGRESS);
        notebook.setStatusMessage("Audio overview generation requested");
        notebook.setUpdatedBy(ownerId);
        notebookRepository.save(notebook);

        workflowApplicationService.start(
                new WorkflowDtos.StartWorkflowCommand(notebookId, WorkflowTypes.GENERATE_AUDIO_OVERVIEW, null),
                ownerId
        );
    }

    @Transactional(readOnly = true)
    public NotebookDtos.OutputView getNotebookOutput(UUID notebookId) {
        return loadOutput(notebookId);
    }

    private NotebookDtos.OutputView loadOutput(UUID notebookId) {
        var outputOpt = notebookOutputRepository.findByNotebookIdAndDeletedAtIsNull(notebookId);
        var faqs = faqRepository.findByNotebookIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(notebookId);
        if (outputOpt.isEmpty() && faqs.isEmpty()) {
            return null;
        }

        return mapper.toOutputView(outputOpt.orElse(null), faqs);
    }

    private List<ResearchSourceEntity> persistSources(UUID ownerId, UUID notebookId, List<NotebookDtos.SourceInput> sourceInputs) {
        if (sourceInputs == null || sourceInputs.isEmpty()) {
            return List.of();
        }
        if (sourceInputs.size() > 100) {
            throw new BadRequestException("A notebook may contain at most 100 sources");
        }
        if (sourceInputs.stream().anyMatch(java.util.Objects::isNull)) {
            throw new BadRequestException("Source entries cannot be null");
        }

        Set<String> seen = new HashSet<>();
        List<ResearchSourceEntity> entities = sourceInputs.stream()
                .filter(input -> seen.add(sourceKey(input)))
                .map(input -> {
            validateSource(input);
            ResearchSourceEntity source = new ResearchSourceEntity();
            source.setNotebookId(notebookId);
            source.setSourceType(input.sourceType());
            source.setSourceUrl(normalize(input.sourceUrl()));
            source.setSourceLabel(normalize(input.sourceLabel()));
            source.setSourceContent(normalize(input.sourceContent()));
            source.setMetadata(input.metadata());
            source.setCreatedBy(ownerId);
            source.setUpdatedBy(ownerId);
            return source;
        }).toList();

        return sourceRepository.saveAll(entities);
    }

    private void validateSource(NotebookDtos.SourceInput input) {
        if (input == null || input.sourceType() == null) {
            throw new BadRequestException("Source type is required");
        }
        boolean hasUrl = input.sourceUrl() != null && !input.sourceUrl().isBlank();
        boolean hasContent = input.sourceContent() != null && !input.sourceContent().isBlank();
        if (!hasUrl && !hasContent) {
            throw new BadRequestException("Each source must include a URL or content");
        }
        if (input.sourceType() == com.researchlm.research.domain.SourceType.URL) {
            if (!hasUrl) {
                throw new BadRequestException("URL sources require sourceUrl");
            }
            try {
                URI uri = URI.create(input.sourceUrl().trim());
                if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                        || uri.getHost() == null) {
                    throw new IllegalArgumentException();
                }
            } catch (RuntimeException ex) {
                throw new BadRequestException("URL source must be a valid http(s) URL");
            }
        }
        if (input.sourceType() == com.researchlm.research.domain.SourceType.MANUAL && !hasContent) {
            throw new BadRequestException("Manual sources require sourceContent");
        }
    }

    private String sourceKey(NotebookDtos.SourceInput input) {
        return input.sourceType() + "|" + normalize(input.sourceUrl()) + "|" + normalize(input.sourceContent());
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private void startNotebookResearchWorkflowIfNeeded(UUID ownerId,
                                                       ResearchNotebookEntity notebook,
                                                       String topic,
                                                       List<ResearchSourceEntity> sources) {
        boolean hasTopic = topic != null && !topic.isBlank();
        boolean hasSources = sources != null && !sources.isEmpty();
        if (!hasTopic && !hasSources) {
            return;
        }

        JsonNode metadata = null;
        workflowApplicationService.start(
                new WorkflowDtos.StartWorkflowCommand(
                        notebook.getId(),
                        WorkflowTypes.NOTEBOOK_RESEARCH,
                        metadata
                ),
                ownerId
        );
    }
}
