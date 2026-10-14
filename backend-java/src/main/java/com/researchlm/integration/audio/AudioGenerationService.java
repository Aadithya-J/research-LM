package com.researchlm.integration.audio;

import com.researchlm.integration.storage.MinioObjectStorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Generates podcast audio and stores it in MinIO. */
@Service
public class AudioGenerationService {

    private static final Logger log = LoggerFactory.getLogger(AudioGenerationService.class);

    private final ObjectMapper objectMapper;
    private final MinioObjectStorageService storageService;
    private final HttpClient httpClient;
    private final String provider;
    private final String lemonfoxApiKey;
    private final String lemonfoxUrl;
    private final String lemonfoxVoice;
    private final String localCommand;
    private final String localVoice;

    public AudioGenerationService(
            ObjectMapper objectMapper,
            MinioObjectStorageService storageService,
            @Value("${app.tts.provider:auto}") String provider,
            @Value("${app.tts.lemonfox-api-key:}") String lemonfoxApiKey,
            @Value("${app.tts.lemonfox-url:https://api.lemonfox.ai/v1/audio/speech}") String lemonfoxUrl,
            @Value("${app.tts.lemonfox-voice:jessica}") String lemonfoxVoice,
            @Value("${app.tts.local-command:espeak-ng}") String localCommand,
            @Value("${app.tts.local-voice:en-us}") String localVoice) {
        this.objectMapper = objectMapper;
        this.storageService = storageService;
        this.provider = provider == null ? "auto" : provider.trim().toLowerCase();
        this.lemonfoxApiKey = lemonfoxApiKey == null ? "" : lemonfoxApiKey.trim();
        this.lemonfoxUrl = lemonfoxUrl;
        this.lemonfoxVoice = lemonfoxVoice;
        this.localCommand = localCommand == null || localCommand.isBlank() ? "espeak-ng" : localCommand.trim();
        this.localVoice = localVoice == null || localVoice.isBlank() ? "en-us" : localVoice.trim();
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    public GeneratedAudio generate(JsonNode podcast, UUID notebookId) {
        List<TranscriptSegment> segments = transcriptSegments(podcast);
        if (segments.isEmpty()) throw new IllegalStateException("Podcast transcript is empty");
        String text = segments.stream()
                .map(segment -> segment.name() + ": " + segment.text())
                .reduce((left, right) -> left + "\n\n" + right)
                .orElseThrow();

        AudioBytes audio = useLemonFox() ? generateWithLemonFox(text) : generateLocally(text);
        String url = storageService.uploadAudio(audio.bytes(), notebookId, audio.extension(), audio.contentType());
        return new GeneratedAudio(url, audio.extension(), segments);
    }

    private boolean useLemonFox() {
        return ("lemonfox".equals(provider) || "auto".equals(provider)) && !lemonfoxApiKey.isBlank();
    }

    private AudioBytes generateWithLemonFox(String text) {
        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "input", text,
                    "voice", lemonfoxVoice,
                    "response_format", "mp3"
            ));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(lemonfoxUrl))
                    .timeout(Duration.ofMinutes(5))
                    .header("Authorization", "Bearer " + lemonfoxApiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("LemonFox TTS failed with HTTP " + response.statusCode());
            }
            return new AudioBytes(response.body(), "mp3", "audio/mpeg");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("TTS request interrupted", ex);
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException stateException) throw stateException;
            throw new IllegalStateException("LemonFox TTS request failed", ex);
        }
    }

    private AudioBytes generateLocally(String text) {
        if (isWindows() && "espeak-ng".equalsIgnoreCase(localCommand)) {
            return generateWithWindowsSpeech(text);
        }

        Path output = null;
        try {
            output = Files.createTempFile("researchlm-tts-", ".wav");
            Process process = new ProcessBuilder(
                    localCommand, "--stdin", "-w", output.toString(), "-v", localVoice)
                    .redirectErrorStream(true)
                    .start();
            process.getOutputStream().write(text.getBytes(StandardCharsets.UTF_8));
            process.getOutputStream().close();
            if (!process.waitFor(120, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("Local TTS process timed out");
            }
            if (process.exitValue() != 0 || !Files.exists(output) || Files.size(output) == 0) {
                String outputText = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                throw new IllegalStateException("Local TTS process failed: " + outputText);
            }
            return new AudioBytes(Files.readAllBytes(output), "wav", "audio/wav");
        } catch (IOException ex) {
            throw new IllegalStateException("Local TTS command is unavailable: " + localCommand, ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Local TTS process interrupted", ex);
        } finally {
            if (output != null) {
                try { Files.deleteIfExists(output); } catch (IOException ignored) { }
            }
        }
    }

    /**
     * Windows development machines generally do not have espeak-ng installed.
     * Use the built-in SAPI voice in that case so local audio generation works
     * without an external TTS account or native package installation.
     */
    private AudioBytes generateWithWindowsSpeech(String text) {
        Path output = null;
        Path input = null;
        try {
            output = Files.createTempFile("researchlm-tts-", ".wav");
            input = Files.createTempFile("researchlm-tts-", ".txt");
            Files.writeString(input, text, StandardCharsets.UTF_8);

            String script = "$ErrorActionPreference='Stop'; "
                    + "Add-Type -AssemblyName System.Speech; "
                    + "$s=New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                    + "$s.SetOutputToWaveFile('" + powershellQuote(output.toString()) + "'); "
                    + "$s.Speak((Get-Content -LiteralPath '" + powershellQuote(input.toString()) + "' -Raw)); "
                    + "$s.Dispose()";
            Process process = new ProcessBuilder(
                    "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                    "-Command", script)
                    .redirectErrorStream(true)
                    .start();
            if (!process.waitFor(120, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("Windows TTS process timed out");
            }
            String outputText = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.exitValue() != 0 || !Files.exists(output) || Files.size(output) == 0) {
                throw new IllegalStateException("Windows TTS process failed: " + outputText.trim());
            }
            return new AudioBytes(Files.readAllBytes(output), "wav", "audio/wav");
        } catch (IOException ex) {
            throw new IllegalStateException("Windows built-in TTS is unavailable", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Windows TTS process interrupted", ex);
        } finally {
            if (input != null) {
                try { Files.deleteIfExists(input); } catch (IOException ignored) { }
            }
            if (output != null) {
                try { Files.deleteIfExists(output); } catch (IOException ignored) { }
            }
        }
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "")
                .toLowerCase(Locale.ROOT)
                .contains("win");
    }

    private String powershellQuote(String value) {
        return value.replace("'", "''");
    }

    private List<TranscriptSegment> transcriptSegments(JsonNode podcast) {
        List<TranscriptSegment> result = new ArrayList<>();
        JsonNode transcript = podcast == null ? null : podcast.get("transcript");
        if (transcript == null || transcript.isNull()) return result;
        if (transcript.isTextual() && !transcript.asText().isBlank()) {
            result.add(new TranscriptSegment("Michael", transcript.asText().trim()));
        } else if (transcript.isArray()) {
            for (JsonNode segment : transcript) {
                String text = segment.path("transcript").asText("").trim();
                if (!text.isBlank()) result.add(new TranscriptSegment(
                        segment.path("name").asText("Michael"), text));
            }
        }
        return result;
    }

    public record GeneratedAudio(String url, String extension, List<TranscriptSegment> transcript) {}
    public record TranscriptSegment(String name, String text) {}
    private record AudioBytes(byte[] bytes, String extension, String contentType) {}
}
