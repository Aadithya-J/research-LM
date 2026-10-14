package com.researchlm.integration.client;

import com.researchlm.research.domain.NotebookStatus;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Mirrors Java processing status into the Next.js polling table during migration. */
@Service
public class ClientNotebookStatusSync {

    private final JdbcTemplate jdbcTemplate;

    public ClientNotebookStatusSync(@Qualifier("clientJdbcTemplate") ObjectProvider<JdbcTemplate> jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate.getIfAvailable();
    }

    public void sync(UUID notebookId, NotebookStatus status, String message) {
        if (jdbcTemplate == null) {
            return;
        }
        int updated = jdbcTemplate.update(
                """
                UPDATE notebook_processing_status
                   SET status = ?::"NotebookProcessingStatusValue", message = ?, "updatedAt" = CURRENT_TIMESTAMP
                 WHERE "notebookId" = ?
                   AND (status IS DISTINCT FROM ?::"NotebookProcessingStatusValue" OR message IS DISTINCT FROM ?)
                """,
                status.name(), message, notebookId.toString(), status.name(), message
        );

        if (updated > 0) {
            jdbcTemplate.update(
                    "UPDATE notebooks SET \"updatedAt\" = CURRENT_TIMESTAMP WHERE id = ?",
                    notebookId.toString()
            );
        }
    }
}
