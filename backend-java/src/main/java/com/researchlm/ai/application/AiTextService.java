package com.researchlm.ai.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

@Service
public class AiTextService {

    private static final Logger log = LoggerFactory.getLogger(AiTextService.class);
    private static final int MAX_PROMPT_CHARS = 120_000;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String openRouterApiKey;
    private final String openRouterModel;
    private final String openRouterBaseUrl;
    private final String openRouterReferer;
    private final String openRouterAppName;
    private final String geminiApiKey;
    private final String geminiModel;
    private final String geminiBaseUrl;

    public AiTextService(
            ObjectMapper objectMapper,
            @Value("${OPENROUTER_API_KEY:}") String openRouterApiKey,
            @Value("${OPENROUTER_MODEL:openrouter/free}") String openRouterModel,
            @Value("${OPENROUTER_BASE_URL:https://openrouter.ai/api/v1}") String openRouterBaseUrl,
            @Value("${OPENROUTER_SITE_URL:}") String openRouterReferer,
            @Value("${OPENROUTER_APP_NAME:ResearchLM}") String openRouterAppName,
            @Value("${GEMINI_API_KEY:}") String geminiApiKey,
            @Value("${GEMINI_MODEL:gemini-3.5-flash}") String geminiModel,
            @Value("${GEMINI_BASE_URL:https://generativelanguage.googleapis.com/v1beta}") String geminiBaseUrl) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
        this.openRouterApiKey = openRouterApiKey == null ? "" : openRouterApiKey.trim();
        this.openRouterModel = openRouterModel;
        this.openRouterBaseUrl = trimTrailingSlash(openRouterBaseUrl);
        this.openRouterReferer = openRouterReferer;
        this.openRouterAppName = openRouterAppName;
        this.geminiApiKey = geminiApiKey == null ? "" : geminiApiKey.trim();
        this.geminiModel = geminiModel;
        this.geminiBaseUrl = trimTrailingSlash(geminiBaseUrl);
    }

    public String generateChatResponse(String question,
                                       List<Map<String, String>> history,
                                       List<Map<String, String>> sources,
                                       String summary) {
        Map<String, Object> input = new HashMap<>();
        input.put("question", question);
        input.put("history", history == null ? List.of() : history);
        input.put("sources", sources == null ? List.of() : sources);
        if (summary != null && !summary.isBlank()) {
            input.put("summary", summary);
        }

        Map<String, Object> context = new HashMap<>();
        context.put("agentType", "CHAT_ANSWER");
        context.put("input", objectMapper.valueToTree(input));
        JsonNode response = generateStructuredResponse(
                "Answer the user's question using only the supplied notebook context. "
                        + "Be concise, explain uncertainty, and do not invent citations.",
                context);

        for (String field : List.of("answer", "response", "result")) {
            JsonNode value = response.get(field);
            if (value != null && value.isTextual() && !value.asText().isBlank()) {
                return value.asText().trim();
            }
        }
        return response.isTextual() ? response.asText().trim() : response.toString();
    }

    public JsonNode generateStructuredResponse(String prompt, Map<String, Object> context) {
        if (!openRouterApiKey.isBlank()) {
            try {
                return requestOpenRouter(prompt, context);
            } catch (RuntimeException openRouterFailure) {
                if (geminiApiKey.isBlank()) {
                    log.warn("OpenRouter request failed; using local fallback: {}", openRouterFailure.getMessage());
                    return fallbackResponse(prompt, context);
                }
                log.warn("OpenRouter request failed; using Gemini fallback: {}", openRouterFailure.getMessage());
            }
        }

        if (!geminiApiKey.isBlank()) {
            return requestGemini(prompt, context);
        }

        return fallbackResponse(prompt, context);
    }

    public boolean hasConfiguredProvider() {
        return !openRouterApiKey.isBlank() || !geminiApiKey.isBlank();
    }

    private JsonNode requestOpenRouter(String prompt, Map<String, Object> context) {
        String systemPrompt = buildSystemPrompt(context);
        String userPrompt = buildUserPrompt(prompt, context);
        Map<String, Object> requestBody = Map.of(
                "model", openRouterModel,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                ),
                "temperature", 0.2,
                "max_tokens", 4096
        );

        try {
            String requestJson = objectMapper.writeValueAsString(requestBody);
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(openRouterBaseUrl + "/chat/completions"))
                    .timeout(Duration.ofSeconds(90))
                    .header("Authorization", "Bearer " + openRouterApiKey)
                    .header("Content-Type", "application/json");
            if (!openRouterReferer.isBlank()) {
                requestBuilder.header("HTTP-Referer", openRouterReferer);
            }
            if (!openRouterAppName.isBlank()) {
                requestBuilder.header("X-Title", openRouterAppName);
            }

            HttpResponse<String> response = httpClient.send(
                    requestBuilder.POST(HttpRequest.BodyPublishers.ofString(requestJson)).build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("OpenRouter request failed with HTTP " + response.statusCode());
            }

            JsonNode content = objectMapper.readTree(response.body()).at("/choices/0/message/content");
            if (content.isMissingNode() || content.isNull()) {
                throw new IllegalStateException("OpenRouter returned no message content");
            }
            return normalizeContent(content, context);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("OpenRouter request interrupted", ex);
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException stateException) {
                throw stateException;
            }
            throw new IllegalStateException("OpenRouter request failed", ex);
        }
    }

    private JsonNode requestGemini(String prompt, Map<String, Object> context) {
        String systemPrompt = buildSystemPrompt(context);
        String userPrompt = buildUserPrompt(prompt, context);
        Map<String, Object> requestBody = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", userPrompt))
                )),
                "generationConfig", Map.of(
                        "temperature", 0.2,
                        "maxOutputTokens", 4096,
                        "responseMimeType", "application/json"
                )
        );

        try {
            String requestJson = objectMapper.writeValueAsString(requestBody);
            URI endpoint = URI.create(geminiBaseUrl + "/models/" + geminiModel + ":generateContent");
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(endpoint)
                    .timeout(Duration.ofSeconds(90))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", geminiApiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Gemini request failed with HTTP " + response.statusCode());
            }

            JsonNode content = objectMapper.readTree(response.body()).at("/candidates/0/content/parts/0/text");
            if (content.isMissingNode() || content.isNull()) {
                throw new IllegalStateException("Gemini returned no message content");
            }
            return normalizeContent(content, context);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Gemini request interrupted", ex);
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException stateException) {
                throw stateException;
            }
            throw new IllegalStateException("Gemini request failed", ex);
        }
    }

    private JsonNode normalizeContent(JsonNode content, Map<String, Object> context) {
        if (!content.isTextual()) {
            return content;
        }

        String text = content.asText().trim()
                .replaceFirst("^```(?:json)?\\s*", "")
                .replaceFirst("\\s*```$", "")
                .trim();
        try {
            return objectMapper.readTree(text);
        } catch (Exception ignored) {
            String agentType = String.valueOf(context.getOrDefault("agentType", "GENERIC"));
            if ("SUMMARY".equals(agentType)) {
                return objectMapper.valueToTree(Map.of("summary", text));
            }
            if ("FAQ".equals(agentType)) {
                return objectMapper.valueToTree(Map.of("faqs", List.of(
                        Map.of("question", "What are the key findings?", "answer", text)
                )));
            }
            if ("CHAT_ANSWER".equals(agentType)) {
                return objectMapper.valueToTree(Map.of("answer", text));
            }
            return objectMapper.valueToTree(Map.of("result", text));
        }
    }

    private JsonNode fallbackResponse(String prompt, Map<String, Object> context) {
        String agentType = String.valueOf(context.getOrDefault("agentType", "GENERIC"));
        return switch (agentType) {
            case "RESEARCH_PLANNER" -> objectMapper.valueToTree(Map.of(
                    "search_queries", List.of(prompt),
                    "result", "No search provider is configured; use the supplied URLs and topic context."
            ));
            case "WEB_SEARCH" -> objectMapper.valueToTree(Map.of(
                    "links", List.of(),
                    "result", "No external search provider is configured."
            ));
            case "RESEARCH_ANALYST" -> objectMapper.valueToTree(Map.of(
                    "result", localResearchText(context),
                    "note", "No OpenRouter or Gemini API key is configured; returned an extractive local analysis"
            ));
            case "SUMMARY" -> objectMapper.valueToTree(Map.of(
                    "summary", "## Research summary\n\n" + localResearchText(context),
                    "note", "No OpenRouter or Gemini API key is configured; generated an extractive local summary"
            ));
            case "FAQ" -> objectMapper.valueToTree(Map.of(
                    "faqs", List.of(Map.of(
                            "question", "What are the main findings in this notebook?",
                            "answer", localResearchText(context)
                    )),
                    "note", "No OpenRouter or Gemini API key is configured; generated a local source-based FAQ"
            ));
            case "MINDMAP" -> objectMapper.valueToTree(Map.of(
                    "mindmap", localMindmap(context),
                    "title", "Research mindmap",
                    "description", "Generated from the notebook research context",
                    "note", "No OpenRouter or Gemini API key is configured; generated a local source-based mindmap"
            ));
            case "PODCAST" -> objectMapper.valueToTree(Map.of(
                    "transcript", "No TTS or audio storage provider is configured.",
                    "note", "Audio generation is unavailable until TTS and storage are configured"
            ));
            case "CHAT_ANSWER" -> objectMapper.valueToTree(Map.of(
                    "answer", localChatFallback(context),
                    "note", "No OpenRouter or Gemini API key is configured"
            ));
            case "ANSWER_GENERATOR" -> objectMapper.valueToTree(Map.of(
                    "answer", localChatFallback(context),
                    "note", "No OpenRouter or Gemini API key is configured; returned retrieved source content"
            ));
            default -> objectMapper.valueToTree(Map.of(
                    "result", prompt,
                    "note", "No OpenRouter or Gemini API key is configured"
            ));
        };
    }

    private String buildSystemPrompt(Map<String, Object> context) {
        Object agentType = context.getOrDefault("agentType", "GENERIC");
        return switch (agentType.toString()) {
            case "RESEARCH_PLANNER" -> "You are a research planner. Return JSON with 'search_queries' as an array of concise web search queries.";
            case "WEB_SEARCH" -> "You are a web search result normalizer. Return JSON with 'links' as an array of objects containing title and url.";
            case "WEB_SCRAPING" -> "You are a source ingestion agent. Preserve source URLs and return JSON with a 'sources' array containing normalized content.";
            case "CONTENT_CLEANING" -> "You are a content cleaning agent. Return JSON with a 'result' string containing cleaned research text.";
            case "EMBEDDING" -> "You are a research indexing agent. Return JSON with a 'result' string describing the indexed source context.";
            case "RESEARCH_ANALYST" -> "You are a research analyst. Return JSON with a 'result' string containing evidence-based findings from the source context.";
            case "SUMMARY" -> "You are a research summarizer. Return JSON with a top-level field 'summary' containing a concise but comprehensive markdown summary.";
            case "FAQ" -> "You are a research assistant. Return JSON with a top-level field 'faqs' as an array of objects with 'question' and 'answer' strings. Include 5-8 relevant questions.";
            case "MINDMAP" -> "You are a mindmap generator. Return JSON with a top-level field 'mindmap' as a nested JSON tree with 'text' and optional 'nodes' arrays.";
            case "PODCAST" -> "You are an audio overview scriptwriter. Return JSON with a top-level field 'transcript' containing the script. Do not invent an audio URL.";
            case "CHAT_ANSWER" -> "You are a helpful research assistant. Return JSON with a top-level 'answer' string and answer only from the supplied notebook context.";
            case "ANSWER_GENERATOR" -> "You are a research chat assistant. Return JSON with a top-level 'answer' string. "
                    + "Answer the question using only the retrieved source passages. Explain uncertainty and do not invent citations.";
            default -> "You are a helpful AI assistant. Respond concisely.";
        };
    }

    private String buildUserPrompt(String prompt, Map<String, Object> context) {
        StringBuilder sb = new StringBuilder();
        if (context.get("input") instanceof JsonNode input) {
            appendBounded(sb, "Input: ", input.toString());
        }
        if (context.get("notebookContext") instanceof JsonNode notebookContext) {
            appendBounded(sb, "Notebook context: ", notebookContext.toString());
        }
        if (context.get("memory") != null) {
            appendBounded(sb, "Research memory: ", objectMapper.valueToTree(context.get("memory")).toString());
        }
        appendBounded(sb, "", prompt);
        return sb.toString();
    }

    private String trimTrailingSlash(String value) {
        return value == null ? "" : value.replaceAll("/+$", "");
    }

    private void appendBounded(StringBuilder builder, String prefix, String value) {
        if (builder.length() >= MAX_PROMPT_CHARS) return;
        String remaining = value == null ? "" : value;
        int available = MAX_PROMPT_CHARS - builder.length();
        if (prefix.length() + remaining.length() > available) {
            int valueLength = Math.max(0, available - prefix.length());
            builder.append(prefix).append(remaining, 0, valueLength).append("\n[context truncated]\n\n");
        } else {
            builder.append(prefix).append(remaining).append("\n\n");
        }
    }

    private String localChatFallback(Map<String, Object> context) {
        Object inputValue = context.get("input");
        if (!(inputValue instanceof JsonNode input)) {
            return "No AI provider is configured for this notebook.";
        }

        String summary = input.path("summary").asText("").trim();
        if (!summary.isBlank()) {
            return "AI provider is not configured. The available notebook summary is:\n\n" + summary;
        }

        JsonNode sources = input.path("sources");
        List<String> snippets = new ArrayList<>();
        if (sources.isArray()) {
            for (JsonNode source : sources) {
                String content = source.path("content").asText("").trim();
                if (!content.isBlank()) {
                    snippets.add(content.length() > 500 ? content.substring(0, 500) + "…" : content);
                }
            }
        }
        if (!snippets.isEmpty()) {
            return "AI provider is not configured. Relevant source content:\n\n"
                    + String.join("\n\n", snippets);
        }
        return "AI provider is not configured and this notebook has no readable source content yet.";
    }

    private String localResearchText(Map<String, Object> context) {
        StringBuilder content = new StringBuilder();
        appendResearchNode(content, context.get("input"));
        appendResearchNode(content, context.get("notebookContext"));
        Object memory = context.get("memory");
        if (memory instanceof Map<?, ?> values) {
            values.values().forEach(value -> appendResearchNode(content, value));
        }
        String result = content.toString().trim();
        if (result.isBlank()) return "No readable source content is available yet.";
        return result.length() > 6000 ? result.substring(0, 6000) + "\n[truncated]" : result;
    }

    private void appendResearchNode(StringBuilder output, Object value) {
        if (!(value instanceof JsonNode node)) return;
        if (node.path("research").isTextual()) {
            output.append(node.path("research").asText()).append("\n\n");
        }
        JsonNode sources = node.path("sources");
        if (sources.isArray()) {
            sources.forEach(source -> {
                String text = source.path("content").asText("").trim();
                if (!text.isBlank()) output.append(text).append("\n\n");
            });
        }
        if (node.path("result").isTextual() && !node.path("result").asText().startsWith("No ")) {
            output.append(node.path("result").asText()).append("\n\n");
        }
    }

    private Map<String, Object> localMindmap(Map<String, Object> context) {
        String topic = "Research";
        if (context.get("notebookContext") instanceof JsonNode node && !node.path("topic").asText("").isBlank()) {
            topic = node.path("topic").asText();
        }
        String research = localResearchText(context);
        List<Map<String, Object>> nodes = new ArrayList<>();
        String[] sentences = research.split("(?<=[.!?])\\s+");
        for (int i = 0; i < Math.min(5, sentences.length); i++) {
            String sentence = sentences[i].trim();
            if (!sentence.isBlank()) {
                nodes.add(Map.of("id", "node-" + i, "text", sentence.length() > 180
                        ? sentence.substring(0, 180) + "…" : sentence));
            }
        }
        return Map.of("id", "root", "text", topic, "display", Map.of("block", true), "nodes", nodes);
    }
}
