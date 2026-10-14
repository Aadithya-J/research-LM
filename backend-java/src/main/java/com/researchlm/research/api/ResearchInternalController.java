package com.researchlm.research.api;

import com.researchlm.research.application.dto.ResearchTaskDtos;
import com.researchlm.research.application.service.ResearchInternalService;
import com.researchlm.shared.security.InternalApiKeyGuard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Python-compatible research task API used by the Next.js BFF. */
@RestController
@RequestMapping("/api/research")
@Validated
public class ResearchInternalController {

    private final ResearchInternalService researchInternalService;
    private final InternalApiKeyGuard internalApiKeyGuard;

    public ResearchInternalController(ResearchInternalService researchInternalService,
                                      InternalApiKeyGuard internalApiKeyGuard) {
        this.researchInternalService = researchInternalService;
        this.internalApiKeyGuard = internalApiKeyGuard;
    }

    @PostMapping
    public ResponseEntity<ResearchTaskDtos.TaskResponse> startResearch(
            @Valid @RequestBody ResearchRequest request,
            HttpServletRequest httpRequest) {
        internalApiKeyGuard.require(httpRequest);
        UUID notebookId = UUID.fromString(request.notebook_id());
        UUID taskId = researchInternalService.startResearch(
                request.notebook_id(), request.topic(), request.sources());
        return taskResponse(taskId, notebookId, "Research task submitted and will be processed.");
    }

    @GetMapping("/{taskId}")
    public ResponseEntity<ResearchTaskDtos.TaskStatusResponse> getTaskStatus(
            @PathVariable UUID taskId,
            HttpServletRequest httpRequest) {
        internalApiKeyGuard.require(httpRequest);
        return ResponseEntity.ok(researchInternalService.getTaskStatus(taskId));
    }

    @PostMapping("/audio-overview/{notebookId}")
    public ResponseEntity<ResearchTaskDtos.TaskResponse> startAudioOverview(
            @PathVariable UUID notebookId,
            HttpServletRequest httpRequest) {
        internalApiKeyGuard.require(httpRequest);
        UUID taskId = researchInternalService.startAudioOverview(notebookId.toString());
        return taskResponse(taskId, notebookId, "Audio overview task submitted and will be processed.");
    }

    @PostMapping("/mindmap/{notebookId}")
    public ResponseEntity<ResearchTaskDtos.TaskResponse> startMindmap(
            @PathVariable UUID notebookId,
            HttpServletRequest httpRequest) {
        internalApiKeyGuard.require(httpRequest);
        UUID taskId = researchInternalService.startMindmap(notebookId.toString());
        return taskResponse(taskId, notebookId, "Mindmap task submitted and will be processed.");
    }

    private ResponseEntity<ResearchTaskDtos.TaskResponse> taskResponse(
            UUID taskId, UUID notebookId, String message) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(
                new ResearchTaskDtos.TaskResponse(taskId, notebookId, "IN_QUEUE", message));
    }

    public record ResearchRequest(
            @NotBlank @Pattern(regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") String notebook_id,
            @Size(min = 3, max = 10000) String topic,
            List<@Valid SourceRequest> sources
    ) {}

    public record SourceRequest(
            @NotBlank @Size(max = 20) String source_type,
            @Size(max = 20000) String source_url,
            @Size(max = 1_000_000) String source_content
    ) {}
}
