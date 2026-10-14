package com.researchlm.agent.application;

import com.researchlm.integration.client.ClientNotebookStatusSync;
import com.researchlm.integration.client.ClientNotebookOutputSync;
import com.researchlm.integration.audio.AudioGenerationService;
import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.AgentPlan;
import com.researchlm.agent.domain.AgentStep;
import com.researchlm.agent.domain.ConversationMemoryStore;
import com.researchlm.research.application.service.ChatApplicationService;
import com.researchlm.research.application.service.WorkflowApplicationService;
import com.researchlm.research.application.service.WorkflowTypes;
import com.researchlm.research.domain.AgentExecutionStatus;
import com.researchlm.research.domain.NotebookStatus;
import com.researchlm.research.infrastructure.persistence.entity.AgentExecutionEntity;
import com.researchlm.research.infrastructure.persistence.entity.AudioOverviewEntity;
import com.researchlm.research.infrastructure.persistence.entity.FaqEntity;
import com.researchlm.research.infrastructure.persistence.entity.MindmapEntity;
import com.researchlm.research.infrastructure.persistence.entity.NotebookOutputEntity;
import com.researchlm.research.infrastructure.persistence.entity.ResearchNotebookEntity;
import com.researchlm.research.infrastructure.persistence.entity.WorkflowExecutionEntity;
import com.researchlm.research.infrastructure.persistence.repository.AgentExecutionRepository;
import com.researchlm.research.infrastructure.persistence.repository.AudioOverviewRepository;
import com.researchlm.research.infrastructure.persistence.repository.FaqRepository;
import com.researchlm.research.infrastructure.persistence.repository.MindmapRepository;
import com.researchlm.research.infrastructure.persistence.repository.NotebookOutputRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchNotebookRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchSourceRepository;
import com.researchlm.research.infrastructure.persistence.repository.WorkflowExecutionRepository;
import com.researchlm.shared.exception.NotFoundException;
import com.researchlm.shared.realtime.WorkflowProgressEvent;
import com.researchlm.shared.realtime.WorkflowRealtimePublisher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

@Service
public class AgentWorkflowEngine {

    private static final Logger log = LoggerFactory.getLogger(AgentWorkflowEngine.class);

    private final WorkflowExecutionRepository workflowExecutionRepository;
    private final AgentExecutionRepository agentExecutionRepository;
    private final ResearchNotebookRepository notebookRepository;
    private final ResearchSourceRepository sourceRepository;
    private final NotebookOutputRepository notebookOutputRepository;
    private final FaqRepository faqRepository;
    private final MindmapRepository mindmapRepository;
    private final AudioOverviewRepository audioOverviewRepository;
    private final WorkflowApplicationService workflowApplicationService;
    private final ChatApplicationService chatApplicationService;
    private final AgentRegistry agentRegistry;
    private final AgentPlanFactory planFactory;
    private final ConversationMemoryStore memoryStore;
    private final ExecutorService workflowExecutor;
    private final ObjectMapper objectMapper;
    private final WorkflowRealtimePublisher realtimePublisher;
    private final ClientNotebookStatusSync clientNotebookStatusSync;
    private final ClientNotebookOutputSync clientNotebookOutputSync;
    private final AudioGenerationService audioGenerationService;
    private final CacheManager cacheManager;

    public AgentWorkflowEngine(WorkflowExecutionRepository workflowExecutionRepository,
                               AgentExecutionRepository agentExecutionRepository,
                               ResearchNotebookRepository notebookRepository,
                               ResearchSourceRepository sourceRepository,
                               NotebookOutputRepository notebookOutputRepository,
                               FaqRepository faqRepository,
                               MindmapRepository mindmapRepository,
                               AudioOverviewRepository audioOverviewRepository,
                               WorkflowApplicationService workflowApplicationService,
                               ChatApplicationService chatApplicationService,
                               AgentRegistry agentRegistry,
                               AgentPlanFactory planFactory,
                               ConversationMemoryStore memoryStore,
                               ExecutorService workflowExecutor,
                               ObjectMapper objectMapper,
                               WorkflowRealtimePublisher realtimePublisher,
                               ClientNotebookStatusSync clientNotebookStatusSync,
                               ClientNotebookOutputSync clientNotebookOutputSync,
                               AudioGenerationService audioGenerationService,
                               CacheManager cacheManager) {
        this.workflowExecutionRepository = workflowExecutionRepository;
        this.agentExecutionRepository = agentExecutionRepository;
        this.notebookRepository = notebookRepository;
        this.sourceRepository = sourceRepository;
        this.notebookOutputRepository = notebookOutputRepository;
        this.faqRepository = faqRepository;
        this.mindmapRepository = mindmapRepository;
        this.audioOverviewRepository = audioOverviewRepository;
        this.workflowApplicationService = workflowApplicationService;
        this.chatApplicationService = chatApplicationService;
        this.agentRegistry = agentRegistry;
        this.planFactory = planFactory;
        this.memoryStore = memoryStore;
        this.workflowExecutor = workflowExecutor;
        this.objectMapper = objectMapper;
        this.realtimePublisher = realtimePublisher;
        this.clientNotebookStatusSync = clientNotebookStatusSync;
        this.clientNotebookOutputSync = clientNotebookOutputSync;
        this.audioGenerationService = audioGenerationService;
        this.cacheManager = cacheManager;
    }

