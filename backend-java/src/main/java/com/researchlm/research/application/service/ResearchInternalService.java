package com.researchlm.research.application.service;

import com.researchlm.auth.infrastructure.persistence.UserRepository;
import com.researchlm.research.api.ResearchInternalController;
import com.researchlm.research.application.dto.WorkflowDtos;
import com.researchlm.research.application.dto.ResearchTaskDtos;
import com.researchlm.research.domain.NotebookStatus;
import com.researchlm.research.domain.SourceType;
import com.researchlm.research.infrastructure.persistence.entity.ChatEntity;
import com.researchlm.research.infrastructure.persistence.entity.ResearchNotebookEntity;
import com.researchlm.research.infrastructure.persistence.entity.ResearchSourceEntity;
import com.researchlm.research.infrastructure.persistence.entity.WorkflowExecutionEntity;
import com.researchlm.research.infrastructure.persistence.repository.ChatRepository;
import com.researchlm.research.infrastructure.persistence.repository.NotebookOutputRepository;
import com.researchlm.research.infrastructure.persistence.repository.FaqRepository;
import com.researchlm.research.infrastructure.persistence.repository.ProjectRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchNotebookRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchSourceRepository;
import com.researchlm.research.infrastructure.persistence.repository.WorkflowExecutionRepository;
import com.researchlm.shared.exception.BadRequestException;
import com.researchlm.shared.exception.NotFoundException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.time.OffsetDateTime;
import java.util.stream.Collectors;
import java.net.URI;

/**
 * Internal service that handles notebook research requests forwarded from the Next.js BFF.
 * Uses a fixed SYSTEM project and user so that the frontend session model does not need
 * to be replicated in the Java backend.
 */
@Service
public class ResearchInternalService {

    private static final Logger log = LoggerFactory.getLogger(ResearchInternalService.class);

    /**
     * Well-known fixed IDs used for all notebooks created via the internal (BFF) path.
     * The user and project rows are created automatically on first use.
     */
    public static final UUID SYSTEM_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final UUID SYSTEM_PROJECT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final UserRepository userRepository;
    private final ResearchNotebookRepository notebookRepository;
    private final ResearchSourceRepository sourceRepository;
    private final ChatRepository chatRepository;
    private final ProjectRepository projectRepository;
    private final WorkflowApplicationService workflowApplicationService;
    private final WorkflowExecutionRepository workflowExecutionRepository;
    private final NotebookOutputRepository notebookOutputRepository;
    private final FaqRepository faqRepository;
    private final ObjectMapper objectMapper;

