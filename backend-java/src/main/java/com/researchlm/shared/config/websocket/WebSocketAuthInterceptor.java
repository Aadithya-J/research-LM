package com.researchlm.shared.config.websocket;

import com.researchlm.research.infrastructure.persistence.entity.WorkflowExecutionEntity;
import com.researchlm.research.infrastructure.persistence.repository.ResearchNotebookRepository;
import com.researchlm.research.infrastructure.persistence.repository.WorkflowExecutionRepository;
import com.researchlm.shared.security.JwtService;
import io.jsonwebtoken.Claims;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;
    private final ResearchNotebookRepository notebookRepository;
    private final WorkflowExecutionRepository workflowRepository;

    public WebSocketAuthInterceptor(JwtService jwtService,
                                    ResearchNotebookRepository notebookRepository,
                                    WorkflowExecutionRepository workflowRepository) {
        this.jwtService = jwtService;
        this.notebookRepository = notebookRepository;
        this.workflowRepository = workflowRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        // The mutable accessor must be used here: a user set on a wrapped copy
        // is lost, which leaves every later SUBSCRIBE unauthenticated.
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String authorization = accessor.getFirstNativeHeader("Authorization");
            if (authorization == null || !authorization.startsWith("Bearer ")) {
                throw new MessagingException("WebSocket authentication is required");
            }
            try {
                Claims claims = jwtService.parseClaims(authorization.substring(7));
                UUID userId = UUID.fromString(claims.getSubject());
                String role = claims.get("role", String.class);
                accessor.setUser(new UsernamePasswordAuthenticationToken(
                        userId,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))
                ));
            } catch (RuntimeException ex) {
                throw new MessagingException("Invalid WebSocket credentials", ex);
            }
        }

        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            if (!(accessor.getUser() instanceof UsernamePasswordAuthenticationToken authentication)
                    || !(authentication.getPrincipal() instanceof UUID userId)) {
                throw new MessagingException("WebSocket authentication is required");
            }
            assertDestinationOwner(accessor.getDestination(), userId);
        }

        // Only the server publishes progress. Without this check a client could
        // broadcast forged events straight to other users' topics.
        if (StompCommand.SEND.equals(accessor.getCommand())) {
            throw new MessagingException("Sending messages is not supported");
        }
        return message;
    }

    private void assertDestinationOwner(String destination, UUID userId) {
        if (destination == null) {
            throw new MessagingException("Subscription destination is required");
        }
        String prefix = "/topic/notebooks/";
        if (destination.startsWith(prefix)) {
            UUID notebookId = parseId(destination.substring(prefix.length()).split("/", 2)[0]);
            if (notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(notebookId, userId).isEmpty()) {
                throw new MessagingException("Notebook subscription is not authorized");
            }
            return;
        }

        String workflowPrefix = "/topic/workflows/";
        if (destination.startsWith(workflowPrefix)) {
            UUID workflowId = parseId(destination.substring(workflowPrefix.length()).split("/", 2)[0]);
            WorkflowExecutionEntity workflow = workflowRepository.findById(workflowId)
                    .filter(entity -> entity.getDeletedAt() == null)
                    .orElseThrow(() -> new MessagingException("Workflow subscription is not authorized"));
            if (notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(workflow.getNotebookId(), userId).isEmpty()) {
                throw new MessagingException("Workflow subscription is not authorized");
            }
            return;
        }

        // Deny by default: the simple broker supports patterns, so "/topic/**"
        // would otherwise receive every user's events.
        throw new MessagingException("Subscription destination is not allowed");
    }

    private UUID parseId(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new MessagingException("Invalid subscription destination", ex);
        }
    }
}
