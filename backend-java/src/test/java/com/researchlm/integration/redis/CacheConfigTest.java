package com.researchlm.integration.redis;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.researchlm.research.application.dto.NotebookDtos;
import com.researchlm.research.domain.NotebookStatus;
import com.researchlm.research.domain.SourceType;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CacheConfigTest {

    @Test
    void notebookViewSurvivesCacheRoundTrip() {
        var now = OffsetDateTime.parse("2026-01-02T03:04:05.123456+05:30");
        var view = new NotebookDtos.NotebookView(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "Title", "Topic",
                NotebookStatus.PROCESSED, "done", now, now,
                List.of(new NotebookDtos.SourceView(UUID.randomUUID(), SourceType.URL,
                        "https://example.com", null, null, null, now)),
                new NotebookDtos.OutputView("Summary", JsonNodeFactory.instance.objectNode().put("title", "Map"),
                        null, List.of(new NotebookDtos.FaqView("Q", "A"))));

        var serializer = CacheConfig.notebookSerializer();
        var restored = serializer.deserialize(serializer.serialize(view));

        assertEquals(view.id(), restored.id());
        assertEquals(view.createdAt(), restored.createdAt());
        assertEquals(view.output(), restored.output());
        assertEquals(view.sources().get(0).sourceUrl(), restored.sources().get(0).sourceUrl());
    }
}
