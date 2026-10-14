package com.researchlm.shared.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
public class WorkflowRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String workflowTopic;

    public WorkflowRealtimePublisher(SimpMessagingTemplate messagingTemplate,
                                     KafkaTemplate<String, String> kafkaTemplate,
                                     ObjectMapper objectMapper,
                                     @Value("${app.kafka.topics.workflow-events:workflow.events}") String workflowTopic) {
        this.messagingTemplate = messagingTemplate;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.workflowTopic = workflowTopic;
    }

    public void publish(WorkflowProgressEvent event) {
        publishToKafka(event);
    }

    public void publishToWebSocket(WorkflowProgressEvent event) {
        String notebookDestination = "/topic/notebooks/" + event.notebookId() + "/progress";
        String workflowDestination = "/topic/workflows/" + event.workflowId();

        messagingTemplate.convertAndSend(notebookDestination, event);
        messagingTemplate.convertAndSend(workflowDestination, event);
    }

    public void publishToKafka(WorkflowProgressEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(workflowTopic, event.workflowId().toString(), payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize workflow event", e);
        }
    }
}
