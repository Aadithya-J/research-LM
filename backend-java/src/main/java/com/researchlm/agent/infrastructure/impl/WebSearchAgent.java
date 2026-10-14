package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

@Component
public class WebSearchAgent extends AbstractTemplateAgent {
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String braveApiKey;
    private final String serpApiKey;
    private final int maxResults;

    public WebSearchAgent(
            AiTextService aiTextService,
            ObjectMapper objectMapper,
            @Value("${app.research.search.brave-api-key:}") String braveApiKey,
            @Value("${app.research.search.serp-api-key:}") String serpApiKey,
            @Value("${app.research.search.max-results:8}") int maxResults) {
        super(aiTextService);
        this.objectMapper = objectMapper;
        this.braveApiKey = braveApiKey == null ? "" : braveApiKey.trim();
        this.serpApiKey = serpApiKey == null ? "" : serpApiKey.trim();
        this.maxResults = Math.max(1, Math.min(maxResults, 20));
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override public AgentType type() { return AgentType.WEB_SEARCH; }

    @Override
    public AgentExecutionResult execute(AgentExecutionContext context) {
        try {
            Set<String> queries = new java.util.LinkedHashSet<>();
            JsonNode input = context.input();
            if (input != null && input.path("search_queries").isArray()) {
                input.path("search_queries").forEach(query -> {
                    if (query.isTextual() && !query.asText().isBlank()) queries.add(query.asText().trim());
                });
            }
            JsonNode notebook = context.memory().get("NOTEBOOK_CONTEXT");
            if (queries.isEmpty() && notebook != null && !notebook.path("topic").asText("").isBlank()) {
                queries.add(notebook.path("topic").asText().trim());
            }

            ObjectNode output = objectMapper.createObjectNode();
            ArrayNode links = output.putArray("links");
            Set<String> knownUrls = new HashSet<>();
            String provider = braveApiKey.isBlank() ? (serpApiKey.isBlank() ? "duckduckgo" : "serpapi") : "brave";
            int queryCount = 0;
            for (String query : queries) {
                if (queryCount++ >= 3 || links.size() >= maxResults) break;
                JsonNode results = search(query);
                if (results == null || !results.isArray()) continue;
                for (JsonNode result : results) {
                    String url = result.path("url").asText("").trim();
                    if (url.isBlank() || !isHttpUrl(url) || !knownUrls.add(url)) continue;
                    ObjectNode link = links.addObject();
                    link.put("title", result.path("title").asText(url));
                    link.put("url", url);
                    if (result.has("description")) link.put("description", result.path("description").asText());
                    if (links.size() >= maxResults) break;
                }
            }
            output.put("provider", provider);
            output.put("queryCount", queries.size());
            output.put("result", links.isEmpty() ? "No web search results were found" : "Web search results collected");
            return AgentExecutionResult.ok(output);
        } catch (Exception ex) {
            // Search is additive: a notebook with manual/URL sources can still
            // be processed when an external search provider is unavailable.
            ObjectNode degraded = objectMapper.createObjectNode();
            degraded.putArray("links");
            degraded.put("result", "External search was unavailable; continuing with supplied sources");
            degraded.put("searchError", ex.getMessage() == null ? "Search request failed" : ex.getMessage());
            return AgentExecutionResult.ok(degraded);
        }
    }

    private JsonNode search(String query) {
        if (!braveApiKey.isBlank()) return brave(query);
        if (!serpApiKey.isBlank()) return serpApi(query);
        return duckDuckGo(query);
    }

    private JsonNode brave(String query) {
        JsonNode response = get("https://api.search.brave.com/res/v1/web/search?q="
                + encode(query) + "&count=" + maxResults,
                java.util.Map.of("Accept", "application/json", "X-Subscription-Token", braveApiKey));
        ArrayNode results = objectMapper.createArrayNode();
        response.path("web").path("results").forEach(item -> {
            ObjectNode result = results.addObject();
            result.put("title", item.path("title").asText());
            result.put("url", item.path("url").asText());
            result.put("description", item.path("description").asText(""));
        });
        return results;
    }

    private JsonNode serpApi(String query) {
        JsonNode response = get("https://serpapi.com/search.json?q=" + encode(query)
                        + "&engine=google&num=" + maxResults + "&api_key=" + encode(serpApiKey),
                java.util.Map.of("Accept", "application/json"));
        ArrayNode results = objectMapper.createArrayNode();
        response.path("organic_results").forEach(item -> {
            ObjectNode result = results.addObject();
            result.put("title", item.path("title").asText());
            result.put("url", item.path("link").asText());
            result.put("description", item.path("snippet").asText(""));
        });
        return results;
    }

    private JsonNode duckDuckGo(String query) {
        String html = getText("https://html.duckduckgo.com/html/?q=" + encode(query),
                java.util.Map.of("Accept", "text/html", "User-Agent", "ResearchLMResearchBot/1.0"));
        ArrayNode results = objectMapper.createArrayNode();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                "result__a[^>]*href=\\\"([^\\\"]+)\\\"[^>]*>(.*?)</a>",
                java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL).matcher(html);
        while (matcher.find() && results.size() < maxResults) {
            String url = decodeSearchUrl(matcher.group(1));
            if (!isHttpUrl(url)) continue;
            ObjectNode result = results.addObject();
            result.put("title", stripHtml(matcher.group(2)));
            result.put("url", url);
        }
        return results;
    }

    private JsonNode get(String url, java.util.Map<String, String> headers) {
        try {
            return objectMapper.readTree(getText(url, headers));
        } catch (Exception ex) {
            throw new IllegalStateException("Search provider returned invalid JSON", ex);
        }
    }

    private String getText(String url, java.util.Map<String, String> headers) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .GET();
            headers.forEach(builder::header);
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Search provider returned HTTP " + response.statusCode());
            }
            return response.body();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Search request interrupted", ex);
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException stateException) throw stateException;
            throw new IllegalStateException("Search request failed", ex);
        }
    }

    private String decodeSearchUrl(String value) {
        String normalized = value.replace("&amp;", "&");
        int uddg = normalized.indexOf("uddg=");
        if (uddg >= 0) {
            String encoded = normalized.substring(uddg + 5);
            int amp = encoded.indexOf('&');
            if (amp >= 0) encoded = encoded.substring(0, amp);
            return URLDecoder.decode(encoded, StandardCharsets.UTF_8);
        }
        return normalized.startsWith("//") ? "https:" + normalized : normalized;
    }

    private String stripHtml(String value) {
        return value.replaceAll("(?is)<[^>]+>", "")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .trim();
    }

    private boolean isHttpUrl(String value) {
        try {
            URI uri = URI.create(value);
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
