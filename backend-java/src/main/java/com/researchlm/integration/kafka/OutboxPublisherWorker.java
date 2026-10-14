package com.researchlm.integration.kafka;

import com.researchlm.research.infrastructure.persistence.repository.OutboxEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxPublisherWorker {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String workflowTopic;

    public OutboxPublisherWorker(OutboxEventRepository outboxEventRepository,
                                 KafkaTemplate<String, String> kafkaTemplate,
                                 ObjectMapper objectMapper,
                                 @Value("${app.kafka.topics.workflow-events:workflow.events}") String workflowTopic) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.workflowTopic = workflowTopic;
    }

    @Scheduled(fixedDelayString = "${outbox.publisher.fixed-delay-ms:2000}")
    @Transactional
    public void publishNewEvents() {
        var events = outboxEventRepository.findTop100ReadyToPublish();
        for (var event : events) {
            OffsetDateTime now = OffsetDateTime.now();
            if (outboxEventRepository.claimForPublish(event.getId(), now, now.plusMinutes(2)) != 1) {
                continue;
            }
            try {
                String payload = objectMapper.writeValueAsString(event.getPayload());
                kafkaTemplate.send(workflowTopic, event.getAggregateId().toString(), payload)
                        .get(10, TimeUnit.SECONDS);
                event.setStatus("PUBLISHED");
                event.setPublishedAt(OffsetDateTime.now());
            } catch (Exception ex) {
                event.setStatus("NEW");
                event.setRetryCount(event.getRetryCount() + 1);
                event.setNextRetryAt(OffsetDateTime.now().plusMinutes(1));
            }
            outboxEventRepository.save(event);
        }
    }
}
