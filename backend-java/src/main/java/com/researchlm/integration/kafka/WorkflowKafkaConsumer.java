package com.researchlm.integration.kafka;

import com.researchlm.shared.realtime.WorkflowProgressEvent;
import com.researchlm.shared.realtime.WorkflowRealtimePublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.annotation.KafkaListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class WorkflowKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(WorkflowKafkaConsumer.class);

    private final ObjectMapper objectMapper;
    private final WorkflowRealtimePublisher realtimePublisher;

    public WorkflowKafkaConsumer(ObjectMapper objectMapper, WorkflowRealtimePublisher realtimePublisher) {
        this.objectMapper = objectMapper;
        this.realtimePublisher = realtimePublisher;
    }

    // Every application instance must receive events so it can forward them
    // to the WebSocket clients connected to that instance.
    @KafkaListener(topics = "${app.kafka.topics.workflow-events:workflow.events}",
            groupId = "${app.kafka.realtime-group:researchlm-workflow-realtime-local}")
    public void onWorkflowEvent(String payload) {
        try {
            WorkflowProgressEvent event = objectMapper.readValue(payload, WorkflowProgressEvent.class);
            realtimePublisher.publishToWebSocket(event);
        } catch (Exception ex) {
            log.warn("Ignoring malformed workflow event: {}", ex.getMessage());
        }
    }
}
