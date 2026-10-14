package com.researchlm.research.application.service;

import com.researchlm.ai.application.AiTextService;
import com.researchlm.research.application.dto.ChatDtos;
import com.researchlm.research.application.dto.WorkflowDtos;
import com.researchlm.research.application.mapper.ResearchMapper;
import com.researchlm.research.domain.MessageRole;
import com.researchlm.research.infrastructure.persistence.entity.ChatEntity;
import com.researchlm.research.infrastructure.persistence.entity.MessageEntity;
import com.researchlm.research.infrastructure.persistence.entity.NotebookOutputEntity;
import com.researchlm.research.infrastructure.persistence.entity.ResearchNotebookEntity;
import com.researchlm.research.infrastructure.persistence.entity.ResearchSourceEntity;
import com.researchlm.research.infrastructure.persistence.repository.ChatRepository;
import com.researchlm.research.infrastructure.persistence.repository.MessageRepository;
import com.researchlm.research.infrastructure.persistence.repository.NotebookOutputRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchNotebookRepository;
import com.researchlm.research.infrastructure.persistence.repository.ResearchSourceRepository;
import com.researchlm.shared.exception.BadRequestException;
import com.researchlm.shared.exception.NotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

@Service
public class ChatApplicationService {

    private final ResearchNotebookRepository notebookRepository;
    private final ResearchSourceRepository sourceRepository;
    private final NotebookOutputRepository notebookOutputRepository;
    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final WorkflowApplicationService workflowApplicationService;
    private final ResearchMapper mapper;
    private final ObjectMapper objectMapper;
    private final AiTextService aiTextService;
    private final ResearchRetrieverService retrieverService;

    public ChatApplicationService(ResearchNotebookRepository notebookRepository,
                                  ResearchSourceRepository sourceRepository,
                                  NotebookOutputRepository notebookOutputRepository,
                                  ChatRepository chatRepository,
                                  MessageRepository messageRepository,
                                  WorkflowApplicationService workflowApplicationService,
                                  ResearchMapper mapper,
                                  ObjectMapper objectMapper,
                                  AiTextService aiTextService,
                                  ResearchRetrieverService retrieverService) {
        this.notebookRepository = notebookRepository;
        this.sourceRepository = sourceRepository;
        this.notebookOutputRepository = notebookOutputRepository;
        this.chatRepository = chatRepository;
        this.messageRepository = messageRepository;
        this.workflowApplicationService = workflowApplicationService;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.aiTextService = aiTextService;
        this.retrieverService = retrieverService;
    }

    @Transactional(readOnly = true)
    public ChatDtos.ChatView getChat(UUID ownerId, UUID notebookId) {
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(notebookId, ownerId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));

        ChatEntity chat = chatRepository.findByNotebookIdAndDeletedAtIsNull(notebook.getId())
                .orElseThrow(() -> new NotFoundException("Chat not found"));

        List<ChatDtos.MessageView> messages = messageRepository.findByChatIdAndDeletedAtIsNullOrderBySequenceNoAsc(chat.getId())
                .stream()
                .map(mapper::toMessageView)
                .toList();

