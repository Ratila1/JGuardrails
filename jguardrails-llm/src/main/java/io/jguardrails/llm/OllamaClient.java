package io.jguardrails.llm;

import io.jguardrails.core.GuardrailException;
import io.jguardrails.internal.json.JsonMappers;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Ollama LLM client for local model inference.
 *
 * <p>Connects to a locally running Ollama instance (default: {@code http://localhost:11434}).
 * Enables LLM-as-judge guardrails without any cloud API dependencies.</p>
 */
public class OllamaClient implements LlmClient {

    private static final ObjectMapper MAPPER = JsonMappers.json();
    private static final int DEFAULT_MAX_RESPONSE_BYTES = 1_000_000;

    private final String baseUrl;
    private final String model;
    private final HttpClient httpClient;
    private final int requestTimeoutMs;
    private final int maxResponseBytes;

    private OllamaClient(Builder builder) {
        if (builder.connectTimeoutMs < 1 || builder.requestTimeoutMs < 1) {
            throw new IllegalArgumentException("Ollama timeouts must be >= 1");
        }
        if (builder.maxResponseBytes < 1) {
            throw new IllegalArgumentException("maxResponseBytes must be >= 1");
        }
        this.baseUrl = builder.baseUrl.endsWith("/")
                ? builder.baseUrl.substring(0, builder.baseUrl.length() - 1)
                : builder.baseUrl;
        this.model = Objects.requireNonNull(builder.model, "model must not be null");
        this.requestTimeoutMs = builder.requestTimeoutMs;
        this.maxResponseBytes = builder.maxResponseBytes;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(builder.connectTimeoutMs))
                .build();
    }

    @Override
    public LlmResponse chat(LlmRequest request) {
        try {
            String body = buildRequestBody(request);
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/chat"))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofMillis(requestTimeoutMs))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<InputStream> response = httpClient.send(httpRequest,
                    HttpResponse.BodyHandlers.ofInputStream());
            String responseBody = readBounded(response);
            if (response.statusCode() != 200) {
                throw new GuardrailException(
                        "Ollama API error: HTTP " + response.statusCode());
            }
            return parseResponse(responseBody);
        } catch (GuardrailException e) {
            throw e;
        } catch (Exception e) {
            throw new GuardrailException("Failed to call Ollama API", e);
        }
    }

    @Override
    public CompletableFuture<LlmResponse> chatAsync(LlmRequest request) {
        try {
            String body = buildRequestBody(request);
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/chat"))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofMillis(requestTimeoutMs))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            return httpClient.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofByteArray())
                    .thenApply(response -> {
                        if (response.statusCode() != 200) {
                            throw new GuardrailException(
                                    "Ollama API error: HTTP " + response.statusCode());
                        }
                        if (response.body().length > maxResponseBytes) {
                            throw new GuardrailException(
                                    "Ollama API response exceeded size limit");
                        }
                        return parseResponse(new String(response.body(), StandardCharsets.UTF_8));
                    });
        } catch (Exception e) {
            return CompletableFuture.failedFuture(
                    new GuardrailException("Failed to build Ollama request", e));
        }
    }

    private String readBounded(HttpResponse<InputStream> response) throws IOException {
        try (InputStream stream = response.body()) {
            byte[] bytes = stream.readNBytes(maxResponseBytes + 1);
            if (bytes.length > maxResponseBytes) {
                throw new GuardrailException("Ollama API response exceeded size limit");
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private String buildRequestBody(LlmRequest request) {
        try {
            ObjectNode root = MAPPER.createObjectNode();
            root.put("model", resolveModel(request));
            root.put("stream", false);

            ArrayNode messages = root.putArray("messages");
            for (LlmRequest.Message msg : request.getMessages()) {
                ObjectNode msgNode = messages.addObject();
                msgNode.put("role", msg.role());
                msgNode.put("content", msg.content());
            }
            ObjectNode options = root.putObject("options");
            options.put("temperature", request.getTemperature());
            options.put("num_predict", request.getMaxTokens());
            return MAPPER.writeValueAsString(root);
        } catch (JacksonException e) {
            throw new GuardrailException("Failed to serialize Ollama request", e);
        }
    }

    private String resolveModel(LlmRequest request) {
        String requestedModel = request.getModel();
        return requestedModel == null || requestedModel.isBlank() ? model : requestedModel;
    }

    private LlmResponse parseResponse(String responseBody) {
        try {
            JsonNode root = MAPPER.readTree(responseBody);
            String content = root.path("message").path("content").asString();
            return new LlmResponse(content, model, 0, 0);
        } catch (JacksonException e) {
            throw new GuardrailException("Failed to parse Ollama response", e);
        }
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link OllamaClient}. */
    public static final class Builder {
        private String baseUrl = "http://localhost:11434";
        private String model = "llama3";
        private int connectTimeoutMs = 10_000;
        private int requestTimeoutMs = 60_000;
        private int maxResponseBytes = DEFAULT_MAX_RESPONSE_BYTES;

        private Builder() {}

        public Builder baseUrl(String baseUrl) { this.baseUrl = baseUrl; return this; }
        public Builder model(String model) { this.model = model; return this; }
        public Builder connectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
            return this;
        }
        public Builder requestTimeoutMs(int requestTimeoutMs) {
            this.requestTimeoutMs = requestTimeoutMs;
            return this;
        }
        public Builder timeoutMs(int timeoutMs) {
            this.connectTimeoutMs = timeoutMs;
            this.requestTimeoutMs = timeoutMs;
            return this;
        }
        public Builder maxResponseBytes(int maxResponseBytes) {
            this.maxResponseBytes = maxResponseBytes;
            return this;
        }

        public OllamaClient build() { return new OllamaClient(this); }
    }
}
