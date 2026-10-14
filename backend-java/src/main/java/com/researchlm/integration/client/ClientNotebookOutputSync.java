package com.researchlm.integration.client;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Mirrors notebook output fields into the Next.js BFF database during migration. */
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

        String outputId = jdbcTemplate.query(
                """
                INSERT INTO notebook_outputs
                    (id, "notebookId", summary, "audioOverviewUrl", mindmap, "createdAt")
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                ON CONFLICT ("notebookId") DO UPDATE SET
                    summary = CASE WHEN EXCLUDED.summary = '' THEN notebook_outputs.summary ELSE EXCLUDED.summary END,
                    "audioOverviewUrl" = COALESCE(EXCLUDED."audioOverviewUrl", notebook_outputs."audioOverviewUrl"),
                    mindmap = COALESCE(EXCLUDED.mindmap, notebook_outputs.mindmap)
                RETURNING id
                """,
                ps -> {
                    ps.setString(1, UUID.randomUUID().toString());
                    ps.setString(2, notebookId.toString());
                    ps.setString(3, summary == null ? "" : summary);
                    ps.setString(4, audioUrl);
                    ps.setString(5, mindmap == null ? null : mindmap.toString());
                },
                rs -> rs.next() ? rs.getString(1) : null
        );

        if (outputId != null && faqNode != null && faqNode.get("faqs") != null && faqNode.get("faqs").isArray()) {
            jdbcTemplate.update("DELETE FROM notebook_faqs WHERE \"notebookOutputId\" = ?", outputId);
            for (JsonNode faq : faqNode.get("faqs")) {
                String question = textField(faq, "question");
                String answer = textField(faq, "answer");
                if (question != null && answer != null) {
                    jdbcTemplate.update(
                            """
                            INSERT INTO notebook_faqs
                                (id, question, answer, "createdAt", "updatedAt", "notebookOutputId")
                            VALUES (?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)
                            """,
                            UUID.randomUUID().toString(), question, answer, outputId
                    );
                }
            }
        }

        jdbcTemplate.update("UPDATE notebooks SET \"updatedAt\" = CURRENT_TIMESTAMP WHERE id = ?", notebookId.toString());
    }

    public void syncDerivedField(UUID notebookId, String field, String value) {
        if (jdbcTemplate == null) return;
        String sql = switch (field) {
            case "audioOverviewUrl" -> "UPDATE notebook_outputs SET \"audioOverviewUrl\" = ? WHERE \"notebookId\" = ?";
            case "mindmap" -> "UPDATE notebook_outputs SET mindmap = ? WHERE \"notebookId\" = ?";
            default -> throw new IllegalArgumentException("Unsupported client output field: " + field);
        };
        jdbcTemplate.update(sql, value, notebookId.toString());
    }

    private String textField(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        JsonNode value = node.get(field);
        return value.isTextual() ? value.asText() : value.toString();
    }
}