    public ResearchInternalService(UserRepository userRepository,
                                   ResearchNotebookRepository notebookRepository,
                                   ResearchSourceRepository sourceRepository,
                                   ChatRepository chatRepository,
                                   ProjectRepository projectRepository,
                                   WorkflowApplicationService workflowApplicationService,
                                   WorkflowExecutionRepository workflowExecutionRepository,
                                   NotebookOutputRepository notebookOutputRepository,
                                   FaqRepository faqRepository,
                                   ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.notebookRepository = notebookRepository;
        this.sourceRepository = sourceRepository;
        this.chatRepository = chatRepository;
        this.projectRepository = projectRepository;
        this.workflowApplicationService = workflowApplicationService;
        this.workflowExecutionRepository = workflowExecutionRepository;
        this.notebookOutputRepository = notebookOutputRepository;
        this.faqRepository = faqRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Creates (or re-uses) a research notebook with the given ID and kicks off a
     * NOTEBOOK_RESEARCH workflow.
     *
     * @param notebookIdStr string UUID that matches the ID already stored in the
     *                      Next.js Prisma database
     * @param topic         optional research topic
     * @param sources       optional list of source inputs
     */
    @Transactional
    public UUID startResearch(String notebookIdStr,
                              String topic,
                              List<ResearchInternalController.SourceRequest> sources) {
        UUID notebookId = UUID.fromString(notebookIdStr);
        List<ResearchInternalController.SourceRequest> validSources = validSources(sources);
        if (topic != null && !topic.isBlank() && topic.trim().length() < 3) {
            throw new BadRequestException("Topic must contain at least 3 characters");
        }
        if ((topic == null || topic.isBlank()) && validSources.isEmpty()) {
            throw new BadRequestException("Either topic or sources must be provided");
        }

        // Seed the well-known identities with idempotent INSERT ... ON CONFLICT
        // statements before creating rows that reference them.
        ensureSystemUser();
        ensureSystemProject();

        // Idempotent: reuse an existing notebook record with the same ID if present
        ResearchNotebookEntity notebook = notebookRepository.findById(notebookId).map(existing -> {
            if (existing.getDeletedAt() != null) {
                throw new BadRequestException("Notebook has been deleted");
            }
            if (!SYSTEM_USER_ID.equals(existing.getOwnerId()) || !SYSTEM_PROJECT_ID.equals(existing.getProjectId())) {
                throw new BadRequestException("Notebook is owned by a different backend account");
            }
            if (topic != null && !topic.isBlank()) {
                existing.setTopic(topic.trim());
            }
            existing.setStatus(NotebookStatus.IN_QUEUE);
            existing.setStatusMessage("Queued via internal BFF endpoint");
            existing.setUpdatedBy(SYSTEM_USER_ID);
            return existing;
        }).orElseGet(() -> {
            ResearchNotebookEntity nb = new ResearchNotebookEntity();
            nb.setId(notebookId);
            nb.setProjectId(SYSTEM_PROJECT_ID);
            nb.setOwnerId(SYSTEM_USER_ID);
            nb.setTitle("Notebook " + notebookIdStr.substring(0, 8));
            nb.setTopic(topic == null ? null : topic.trim());
            nb.setStatus(NotebookStatus.IN_QUEUE);
            nb.setStatusMessage("Queued via internal BFF endpoint");
            nb.setCreatedBy(SYSTEM_USER_ID);
            nb.setUpdatedBy(SYSTEM_USER_ID);
            return notebookRepository.save(nb);
        });
        notebook = notebookRepository.save(notebook);

        // The client always sends its complete source list. Keep matching rows
        // so a retry does not duplicate them, and retire rows it removed.
        if (!validSources.isEmpty()) {
            List<ResearchSourceEntity> existingSources = sourceRepository
                    .findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(notebookId);
            Set<String> requestedSources = validSources.stream()
                    .map(this::sourceKey)
                    .collect(Collectors.toSet());
            List<ResearchSourceEntity> removedSources = existingSources.stream()
                    .filter(existing -> !requestedSources.contains(sourceKey(existing)))
                    .toList();
            OffsetDateTime now = OffsetDateTime.now();
            removedSources.forEach(source -> {
                source.setDeletedAt(now);
                source.setUpdatedBy(SYSTEM_USER_ID);
            });
            sourceRepository.saveAll(removedSources);

            Set<String> seenSources = new HashSet<>();
            List<ResearchSourceEntity> sourceEntities = validSources.stream()
                    .filter(s -> seenSources.add(sourceKey(s)))
                    .filter(s -> existingSources.stream().noneMatch(existing -> sameSource(existing, s)))
                    .map(s -> {
                        ResearchSourceEntity se = new ResearchSourceEntity();
                        se.setNotebookId(notebookId);
                        se.setSourceType(mapSourceType(s.source_type()));
                        se.setSourceUrl(normalize(s.source_url()));
                        se.setSourceContent(normalize(s.source_content()));
                        se.setCreatedBy(SYSTEM_USER_ID);
                        se.setUpdatedBy(SYSTEM_USER_ID);
                        return se;
                    })
                    .toList();
            if (!sourceEntities.isEmpty()) {
                sourceRepository.saveAll(sourceEntities);
            }
        }

        // Ensure a chat thread exists for this notebook
        ResearchNotebookEntity notebookForChat = notebook;
        chatRepository.findByNotebookIdAndDeletedAtIsNull(notebookId).orElseGet(() -> {
            ChatEntity chat = new ChatEntity();
            chat.setNotebookId(notebookId);
            chat.setTitle(notebookForChat.getTitle());
            chat.setCreatedBy(SYSTEM_USER_ID);
            chat.setUpdatedBy(SYSTEM_USER_ID);
            return chatRepository.save(chat);
        });

        // Start the research workflow
        UUID workflowId = workflowApplicationService.start(
                new WorkflowDtos.StartWorkflowCommand(notebookId, WorkflowTypes.NOTEBOOK_RESEARCH, null),
                SYSTEM_USER_ID
        ).id();

        log.info("Research workflow {} queued for notebook {}", workflowId, notebookId);
        return workflowId;
    }

    @Transactional
    public UUID startMindmap(String notebookIdStr) {
        return startDerivedWorkflow(notebookIdStr, WorkflowTypes.GENERATE_MINDMAP);
    }

    @Transactional
    public UUID startAudioOverview(String notebookIdStr) {
        return startDerivedWorkflow(notebookIdStr, WorkflowTypes.GENERATE_AUDIO_OVERVIEW);
    }

    @Transactional(readOnly = true)
    public ResearchTaskDtos.TaskStatusResponse getTaskStatus(UUID taskId) {
        WorkflowExecutionEntity workflow = workflowExecutionRepository.findById(taskId)
                .filter(entity -> entity.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException("Task not found"));
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndDeletedAtIsNull(workflow.getNotebookId())
                .orElseThrow(() -> new NotFoundException("Notebook not found"));

        List<ResearchTaskDtos.SourceView> sources = sourceRepository
                .findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(notebook.getId())
                .stream()
                .map(source -> new ResearchTaskDtos.SourceView(
                        source.getSourceType().name(), source.getSourceUrl(), source.getSourceContent()))
                .toList();

        JsonNode result = workflow.getStatus() == com.researchlm.research.domain.WorkflowStatus.COMPLETED
                ? toResult(notebook, sources)
                : null;

        return new ResearchTaskDtos.TaskStatusResponse(
                workflow.getId(),
                notebook.getId(),
                taskTopic(workflow, notebook),
                sources,
                taskStatus(workflow),
                workflow.getCreatedAt(),
                result,
                workflow.getErrorMessage(),
                workflow.getStatus().name().equals("COMPLETED") ? workflow.getCompletedAt() : null,
                workflow.getStatus().name().equals("FAILED") ? workflow.getCompletedAt() : null
        );
    }

    // ---------------------------------------------------------------------------
    // Bootstrap helpers use idempotent native inserts. PostgreSQL makes rows
    // inserted earlier in the same transaction visible to the FK checks below.
    // ---------------------------------------------------------------------------

    @Transactional
    public void ensureSystemUser() {
        if (userRepository.insertSystemUser(
                SYSTEM_USER_ID, "system@internal.researchlm", "System") == 1) {
            log.info("Created system user {}", SYSTEM_USER_ID);
        }
    }

    @Transactional
    public void ensureSystemProject() {
        if (projectRepository.insertSystemProject(
                SYSTEM_PROJECT_ID, SYSTEM_USER_ID, "Default (Internal)") == 1) {
            log.info("Created system project {}", SYSTEM_PROJECT_ID);
        }
    }

    // ---------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------

    private SourceType mapSourceType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Source type is required");
        }
        return switch (raw.trim().toUpperCase()) {
            case "URL", "WEB_URL" -> SourceType.URL;
            case "UPLOAD", "FILE" -> SourceType.UPLOAD;
            case "MANUAL" -> SourceType.MANUAL;
            default -> throw new BadRequestException("Unsupported source type: " + raw);
        };
    }

    private List<ResearchInternalController.SourceRequest> validSources(
            List<ResearchInternalController.SourceRequest> sources) {
        if (sources == null) {
            return List.of();
        }
        if (sources.size() > 100) {
            throw new BadRequestException("A notebook may contain at most 100 sources");
        }
        if (sources.stream().anyMatch(java.util.Objects::isNull)) {
            throw new BadRequestException("Source entries cannot be null");
        }
        return sources.stream()
                .peek(source -> {
                    if ((source.source_url() == null || source.source_url().isBlank())
                            && (source.source_content() == null || source.source_content().isBlank())) {
                        throw new BadRequestException("Each source must include a URL or content");
                    }
                    SourceType sourceType = mapSourceType(source.source_type());
                    if (sourceType == SourceType.MANUAL
                            && (source.source_content() == null || source.source_content().isBlank())) {
                        throw new BadRequestException("Manual sources require source_content");
                    }
                    if (sourceType == SourceType.URL) {
                        validateUrl(source.source_url());
                    }
                })
                .toList();
    }

    private boolean sameSource(ResearchSourceEntity existing,
                               ResearchInternalController.SourceRequest candidate) {
        return sourceKey(existing).equals(sourceKey(candidate));
    }

    private String sourceKey(ResearchInternalController.SourceRequest source) {
        return mapSourceType(source.source_type()) + "|"
                + normalize(source.source_url()) + "|" + normalize(source.source_content());
    }

    private String sourceKey(ResearchSourceEntity source) {
        return source.getSourceType() + "|"
                + normalize(source.getSourceUrl()) + "|" + normalize(source.getSourceContent());
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private void validateUrl(String rawUrl) {
        try {
            URI uri = URI.create(rawUrl.trim());
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null) {
                throw new IllegalArgumentException();
            }
        } catch (RuntimeException ex) {
            throw new BadRequestException("URL source must be a valid http(s) URL");
        }
    }

    private UUID startDerivedWorkflow(String notebookIdStr, String workflowType) {
        UUID notebookId = UUID.fromString(notebookIdStr);
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndDeletedAtIsNull(notebookId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));
        if (!SYSTEM_USER_ID.equals(notebook.getOwnerId()) || !SYSTEM_PROJECT_ID.equals(notebook.getProjectId())) {
            throw new BadRequestException("Notebook is owned by a different backend account");
        }
        return workflowApplicationService.start(
                new WorkflowDtos.StartWorkflowCommand(notebookId, workflowType, null),
                SYSTEM_USER_ID
        ).id();
    }

    private JsonNode toResult(ResearchNotebookEntity notebook, List<ResearchTaskDtos.SourceView> sources) {
        var outputOpt = notebookOutputRepository.findByNotebookIdAndDeletedAtIsNull(notebook.getId());
        var faqs = faqRepository.findByNotebookIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(notebook.getId());
        if (outputOpt.isEmpty() && faqs.isEmpty()) {
            return null;
        }
        ObjectNode result = objectMapper.createObjectNode();
        outputOpt.ifPresent(output -> {
            if (output.getSummary() != null) {
                result.put("summary", output.getSummary());
                // The Python task result calls the main research artifact
                // blog_post; keeping both names makes migration consumers
                // tolerant of either backend.
                result.put("blog_post", output.getSummary());
            }
            if (output.getMindmap() != null) result.set("mindmap", output.getMindmap());
            if (output.getAudioOverviewUrl() != null) result.put("audioOverviewUrl", output.getAudioOverviewUrl());
        });
        result.put("title", notebook.getTitle());
        var faqItems = result.putArray("faq");
        faqs.forEach(faq -> {
                    ObjectNode item = objectMapper.createObjectNode();
                    item.put("question", faq.getQuestion());
                    item.put("answer", faq.getAnswer());
                    faqItems.add(item);
                });
        var links = result.putArray("links");
        sources.stream()
                .filter(source -> "URL".equals(source.sourceType()) && source.sourceUrl() != null)
                .forEach(source -> links.add(source.sourceUrl()));
        return result.isEmpty() ? null : result;
    }

    private String taskStatus(WorkflowExecutionEntity workflow) {
        return switch (workflow.getStatus()) {
            case PENDING -> "queued";
            case RUNNING -> "running";
            case COMPLETED -> "completed";
            case FAILED, CANCELLED -> "failed";
        };
    }

    private String taskTopic(WorkflowExecutionEntity workflow, ResearchNotebookEntity notebook) {
        return switch (workflow.getWorkflowType()) {
            case WorkflowTypes.GENERATE_AUDIO_OVERVIEW -> "audio_overview";
            case WorkflowTypes.GENERATE_MINDMAP -> "mindmap";
            default -> notebook.getTopic();
        };
    }
}
