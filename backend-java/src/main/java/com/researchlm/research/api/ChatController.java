package com.researchlm.research.api;

import com.researchlm.research.application.dto.ChatDtos;
import com.researchlm.research.application.service.ChatApplicationService;
import com.researchlm.shared.security.support.CurrentUser;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/chats")
@Validated
@PreAuthorize("hasAnyRole('USER','ADMIN')")
public class ChatController {

    private final ChatApplicationService chatService;
    private final CurrentUser currentUser;

    public ChatController(ChatApplicationService chatService, CurrentUser currentUser) {
        this.chatService = chatService;
        this.currentUser = currentUser;
    }

    @GetMapping("/notebook/{notebookId}")
    public ResponseEntity<ChatDtos.ChatView> getByNotebook(@PathVariable UUID notebookId,
                                                           Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        return ResponseEntity.ok(chatService.getChat(userId, notebookId));
    }

    @PostMapping("/messages")
    public ResponseEntity<ChatDtos.MessageView> sendMessage(@Valid @RequestBody SendMessageRequest request,
                                                            Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        ChatDtos.MessageView message = chatService.sendUserMessage(
                userId,
                new ChatDtos.SendMessageCommand(request.notebookId(), request.content(), request.metadata())
        );
        return ResponseEntity.created(URI.create("/api/v1/chats/messages/" + message.id())).body(message);
    }

    public record SendMessageRequest(
            @NotNull UUID notebookId,
            @NotBlank @Size(max = 20000) String content,
            JsonNode metadata
    ) {}
}