    public void execute(UUID workflowExecutionId, UUID actorId) {
        WorkflowExecutionEntity workflow = workflowExecutionRepository.findById(workflowExecutionId)
                .orElseThrow(() -> new NotFoundException("Workflow not found"));

        workflowApplicationService.markRunning(workflowExecutionId);
        updateNotebookStatus(workflow, NotebookStatus.IN_PROGRESS,
                "Workflow running: " + workflow.getWorkflowType(), actorId);
        publishProgress(new WorkflowProgressEvent(
                workflowExecutionId,
                workflow.getNotebookId(),
                "RUNNING",
                "workflow",
                "Workflow started",
                OffsetDateTime.now()
        ));

        AgentPlan plan = planFactory.forWorkflowType(workflow.getWorkflowType());
        Map<String, JsonNode> memory = memoryStore.load(workflowExecutionId);
        JsonNode currentInput = buildInitialInput(workflow);
        // Keep the original notebook context available to every step. The
        // output of the previous agent is the step input, but replacing the
        // context entirely made later agents (summary, FAQ, mindmap, chat)
        // operate on a lossy JSON fragment instead of the research sources.
        memory.putIfAbsent("NOTEBOOK_CONTEXT", currentInput);

        try {
            for (AgentStep step : plan.steps()) {
                publishProgress(new WorkflowProgressEvent(
                        workflowExecutionId,
                        workflow.getNotebookId(),
                        "RUNNING",
                        step.agentType().name(),
                        "Executing " + step.agentType().name(),
                        OffsetDateTime.now()
                ));
                AgentExecutionResult stepResult = executeStepWithRetry(workflow, step, currentInput, memory, actorId);
                if (!stepResult.success()) {
                    throw new IllegalStateException(stepResult.errorMessage());
                }
                if (stepResult.output() != null) {
                    memory.put(step.agentType().name(), stepResult.output());
                    currentInput = stepResult.output();
                }
                memoryStore.save(workflowExecutionId, memory);
            }

            if (WorkflowTypes.CHAT_ANSWER.equals(workflow.getWorkflowType()) && currentInput != null) {
                JsonNode answerInput = memory.getOrDefault("ANSWER_GENERATOR", currentInput);
                chatApplicationService.appendAssistantMessage(
                        workflow.getNotebookId(),
                        actorId,
                        assistantContent(answerInput)
                );
            }

            if (WorkflowTypes.GENERATE_AUDIO_OVERVIEW.equals(workflow.getWorkflowType())) {
                JsonNode podcast = memory.get("PODCAST");
                if (podcast != null) {
                    AudioGenerationService.GeneratedAudio audio = audioGenerationService.generate(
                            podcast, workflow.getNotebookId());
                    var enrichedPodcast = podcast.deepCopy();
                    if (enrichedPodcast.isObject()) {
                        ((com.fasterxml.jackson.databind.node.ObjectNode) enrichedPodcast)
                                .put("audioOverviewUrl", audio.url())
                                .put("storageProvider", "MINIO");
                        memory.put("PODCAST", enrichedPodcast);
                    }
                }
                podcast = memory.get("PODCAST");
                String audioUrl = audioUrl(podcast);
                if (!isHttpUrl(audioUrl)) {
                    throw new IllegalStateException(
                            "Audio overview could not be generated because TTS/storage is not configured");
                }
            }

            persistWorkflowOutputs(workflow.getNotebookId(), memory);
            safeClientOutputSync(workflow.getNotebookId(), memory);

            workflowApplicationService.markCompleted(workflowExecutionId);
            updateNotebookStatus(workflow, NotebookStatus.PROCESSED,
                    "Workflow completed: " + workflow.getWorkflowType(), actorId);
            publishProgress(new WorkflowProgressEvent(
                    workflowExecutionId,
                    workflow.getNotebookId(),
                    "COMPLETED",
                    "workflow",
                    "Workflow completed",
                    OffsetDateTime.now()
            ));
        } catch (Exception e) {
            workflowApplicationService.markFailed(workflowExecutionId, e.getMessage());
            updateNotebookStatus(workflow, NotebookStatus.ERROR,
                    "Workflow failed: " + e.getMessage(), actorId);
            publishProgress(new WorkflowProgressEvent(
                    workflowExecutionId,
                    workflow.getNotebookId(),
                    "FAILED",
                    "workflow",
                    e.getMessage(),
                    OffsetDateTime.now()
            ));
            if (WorkflowTypes.GENERATE_AUDIO_OVERVIEW.equals(workflow.getWorkflowType())) {
                safeClientDerivedFailure(workflow.getNotebookId(), ClientNotebookOutputSync.Extra.AUDIO);
            } else if (WorkflowTypes.GENERATE_MINDMAP.equals(workflow.getWorkflowType())) {
                safeClientDerivedFailure(workflow.getNotebookId(), ClientNotebookOutputSync.Extra.MAP);
            }
        } finally {
            memoryStore.clear(workflowExecutionId);
            evictNotebookCache(workflow.getNotebookId());
        }
    }

