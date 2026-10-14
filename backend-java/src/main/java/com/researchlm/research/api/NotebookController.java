package com.researchlm.research.api;

import com.researchlm.research.application.dto.NotebookDtos;
import com.researchlm.research.application.service.NotebookApplicationService;
import com.researchlm.shared.api.CursorCodec;
import com.researchlm.shared.api.CursorPageResponse;
import com.researchlm.shared.security.support.CurrentUser;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notebooks")
@Validated
@PreAuthorize("hasAnyRole('USER','ADMIN')")
public class NotebookController {

    private final NotebookApplicationService notebookService;
    private final CurrentUser currentUser;

    public NotebookController(NotebookApplicationService notebookService, CurrentUser currentUser) {
        this.notebookService = notebookService;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<NotebookDtos.NotebookView> create(@Valid @RequestBody CreateNotebookRequest request,
                                                            Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        NotebookDtos.NotebookView created = notebookService.createNotebook(
                userId,
                new NotebookDtos.CreateNotebookCommand(
                        request.projectId(),
                        request.title(),
                        request.topic(),
                        request.sources() == null ? List.of() : request.sources().stream().map(s ->
                                new NotebookDtos.SourceInput(s.sourceType(), s.sourceUrl(), s.sourceLabel(), s.sourceContent(), s.metadata())
                        ).toList()
                )
        );
        return ResponseEntity.created(URI.create("/api/v1/notebooks/" + created.id())).body(created);
    }

    @GetMapping
    public ResponseEntity<CursorPageResponse<NotebookDtos.NotebookView>> list(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            Authentication authentication
    ) {
        UUID userId = currentUser.id(authentication);
        CursorCodec.Cursor decodedCursor = CursorCodec.decode(cursor);

        List<NotebookDtos.NotebookView> items = notebookService.listNotebooksCursor(userId, projectId, decodedCursor, size + 1);
        boolean hasMore = items.size() > size;
        List<NotebookDtos.NotebookView> result = hasMore ? items.subList(0, size) : items;
        String nextCursor = hasMore
                ? CursorCodec.encode(result.get(result.size() - 1).updatedAt(), result.get(result.size() - 1).id())
                : null;

        return ResponseEntity.ok(new CursorPageResponse<>(result, nextCursor, hasMore));
    }

    @GetMapping("/{notebookId}")
    public ResponseEntity<NotebookDtos.NotebookView> get(@PathVariable UUID notebookId,
                                                         Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        return ResponseEntity.ok(notebookService.getNotebook(userId, notebookId));
    }

    @PatchMapping("/{notebookId}/sources")
    public ResponseEntity<NotebookDtos.NotebookView> updateSources(@PathVariable UUID notebookId,
                                                                   @Valid @RequestBody UpdateSourcesRequest request,
                                                                   Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        var command = new NotebookDtos.UpdateSourcesCommand(
                request.sources().stream().map(s -> new NotebookDtos.SourceInput(
                        s.sourceType(), s.sourceUrl(), s.sourceLabel(), s.sourceContent(), s.metadata()
                )).toList()
        );
        return ResponseEntity.ok(notebookService.updateSources(userId, notebookId, command));
    }

    @PostMapping("/{notebookId}/retry")
    public ResponseEntity<Void> retry(@PathVariable UUID notebookId,
                                      Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        notebookService.retryNotebook(userId, notebookId);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/{notebookId}/mindmap")
    public ResponseEntity<Void> generateMindmap(@PathVariable UUID notebookId,
                                                Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        notebookService.startMindmapGeneration(userId, notebookId);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/{notebookId}/audio-overview")
    public ResponseEntity<Void> generateAudioOverview(@PathVariable UUID notebookId,
                                                      Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        notebookService.startAudioOverviewGeneration(userId, notebookId);
        return ResponseEntity.accepted().build();
    }

    @DeleteMapping("/{notebookId}")
    public ResponseEntity<Void> delete(@PathVariable UUID notebookId,
                                       Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        notebookService.softDeleteNotebook(userId, notebookId);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    public record CreateNotebookRequest(
            @NotNull UUID projectId,
            @Size(max = 300) String title,
            @Size(max = 10000) String topic,
            List<@Valid SourceRequest> sources
    ) {}

    public record UpdateSourcesRequest(
            @NotNull List<@Valid SourceRequest> sources
    ) {}

    public record SourceRequest(
            @NotNull com.researchlm.research.domain.SourceType sourceType,
            @Size(max = 20000) String sourceUrl,
            @Size(max = 300) String sourceLabel,
            @Size(max = 1_000_000) String sourceContent,
            JsonNode metadata
    ) {}
}