        return new ChatDtos.ChatView(chat.getId(), chat.getNotebookId(), chat.getTitle(), messages);
    }

    @Transactional
    public ChatDtos.MessageView sendUserMessage(UUID ownerId, ChatDtos.SendMessageCommand command) {
        if (command.content() == null || command.content().isBlank()) {
            throw new BadRequestException("Message content is required");
        }

        ResearchNotebookEntity notebook = notebookRepository.findByIdAndOwnerIdAndDeletedAtIsNull(command.notebookId(), ownerId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));

        ChatEntity chat = chatRepository.findByNotebookIdAndDeletedAtIsNullForUpdate(notebook.getId())
                .orElseGet(() -> {
                    ChatEntity created = new ChatEntity();
                    created.setNotebookId(notebook.getId());
                    created.setTitle(notebook.getTitle());
                    created.setCreatedBy(ownerId);
                    created.setUpdatedBy(ownerId);
                    return chatRepository.save(created);
                });

        long sequence = messageRepository.countByChatIdAndDeletedAtIsNull(chat.getId()) + 1;

        MessageEntity message = new MessageEntity();
        message.setChatId(chat.getId());
        message.setRole(MessageRole.USER);
        message.setContent(command.content());
        message.setSequenceNo(sequence);
        message.setMetadata(command.metadata());
        message.setCreatedBy(ownerId);
        message.setUpdatedBy(ownerId);
        message = messageRepository.save(message);

        var metadata = objectMapper.valueToTree(Map.of(
                "chatId", chat.getId(),
                "messageId", message.getId(),
                "sequenceNo", sequence,
                "question", command.content().trim()
        ));

        workflowApplicationService.start(
                new WorkflowDtos.StartWorkflowCommand(
                        notebook.getId(),
                        WorkflowTypes.CHAT_ANSWER,
                        metadata
                ),
                ownerId
        );

        return mapper.toMessageView(message);
    }

    /**
     * Synchronous chat path used by the Python-compatible BFF route. The
     * frontend expects the answer in the same response, so this path does not
     * enqueue the asynchronous CHAT_ANSWER workflow.
     */
    @Transactional
    public String answerInternalMessage(UUID notebookId,
                                        String content,
                                        List<ChatDtos.InternalMessageInput> history) {
        if (content == null || content.isBlank()) {
            throw new BadRequestException("Message content is required");
        }

        ResearchNotebookEntity notebook = notebookRepository.findByIdAndDeletedAtIsNull(notebookId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));
        ChatEntity chat = chatRepository.findByNotebookIdAndDeletedAtIsNullForUpdate(notebookId)
                .orElseGet(() -> {
                    ChatEntity created = new ChatEntity();
                    created.setNotebookId(notebookId);
                    created.setTitle(notebook.getTitle());
                    created.setCreatedBy(ResearchInternalService.SYSTEM_USER_ID);
                    created.setUpdatedBy(ResearchInternalService.SYSTEM_USER_ID);
                    return chatRepository.save(created);
                });

        long nextSequence = messageRepository.countByChatIdAndDeletedAtIsNull(chat.getId()) + 1;
        MessageEntity userMessage = new MessageEntity();
        userMessage.setChatId(chat.getId());
        userMessage.setRole(MessageRole.USER);
        userMessage.setContent(content.trim());
        userMessage.setSequenceNo(nextSequence);
        userMessage.setCreatedBy(ResearchInternalService.SYSTEM_USER_ID);
        userMessage.setUpdatedBy(ResearchInternalService.SYSTEM_USER_ID);
        messageRepository.save(userMessage);

        List<Map<String, String>> sourceContext = new ArrayList<>();
        retrieverService.search(notebookId, content.trim()).forEach(chunk -> {
            Map<String, String> value = new HashMap<>();
            value.put("type", "CHUNK");
            value.put("content", chunk.content());
            if (chunk.url() != null) value.put("url", chunk.url());
            if (chunk.title() != null) value.put("label", chunk.title());
            sourceContext.add(value);
        });
        if (sourceContext.isEmpty()) {
            sourceContext.addAll(sourceRepository
                    .findByNotebookIdAndDeletedAtIsNullOrderByCreatedAtAsc(notebookId)
                    .stream()
                    .map(this::sourceContext)
                    .toList());
        }
        List<Map<String, String>> historyContext = history == null
                ? List.of()
                : history.stream()
                .filter(item -> item != null && item.content() != null && !item.content().isBlank())
                .skip(Math.max(0, history.size() - 10L))
                .map(item -> Map.of(
                        "role", item.role() == null ? "user" : item.role(),
                        "content", item.content()))
                .toList();
        String summary = notebookOutputRepository.findByNotebookIdAndDeletedAtIsNull(notebookId)
                .map(NotebookOutputEntity::getSummary)
                .orElse(null);

        String answer = aiTextService.generateChatResponse(content.trim(), historyContext, sourceContext, summary);

        MessageEntity assistantMessage = new MessageEntity();
        assistantMessage.setChatId(chat.getId());
        assistantMessage.setRole(MessageRole.ASSISTANT);
        assistantMessage.setContent(answer);
        assistantMessage.setSequenceNo(nextSequence + 1);
        assistantMessage.setCreatedBy(ResearchInternalService.SYSTEM_USER_ID);
        assistantMessage.setUpdatedBy(ResearchInternalService.SYSTEM_USER_ID);
        messageRepository.save(assistantMessage);
        return answer;
    }

    private Map<String, String> sourceContext(ResearchSourceEntity source) {
        Map<String, String> context = new HashMap<>();
        context.put("type", source.getSourceType().name());
        if (source.getSourceUrl() != null) context.put("url", source.getSourceUrl());
        if (source.getSourceLabel() != null) context.put("label", source.getSourceLabel());
        if (source.getSourceContent() != null) {
            String content = source.getSourceContent().trim();
            context.put("content", content.length() > 20_000 ? content.substring(0, 20_000) + "\n[truncated]" : content);
        }
        return context;
    }

    @Transactional
    public ChatDtos.MessageView appendAssistantMessage(UUID notebookId, UUID workflowActorId, String content) {
        ResearchNotebookEntity notebook = notebookRepository.findByIdAndDeletedAtIsNull(notebookId)
                .orElseThrow(() -> new NotFoundException("Notebook not found"));

        ChatEntity chat = chatRepository.findByNotebookIdAndDeletedAtIsNullForUpdate(notebook.getId())
                .orElseThrow(() -> new NotFoundException("Chat not found"));

        long sequence = messageRepository.countByChatIdAndDeletedAtIsNull(chat.getId()) + 1;

        MessageEntity message = new MessageEntity();
        message.setChatId(chat.getId());
        message.setRole(MessageRole.ASSISTANT);
        message.setContent(content);
        message.setSequenceNo(sequence);
        message.setCreatedBy(workflowActorId);
        message.setUpdatedBy(workflowActorId);
        message = messageRepository.save(message);

        return mapper.toMessageView(message);
    }
}
