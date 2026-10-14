package com.researchlm.research.application.dto;

import com.researchlm.research.domain.NotebookStatus;
import com.researchlm.research.domain.SourceType;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class NotebookDtos {

    private NotebookDtos() {}

    public record SourceInput(
            SourceType sourceType,
            String sourceUrl,
            String sourceLabel,
            String sourceContent,
            JsonNode metadata
    ) {}

    public record CreateNotebookCommand(
            UUID projectId,
            String title,
            String topic,
            List<SourceInput> sources
    ) {}

    public record UpdateSourcesCommand(
            List<SourceInput> sources
    ) {}

    public record SourceView(
            UUID id,
            SourceType sourceType,
            String sourceUrl,
            String sourceLabel,
            String sourceContent,
            JsonNode metadata,
            OffsetDateTime createdAt
    ) {}

    public record FaqView(
            String question,
            String answer
    ) {}

    public record OutputView(
            String summary,
            JsonNode mindmap,
            String audioOverviewUrl,
            List<FaqView> faqs
    ) {}

    public record NotebookView(
            UUID id,
            UUID projectId,
            UUID ownerId,
            String title,
            String topic,
            NotebookStatus status,
            String statusMessage,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            List<SourceView> sources,
            OutputView output
    ) {}
}
