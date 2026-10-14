package com.researchlm.integration.client;

import com.researchlm.research.domain.NotebookStatus;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Mirrors Java processing status into the web app database. */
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
        String stage = switch (status) {
            case IN_QUEUE -> "QUEUED";
            case IN_PROGRESS -> "RUNNING";
            case PROCESSED -> "READY";
            case ERROR -> "FAILED";
        };
        jdbcTemplate.update(
                """
                UPDATE notebook
                   SET stage = ?::"Stage", stage_note = ?, updated_at = CURRENT_TIMESTAMP
                 WHERE id = ?
                   AND (stage IS DISTINCT FROM ?::"Stage" OR stage_note IS DISTINCT FROM ?)
                """,
                stage, message, notebookId.toString(), stage, message
        );
    }
}