    /**
     * Only the main research workflow drives the notebook status. A failed
     * mindmap, audio, or chat workflow must not mark an already processed
     * notebook as broken; those report through their own output field.
     */
    private void updateNotebookStatus(WorkflowExecutionEntity workflow, NotebookStatus status,
                                      String message, UUID actorId) {
        if (!WorkflowTypes.NOTEBOOK_RESEARCH.equals(workflow.getWorkflowType())) {
            return;
        }
        notebookRepository.findByIdAndDeletedAtIsNull(workflow.getNotebookId()).ifPresent(notebook -> {
            notebook.setStatus(status);
            notebook.setStatusMessage(message);
            notebook.setUpdatedBy(actorId);
            notebookRepository.save(notebook);
        });
        evictNotebookCache(workflow.getNotebookId());
        safeClientStatusSync(workflow.getNotebookId(), status, message);
    }

    private void evictNotebookCache(UUID notebookId) {
        try {
            notebookRepository.findByIdAndDeletedAtIsNull(notebookId).ifPresent(notebook -> {
                Cache cache = cacheManager.getCache("notebooks");
                if (cache != null) {
                    cache.evict(notebook.getOwnerId() + ":" + notebookId);
                }
            });
        } catch (RuntimeException ex) {
            log.warn("Unable to evict cached notebook {}: {}", notebookId, ex.getMessage());
        }
    }

