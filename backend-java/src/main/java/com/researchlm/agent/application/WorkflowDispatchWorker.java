package com.researchlm.agent.application;

import com.researchlm.research.domain.WorkflowStatus;
import com.researchlm.research.application.service.WorkflowApplicationService;
import com.researchlm.research.infrastructure.persistence.repository.WorkflowExecutionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.RejectedExecutionException;

@Component
public class WorkflowDispatchWorker {

    private final WorkflowExecutionRepository workflowExecutionRepository;
    private final AgentWorkflowEngine workflowEngine;
    private final WorkflowApplicationService workflowApplicationService;
    private final ExecutorService workflowExecutor;
    private final Set<UUID> inFlight = ConcurrentHashMap.newKeySet();
    private final Semaphore concurrency;

    public WorkflowDispatchWorker(WorkflowExecutionRepository workflowExecutionRepository,
                                  AgentWorkflowEngine workflowEngine,
                                  WorkflowApplicationService workflowApplicationService,
                                  ExecutorService workflowExecutor,
                                  @Value("${workflow.max-concurrency:4}") int maxConcurrency) {
        this.workflowExecutionRepository = workflowExecutionRepository;
        this.workflowEngine = workflowEngine;
        this.workflowApplicationService = workflowApplicationService;
        this.workflowExecutor = workflowExecutor;
        this.concurrency = new Semaphore(Math.max(1, maxConcurrency));
    }

    @Scheduled(fixedDelayString = "${workflow.dispatch.fixed-delay-ms:3000}")
    public void dispatchPendingWorkflows() {
        var pending = workflowExecutionRepository.findByStatusAndDeletedAtIsNull(WorkflowStatus.PENDING);
        for (var workflow : pending) {
            if (!inFlight.add(workflow.getId())) {
                continue;
            }
            if (!concurrency.tryAcquire()) {
                inFlight.remove(workflow.getId());
                break;
            }
            if (!workflowApplicationService.claimPending(workflow.getId())) {
                concurrency.release();
                inFlight.remove(workflow.getId());
                continue;
            }
            UUID actorId = workflow.getCreatedBy() == null ? UUID.randomUUID() : workflow.getCreatedBy();
            try {
                workflowExecutor.submit(() -> {
                    try {
                        workflowEngine.execute(workflow.getId(), actorId);
                    } finally {
                        concurrency.release();
                        inFlight.remove(workflow.getId());
                    }
                });
            } catch (RejectedExecutionException rejected) {
                // The row was claimed before submission. Mark it failed so a
                // shutting-down executor cannot strand it in RUNNING forever.
                concurrency.release();
                inFlight.remove(workflow.getId());
                workflowApplicationService.markFailed(
                        workflow.getId(), "Workflow executor rejected the task");
            }
        }
    }
}
