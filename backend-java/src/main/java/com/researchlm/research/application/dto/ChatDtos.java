package com.researchlm.research.application.dto;

import com.researchlm.research.domain.MessageRole;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class ChatDtos {

    private ChatDtos() {}

    public record SendMessageCommand(
            UUID notebookId,
            String content,
            JsonNode metadata
    ) {}

    public record InternalMessageInput(
            String role,
            String content
    ) {}

    public record MessageView(
            UUID id,
            UUID chatId,
            MessageRole role,
            String content,
            long sequenceNo,
            JsonNode metadata,
            OffsetDateTime createdAt
    ) {}

    public record ChatView(
            UUID id,
            UUID notebookId,
            String title,
            List<MessageView> messages
    ) {}
}
