package com.researchlm.research.api;

import com.researchlm.research.application.dto.ChatDtos;
import com.researchlm.research.application.service.ChatApplicationService;
import com.researchlm.shared.security.InternalApiKeyGuard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Python-compatible synchronous chat endpoint used by the Next.js BFF. */
@RestController
@RequestMapping("/api/chat")
@Validated
public class ChatInternalController {

    private final ChatApplicationService chatApplicationService;
    private final InternalApiKeyGuard internalApiKeyGuard;

    public ChatInternalController(ChatApplicationService chatApplicationService,
                                  InternalApiKeyGuard internalApiKeyGuard) {
        this.chatApplicationService = chatApplicationService;
        this.internalApiKeyGuard = internalApiKeyGuard;
    }

    @PostMapping("/message")
    public ResponseEntity<Map<String, Object>> sendMessage(
            @Valid @RequestBody ChatMessageRequest request,
            HttpServletRequest httpRequest) {
        internalApiKeyGuard.require(httpRequest);

        ChatMessage lastMessage = request.messages().get(request.messages().size() - 1);
        if (!"user".equalsIgnoreCase(lastMessage.role())) {
            throw new IllegalArgumentException("The last chat message must have role 'user'");
        }

        UUID notebookId = UUID.fromString(request.notebook_id());
        String response = chatApplicationService.answerInternalMessage(
                notebookId,
                lastMessage.content(),
                request.messages().subList(0, request.messages().size() - 1).stream()
                        .map(message -> new ChatDtos.InternalMessageInput(message.role(), message.content()))
                        .toList()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "status", "success",
                "response", response
        ));
    }

    public record ChatMessageRequest(
            @NotBlank @Pattern(regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") String notebook_id,
            @NotEmpty List<@Valid ChatMessage> messages
    ) {}

    public record ChatMessage(
            @NotBlank @Size(max = 30) String role,
            @NotBlank @Size(max = 100_000) String content
    ) {}
}
