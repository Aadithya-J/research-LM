package com.researchlm.integration.client;

import com.researchlm.research.infrastructure.persistence.repository.ResearchNotebookRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Repairs statuses created before the Java backend was restarted or Kafka was available. */
@Component
@ConditionalOnProperty(name = "app.client-sync.enabled", havingValue = "true")
public class ClientNotebookStatusReconciliationWorker {

    private final ResearchNotebookRepository notebookRepository;
    private final ClientNotebookStatusSync statusSync;

    public ClientNotebookStatusReconciliationWorker(ResearchNotebookRepository notebookRepository,
                                                    ClientNotebookStatusSync statusSync) {
        this.notebookRepository = notebookRepository;
        this.statusSync = statusSync;
    }

    @Scheduled(fixedDelayString = "${app.client-sync.reconcile-delay-ms:10000}")
    @Transactional(readOnly = true)
    public void reconcile() {
        notebookRepository.findTop100ByDeletedAtIsNullOrderByUpdatedAtDesc()
                .forEach(notebook -> statusSync.sync(
                        notebook.getId(), notebook.getStatus(), notebook.getStatusMessage()));
    }
}
