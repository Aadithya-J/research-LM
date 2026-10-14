package com.researchlm.integration.client;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Mirrors notebook output fields into the web app database. */
@Service
public class ClientNotebookOutputSync {

    private final JdbcTemplate jdbcTemplate;

    public ClientNotebookOutputSync(@Qualifier("clientJdbcTemplate") ObjectProvider<JdbcTemplate> jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate.getIfAvailable();
    }

    public void syncFromMemory(UUID notebookId, Map<String, JsonNode> memory) {
        if (jdbcTemplate == null) {
            return;
        }

        JsonNode summaryNode = memory.get("SUMMARY");
        String summaryValue = textField(summaryNode, "summary");
        if (summaryValue == null) {
            summaryValue = textField(summaryNode, "result");
        }
        final String summary = summaryValue;

        JsonNode mindmapNode = memory.get("MINDMAP");
        // The client visualizer expects the wrapper ({ title, description,
        // mindmap }), not only the nested tree.
        JsonNode mindmap = mindmapNode;

        JsonNode podcastNode = memory.get("PODCAST");
        String audioUrlValue = textField(podcastNode, "audioOverviewUrl");
        if (audioUrlValue == null) {
            audioUrlValue = textField(podcastNode, "audio_url");
        }
        final String audioUrl = audioUrlValue;

        JsonNode faqNode = memory.get("FAQ");

        if (summary == null && mindmap == null && audioUrl == null && (faqNode == null || !faqNode.has("faqs"))) {
            return;
        }

        jdbcTemplate.update(
                """
                UPDATE notebook SET
                    brief = COALESCE(?, brief),
                    map = COALESCE(?, map),
                    map_state = CASE WHEN ?::boolean THEN 'READY'::"ExtraState" ELSE map_state END,
                    audio_url = COALESCE(?, audio_url),
                    audio_state = CASE WHEN ?::boolean THEN 'READY'::"ExtraState" ELSE audio_state END,
                    updated_at = CURRENT_TIMESTAMP
                 WHERE id = ?
                """,
                summary,
                mindmap == null ? null : mindmap.toString(), mindmap != null,
                audioUrl, audioUrl != null,
                notebookId.toString()
        );

        if (faqNode != null && faqNode.path("faqs").isArray()) {
            jdbcTemplate.update("DELETE FROM notebook_answer WHERE notebook_id = ?", notebookId.toString());
            int position = 0;
            for (JsonNode faq : faqNode.get("faqs")) {
                String question = textField(faq, "question");
                String answer = textField(faq, "answer");
                if (question != null && answer != null) {
                    // Selecting from notebook skips the insert if it was deleted meanwhile.
                    jdbcTemplate.update(
                            """
                            INSERT INTO notebook_answer (id, notebook_id, position, question, answer)
                            SELECT ?, id, ?, ?, ? FROM notebook WHERE id = ?
                            """,
                            UUID.randomUUID().toString(), position++, question, answer, notebookId.toString()
                    );
                }
            }
        }
    }

    /** Reports a failed map or audio run without touching the rest of the notebook. */
    public void markExtraFailed(UUID notebookId, Extra extra) {
        if (jdbcTemplate == null) return;
        String column = extra == Extra.MAP ? "map_state" : "audio_state";
        jdbcTemplate.update("UPDATE notebook SET " + column + " = 'FAILED'::\"ExtraState\" WHERE id = ?",
                notebookId.toString());
    }

    public enum Extra { MAP, AUDIO }

    private String textField(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        JsonNode value = node.get(field);
        return value.isTextual() ? value.asText() : value.toString();
    }
}
