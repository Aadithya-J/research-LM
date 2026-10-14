package com.researchlm.shared.realtime;

import java.time.OffsetDateTime;
import java.util.UUID;

public record WorkflowProgressEvent(
        UUID workflowId,
        UUID notebookId,
        String status,
        String stage,
        String message,
        OffsetDateTime timestamp
) {
}