    private void persistWorkflowOutputs(UUID notebookId, Map<String, JsonNode> memory) {
        JsonNode summaryNode = memory.get("SUMMARY");
        String summary = summaryNode != null && summaryNode.has("summary")
                ? summaryNode.get("summary").asText()
                : null;

        JsonNode mindmapNode = memory.get("MINDMAP");
        JsonNode mindmapPayload = mindmapNode != null && mindmapNode.has("mindmap")
                ? mindmapNode
                : null;

        JsonNode podcastNode = memory.get("PODCAST");
        String audioOverviewUrl = audioUrl(podcastNode);

        if (audioOverviewUrl != null && !isHttpUrl(audioOverviewUrl)) {
            audioOverviewUrl = null;
        }

        JsonNode faqNode = memory.get("FAQ");
        boolean hasFaqs = faqNode != null && faqNode.has("faqs") && faqNode.get("faqs").isArray();
        if (summary == null && mindmapPayload == null && audioOverviewUrl == null && !hasFaqs) {
            return;
        }

        NotebookOutputEntity output = notebookOutputRepository
                .findByNotebookIdAndDeletedAtIsNull(notebookId)
                .orElseGet(NotebookOutputEntity::new);
        output.setNotebookId(notebookId);

        if (summary != null) {
            output.setSummary(summary);
        } else if (output.getSummary() == null) {
            // The client schema requires a summary even when a workflow only
            // produces a mindmap or audio output.
            output.setSummary("");
        }
        if (mindmapPayload != null) {
            output.setMindmap(mindmapPayload);
        }
        if (audioOverviewUrl != null) {
            output.setAudioOverviewUrl(audioOverviewUrl);
        }
        notebookOutputRepository.save(output);

        if (mindmapPayload != null) {
            OffsetDateTime now = OffsetDateTime.now();
            var existingMindmaps = mindmapRepository
                    .findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtDesc(notebookId);
            existingMindmaps.forEach(existing -> existing.setDeletedAt(now));
            mindmapRepository.saveAll(existingMindmaps);
            MindmapEntity mindmap = new MindmapEntity();
            mindmap.setNotebookId(notebookId);
            mindmap.setTitle("Generated Mindmap");
            mindmap.setPayload(mindmapPayload);
            mindmap.setStatus("COMPLETED");
            mindmapRepository.save(mindmap);
        }

        if (hasFaqs) {
            OffsetDateTime now = OffsetDateTime.now();
            var existingFaqs = faqRepository
                    .findByNotebookIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(notebookId);
            existingFaqs.forEach(existing -> existing.setDeletedAt(now));
            faqRepository.saveAll(existingFaqs);
            int position = 0;
            for (JsonNode faqItem : faqNode.get("faqs")) {
                if (faqItem.has("question") && faqItem.has("answer")) {
                    FaqEntity faq = new FaqEntity();
                    faq.setNotebookId(notebookId);
                    faq.setQuestion(faqItem.get("question").asText());
                    faq.setAnswer(faqItem.get("answer").asText());
                    faq.setPosition(position++);
                    faqRepository.save(faq);
                }
            }
        }

        if (audioOverviewUrl != null) {
            OffsetDateTime now = OffsetDateTime.now();
            var existingAudio = audioOverviewRepository
                    .findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtDesc(notebookId);
            existingAudio.forEach(existing -> existing.setDeletedAt(now));
            audioOverviewRepository.saveAll(existingAudio);
            AudioOverviewEntity audio = new AudioOverviewEntity();
            audio.setNotebookId(notebookId);
            audio.setStatus("COMPLETED");
            audio.setAudioUrl(audioOverviewUrl);
            audio.setStorageProvider(podcastNode == null
                    ? "MINIO" : podcastNode.path("storageProvider").asText("MINIO"));
            if (podcastNode != null && podcastNode.has("transcript")) {
                audio.setTranscript(podcastNode.get("transcript"));
            }
            audioOverviewRepository.save(audio);
        }
    }

    private AgentExecutionResult executeStepWithRetry(WorkflowExecutionEntity workflow,
                                                      AgentStep step,
                                                      JsonNode input,
                                                      Map<String, JsonNode> memory,
                                                      UUID actorId) {
        int attempts = Math.max(step.maxRetries(), 1);
        AgentExecutionResult lastResult = AgentExecutionResult.fail("Agent execution failed");

        for (int attempt = 1; attempt <= attempts; attempt++) {
            AgentExecutionEntity execution = createExecutionRecord(workflow, step, input, actorId, attempt - 1);
            CompletableFuture<AgentExecutionResult> future = null;
            try {
                AgentExecutionContext context = new AgentExecutionContext(
                        workflow.getId(),
                        workflow.getNotebookId(),
                        workflow.getWorkflowType(),
                        input,
                        memory
                );

                future = CompletableFuture.supplyAsync(
                        () -> agentRegistry.get(step.agentType()).execute(context),
                        workflowExecutor
                );

                AgentExecutionResult result = future.orTimeout(step.timeoutMs(), TimeUnit.MILLISECONDS).join();

                if (result.success()) {
                    execution.setStatus(AgentExecutionStatus.COMPLETED);
                    execution.setCompletedAt(OffsetDateTime.now());
                    execution.setOutputPayload(result.output());
                    execution.setUpdatedBy(actorId);
                    agentExecutionRepository.save(execution);
                    return result;
                }

                execution.setStatus(AgentExecutionStatus.FAILED);
                execution.setCompletedAt(OffsetDateTime.now());
                execution.setErrorMessage(result.errorMessage());
                execution.setUpdatedBy(actorId);
                agentExecutionRepository.save(execution);
                lastResult = result;
            } catch (Exception ex) {
                execution.setStatus(attempt < attempts ? AgentExecutionStatus.RETRYING : AgentExecutionStatus.TIMED_OUT);
                execution.setCompletedAt(OffsetDateTime.now());
                execution.setErrorMessage(ex.getMessage());
                execution.setUpdatedBy(actorId);
                agentExecutionRepository.save(execution);
                lastResult = AgentExecutionResult.fail(ex.getMessage());
            } finally {
                if (future != null && !future.isDone()) {
                    future.cancel(true);
                }
            }
        }

        return lastResult;
    }

