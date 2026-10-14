package com.researchlm.research.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** DTOs for the Python-compatible BFF research task contract. */
public final class ResearchTaskDtos {

    private ResearchTaskDtos() {}

    public record TaskResponse(
            @JsonProperty("task_id") UUID taskId,
            @JsonProperty("notebook_id") UUID notebookId,
            String status,
            String message
    ) {}

    public record SourceView(
            @JsonProperty("source_type") String sourceType,
            @JsonProperty("source_url") String sourceUrl,
            @JsonProperty("source_content") String sourceContent
    ) {}

    public record TaskStatusResponse(
            @JsonProperty("task_id") UUID taskId,
            @JsonProperty("notebook_id") UUID notebookId,
            String topic,
            List<SourceView> sources,
            String status,
            @JsonProperty("created_at") OffsetDateTime createdAt,
            JsonNode result,
            String error,
            @JsonProperty("completed_at") OffsetDateTime completedAt,
            @JsonProperty("failed_at") OffsetDateTime failedAt
    ) {}
}
