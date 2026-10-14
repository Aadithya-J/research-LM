package com.researchlm.agent.infrastructure.impl;

import com.researchlm.agent.domain.AgentExecutionContext;
import com.researchlm.agent.domain.AgentExecutionResult;
import com.researchlm.agent.domain.AgentType;
import com.researchlm.ai.application.AiTextService;
import com.researchlm.integration.document.DocumentTextExtractor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fetches URL and uploaded sources and converts HTML, PDF, and Office files into bounded plain text. */
@Component
public class WebScrapingAgent extends AbstractTemplateAgent {

    private static final int MAX_SOURCE_CHARS = 200_000;
    private static final int MAX_TEXT_BYTES = 2_000_000;
    // Matches the web client's 10 MB upload limit.
    private static final int MAX_DOCUMENT_BYTES = 10 * 1024 * 1024;
    private static final Pattern CHARSET = Pattern.compile("charset=\"?([\\w.:-]+)");

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final DocumentTextExtractor documentTextExtractor;

    public WebScrapingAgent(AiTextService aiTextService, ObjectMapper objectMapper,
                            DocumentTextExtractor documentTextExtractor) {
        super(aiTextService);
        this.objectMapper = objectMapper;
        this.documentTextExtractor = documentTextExtractor;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                // Redirects are followed manually in fetch() so every hop is
                // checked against private and cloud metadata addresses.
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public AgentType type() { return AgentType.WEB_SCRAPING; }

    @Override
    public AgentExecutionResult execute(AgentExecutionContext context) {
        try {
            JsonNode notebookContext = context.memory().get("NOTEBOOK_CONTEXT");
            JsonNode sources = notebookContext == null
                    ? (context.input() == null ? objectMapper.createArrayNode() : context.input().path("sources"))
                    : notebookContext.path("sources");
            ObjectNode output = objectMapper.createObjectNode();
            ArrayNode fetchedSources = output.putArray("sources");
            Set<String> knownUrls = new HashSet<>();
            int fetched = 0;

            if (sources != null && sources.isArray()) {
                for (JsonNode source : sources) {
                    ObjectNode copy = copySource(source);
                    String url = copy.path("url").asText("").trim();
                    String content = copy.path("content").asText("").trim();
                    if (!url.isBlank()) {
                        knownUrls.add(url);
                    }
                    if (content.isBlank() && !url.isBlank()) {
                        try {
                            content = fetch(url);
                            fetched++;
                        } catch (RuntimeException fetchFailure) {
                            copy.put("fetchError", fetchFailure.getMessage() == null
                                    ? "Unable to fetch source" : fetchFailure.getMessage());
                        }
                    }
                    if (!content.isBlank()) {
                        copy.put("content", limit(content));
                    }
                    fetchedSources.add(copy);
                }
            }

            // The Python topic-research flow discovers URLs before scraping
            // them. Preserve that behavior when the Java search agent returns
            // structured links, while still retaining user-supplied sources.
            JsonNode searchResults = context.memory().get("WEB_SEARCH");
            JsonNode links = searchResults == null ? null : searchResults.path("links");
            if (links != null && links.isArray()) {
                for (JsonNode link : links) {
                    String url = link.isTextual() ? link.asText().trim() : link.path("url").asText("").trim();
                    if (url.isBlank() || !knownUrls.add(url)) {
                        continue;
                    }
                    ObjectNode generatedSource = objectMapper.createObjectNode();
                    generatedSource.put("type", "URL");
                    generatedSource.put("url", url);
                    if (link.isObject() && link.has("title")) {
                        generatedSource.put("label", link.path("title").asText());
                    }
                    try {
                        generatedSource.put("content", limit(fetch(url)));
                        fetched++;
                    } catch (RuntimeException fetchFailure) {
                        generatedSource.put("fetchError", fetchFailure.getMessage() == null
                                ? "Unable to fetch source" : fetchFailure.getMessage());
                    }
                    fetchedSources.add(generatedSource);
                }
            }

            output.put("fetchedUrlCount", fetched);
            output.put("result", "URL sources fetched and normalized; existing manual content was preserved.");
            return AgentExecutionResult.ok(output);
        } catch (Exception ex) {
            return AgentExecutionResult.fail("Source scraping failed: " + ex.getMessage());
        }
    }

    private ObjectNode copySource(JsonNode source) {
        return source != null && source.isObject()
                ? (ObjectNode) source.deepCopy()
                : objectMapper.createObjectNode();
    }

    private String fetch(String rawUrl) {
        URI uri;
        try {
            uri = URI.create(rawUrl);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid URL");
        }
        if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null) {
            throw new IllegalArgumentException("Only http(s) URLs are supported");
        }
        try {
            URI current = uri;
            for (int redirect = 0; redirect <= 3; redirect++) {
                rejectPrivateAddress(current.getHost());
                HttpRequest request = HttpRequest.newBuilder(current)
                        .timeout(Duration.ofSeconds(30))
                        .header("Accept", "text/html,text/plain,application/xhtml+xml,*/*;q=0.8")
                        .header("User-Agent", "ResearchLMResearchBot/1.0")
                        .GET()
                        .build();
                HttpResponse<InputStream> response = httpClient.send(
                        request, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    if (response.statusCode() >= 300 && response.statusCode() < 400) {
                        String location = response.headers().firstValue("location").orElse("");
                        if (location.isBlank() || redirect == 3) throw new IllegalArgumentException("Too many redirects");
                        current = current.resolve(location);
                        if (!("http".equalsIgnoreCase(current.getScheme())
                                || "https".equalsIgnoreCase(current.getScheme())) || current.getHost() == null) {
                            throw new IllegalArgumentException("Invalid redirect URL");
                        }
                        continue;
                    }
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        throw new IllegalArgumentException("HTTP " + response.statusCode());
                    }
                    String contentType = response.headers().firstValue("content-type").orElse("").toLowerCase(Locale.ROOT);
                    DocumentTextExtractor.Format format = documentTextExtractor.detect(contentType, current.getPath());
                    if (format != null) {
                        return limit(documentTextExtractor.extract(format, readBody(body, MAX_DOCUMENT_BYTES)));
                    }
                    if (!contentType.isBlank()
                            && !(contentType.contains("text/html") || contentType.contains("text/plain")
                            || contentType.contains("application/xhtml+xml"))) {
                        throw new IllegalArgumentException("Source is not textual");
                    }
                    return cleanMarkup(new String(readBody(body, MAX_TEXT_BYTES), charset(contentType)));
                }
            }
            throw new IllegalArgumentException("Unable to fetch source");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Fetch interrupted");
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Network request failed");
        }
    }

    private byte[] readBody(InputStream body, int maxBytes) throws java.io.IOException {
        byte[] bytes = body.readNBytes(maxBytes + 1);
        if (bytes.length > maxBytes) {
            throw new IllegalArgumentException("Source response is too large");
        }
        return bytes;
    }

    private Charset charset(String contentType) {
        Matcher matcher = CHARSET.matcher(contentType);
        if (matcher.find()) {
            try {
                return Charset.forName(matcher.group(1));
            } catch (IllegalArgumentException ignored) {
                // Unknown charset label: fall back to UTF-8.
            }
        }
        return StandardCharsets.UTF_8;
    }

    private void rejectPrivateAddress(String host) {
        if ("localhost".equalsIgnoreCase(host) || host.endsWith(".local")) {
            throw new IllegalArgumentException("Private hosts are not allowed");
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (address.isAnyLocalAddress() || address.isLoopbackAddress()
                        || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {
                    throw new IllegalArgumentException("Private hosts are not allowed");
                }
            }
        } catch (java.io.IOException ex) {
            throw new IllegalArgumentException("Unable to resolve source host");
        }
    }

    private String cleanMarkup(String value) {
        String text = value == null ? "" : value
                .replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?is)<[^>]+>", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replaceAll("\\s+", " ")
                .trim();
        return limit(text);
    }

    private String limit(String value) {
        return value.length() > MAX_SOURCE_CHARS
                ? value.substring(0, MAX_SOURCE_CHARS) + "\n[truncated]"
                : value;
    }
}