    private AgentExecutionEntity createExecutionRecord(WorkflowExecutionEntity workflow,
                                                       AgentStep step,
                                                       JsonNode input,
                                                       UUID actorId,
                                                       int retryCount) {
        AgentExecutionEntity execution = new AgentExecutionEntity();
        execution.setWorkflowExecutionId(workflow.getId());
        execution.setAgentName(step.agentType().name());
        execution.setStage(step.agentType().name().toLowerCase());
        execution.setStatus(AgentExecutionStatus.RUNNING);
        execution.setStartedAt(OffsetDateTime.now());
        execution.setRetryCount(retryCount);
        execution.setTimeoutMs(step.timeoutMs());
        execution.setInputPayload(input == null ? objectMapper.nullNode() : input);
        execution.setCreatedBy(actorId);
        execution.setUpdatedBy(actorId);
        return agentExecutionRepository.save(execution);
    }

    private JsonNode buildInitialInput(WorkflowExecutionEntity workflow) {
        var input = workflow.getMetadata() != null && workflow.getMetadata().isObject()
                ? (com.fasterxml.jackson.databind.node.ObjectNode) workflow.getMetadata().deepCopy()
                : objectMapper.createObjectNode();

        notebookRepository.findByIdAndDeletedAtIsNull(workflow.getNotebookId()).ifPresent(notebook -> {
            if (notebook.getTopic() != null) {
                input.put("topic", notebook.getTopic());
            }
            List<Map<String, Object>> sources = new ArrayList<>();
            sourceRepository.findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(notebook.getId())
                    .forEach(source -> {
                        Map<String, Object> value = new HashMap<>();
                        value.put("type", source.getSourceType().name());
                        if (source.getSourceUrl() != null) value.put("url", source.getSourceUrl());
                        if (source.getSourceLabel() != null) value.put("label", source.getSourceLabel());
                        if (source.getSourceContent() != null) value.put("content", source.getSourceContent());
                        sources.add(value);
                    });
            input.set("sources", objectMapper.valueToTree(sources));
        });
        return input;
    }

    private String assistantContent(JsonNode input) {
        for (String field : List.of("answer", "response", "result")) {
            JsonNode value = input.get(field);
            if (value != null && value.isTextual()) {
                return value.asText();
            }
        }
        return input.toString();
    }

    private void publishProgress(WorkflowProgressEvent event) {
        try {
            realtimePublisher.publish(event);
        } catch (RuntimeException ex) {
            // Progress delivery is best effort. A Kafka outage must not leave
            // a successfully processed workflow marked as failed.
            log.warn("Unable to publish workflow progress for {}: {}", event.workflowId(), ex.getMessage());
        }
    }

    private void safeClientStatusSync(UUID notebookId, NotebookStatus status, String message) {
        try {
            clientNotebookStatusSync.sync(notebookId, status, message);
        } catch (RuntimeException ex) {
            log.warn("Unable to mirror notebook status for {}: {}", notebookId, ex.getMessage());
        }
    }

    private void safeClientOutputSync(UUID notebookId, Map<String, JsonNode> memory) {
        try {
            clientNotebookOutputSync.syncFromMemory(notebookId, memory);
        } catch (RuntimeException ex) {
            log.warn("Unable to mirror notebook output for {}: {}", notebookId, ex.getMessage());
        }
    }

    private void safeClientDerivedFailure(UUID notebookId, ClientNotebookOutputSync.Extra extra) {
        try {
            clientNotebookOutputSync.markExtraFailed(notebookId, extra);
        } catch (RuntimeException ex) {
            log.warn("Unable to mirror derived output failure for {}: {}", notebookId, ex.getMessage());
        }
    }

    private boolean isHttpUrl(String value) {
        if (value == null || value.isBlank()) return false;
        try {
            var uri = java.net.URI.create(value.trim());
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private String audioUrl(JsonNode podcast) {
        if (podcast == null || !podcast.isObject()) return null;
        for (String field : List.of("audioOverviewUrl", "audio_url")) {
            String value = podcast.path(field).asText(null);
            if (value != null && !value.isBlank()) return value.trim();
        }
        return null;
    }
}
