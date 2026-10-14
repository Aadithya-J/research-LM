package com.researchlm.shared.config.websocket;

import com.researchlm.auth.domain.Role;
import com.researchlm.research.infrastructure.persistence.entity.ResearchNotebookEntity;
import com.researchlm.research.infrastructure.persistence.repository.ResearchNotebookRepository;
import com.researchlm.research.infrastructure.persistence.repository.WorkflowExecutionRepository;
import com.researchlm.shared.config.SecurityProperties;
import com.researchlm.shared.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import java.security.Principal;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WebSocketAuthInterceptorTest {

    private final JwtService jwtService = new JwtService(new SecurityProperties(
            new SecurityProperties.Jwt(Base64.getEncoder().encodeToString(new byte[48]), 30), null, null));
    private final ResearchNotebookRepository notebooks = mock(ResearchNotebookRepository.class);
    private final WebSocketAuthInterceptor interceptor = new WebSocketAuthInterceptor(
            jwtService, notebooks, mock(WorkflowExecutionRepository.class));
    private final UUID userId = UUID.randomUUID();

    @Test
    void connectUserIsVisibleToTheSession() {
        assertNotNull(connect());
    }

    @Test
    void ownerCanSubscribeButOthersCannot() {
        UUID owned = UUID.randomUUID();
        when(notebooks.findByIdAndOwnerIdAndDeletedAtIsNull(owned, userId))
                .thenReturn(Optional.of(new ResearchNotebookEntity()));
        Principal user = connect();

        assertDoesNotThrow(() -> send(StompCommand.SUBSCRIBE, "/topic/notebooks/" + owned + "/progress", user));
        assertThrows(MessagingException.class, () -> send(
                StompCommand.SUBSCRIBE, "/topic/notebooks/" + UUID.randomUUID() + "/progress", user));
    }

    @Test
    void wildcardSubscriptionsAndClientMessagesAreRejected() {
        Principal user = connect();
        assertThrows(MessagingException.class, () -> send(StompCommand.SUBSCRIBE, "/topic/**", user));
        assertThrows(MessagingException.class, () -> send(StompCommand.SUBSCRIBE, "/topic/notebooks/*/progress", user));
        assertThrows(MessagingException.class, () -> send(StompCommand.SEND, "/topic/notebooks/x", user));
    }

    /** Mirrors Spring's STOMP handler, which reads the user back from the original accessor. */
    private Principal connect() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization",
                "Bearer " + jwtService.generateAccessToken(userId, "a@example.com", Role.USER));
        accessor.setLeaveMutable(true);
        interceptor.preSend(MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders()), null);
        return accessor.getUser();
    }

    private Message<?> send(StompCommand command, String destination, Principal user) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setDestination(destination);
        accessor.setUser(user);
        accessor.setLeaveMutable(true);
        return interceptor.preSend(MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders()), null);
    }
}
