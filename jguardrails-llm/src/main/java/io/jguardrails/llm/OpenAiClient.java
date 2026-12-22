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
 * OpenAI-compatible LLM client using {@link java.net.http.HttpClient}.
 *
 * <p>Compatible with: OpenAI, Azure OpenAI, vLLM, LiteLLM, and any OpenAI-compatible API.</p>
 *
 * <p>Responses are read with a configurable size bound, request and connect timeouts are
 * configurable, and HTTP error messages never include the response body.</p>
 */
public class OpenAiClient implements LlmClient {

    private static final ObjectMapper MAPPER = JsonMappers.json();
    private static final int DEFAULT_MAX_RESPONSE_BYTES = 1_000_000;

    private final String apiKey;
    private final String baseUrl;
    private final String defaultModel;
    private final HttpClient httpClient;
    private final int requestTimeoutMs;
    private final int maxResponseBytes;

    private OpenAiClient(Builder builder) {
        if (builder.timeoutMs < 1) {
            throw new IllegalArgumentException("timeoutMs must be >= 1");
        }
        if (builder.requestTimeoutMs < -1 || builder.requestTimeoutMs == 0) {
            throw new IllegalArgumentException("requestTimeoutMs must be > 0 or -1");
        }
        if (builder.maxResponseBytes < 1) {
            throw new IllegalArgumentException("maxResponseBytes must be >= 1");
        }
        this.apiKey = Objects.requireNonNull(builder.apiKey, "apiKey must not be null");
        this.baseUrl = builder.baseUrl.endsWith("/")
                ? builder.baseUrl.substring(0, builder.baseUrl.length() - 1)
                : builder.baseUrl;
        this.defaultModel = builder.model;
        this.requestTimeoutMs = builder.requestTimeoutMs > 0
                ? builder.requestTimeoutMs : builder.timeoutMs;
        this.maxResponseBytes = builder.maxResponseBytes;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(builder.timeoutMs))
                .build();
    }

    @Override
    public LlmResponse chat(LlmRequest request) {
        try {
            String body = buildRequestBody(request);
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .timeout(Duration.ofMillis(requestTimeoutMs))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<InputStream> response = httpClient.send(httpRequest,
                    HttpResponse.BodyHandlers.ofInputStream());
            String responseBody = readBounded(response);

            if (response.statusCode() != 200) {
                throw new GuardrailException(
                        "OpenAI API error: HTTP " + response.statusCode());
            }
            return parseResponse(responseBody);
        } catch (GuardrailException e) {
            throw e;
        } catch (Exception e) {
            throw new GuardrailException("Failed to call OpenAI API", e);
        }
    }

    @Override
    public CompletableFuture<LlmResponse> chatAsync(LlmRequest request) {
        try {
            String body = buildRequestBody(request);
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .timeout(Duration.ofMillis(requestTimeoutMs))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            return httpClient.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofByteArray())
                    .thenApply(response -> {
                        if (response.statusCode() != 200) {
                            throw new GuardrailException(
                                    "OpenAI API error: HTTP " + response.statusCode());
                        }
                        if (response.body().length > maxResponseBytes) {
                            throw new GuardrailException(
                                    "OpenAI API response exceeded size limit");
                        }
                        return parseResponse(new String(response.body(), StandardCharsets.UTF_8));
                    });
        } catch (Exception e) {
            return CompletableFuture.failedFuture(
                    new GuardrailException("Failed to build OpenAI request", e));
        }
    }

    private String readBounded(HttpResponse<InputStream> response) throws IOException {
        try (InputStream stream = response.body()) {
            byte[] bytes = stream.readNBytes(maxResponseBytes + 1);
            if (bytes.length > maxResponseBytes) {
                throw new GuardrailException("OpenAI API response exceeded size limit");
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private String buildRequestBody(LlmRequest request) {
        try {
            ObjectNode root = MAPPER.createObjectNode();
            root.put("model", resolveModel(request));
            root.put("temperature", request.getTemperature());
            root.put("max_tokens", request.getMaxTokens());

            ArrayNode messages = root.putArray("messages");
            for (LlmRequest.Message msg : request.getMessages()) {
                ObjectNode msgNode = messages.addObject();
                msgNode.put("role", msg.role());
                msgNode.put("content", msg.content());
            }
            return MAPPER.writeValueAsString(root);
        } catch (JacksonException e) {
            throw new GuardrailException("Failed to serialize OpenAI request", e);
        }
    }

    private String resolveModel(LlmRequest request) {
        String model = request.getModel();
        return model == null || model.isBlank() ? defaultModel : model;
    }

    private LlmResponse parseResponse(String responseBody) {
        try {
            JsonNode root = MAPPER.readTree(responseBody);
            String content = root.path("choices").path(0)
                    .path("message").path("content").asString();
            String model = root.path("model").asString("unknown");
            int promptTokens = root.path("usage").path("prompt_tokens").asInt(0);
            int completionTokens = root.path("usage").path("completion_tokens").asInt(0);
            return new LlmResponse(content, model, promptTokens, completionTokens);
        } catch (JacksonException e) {
            throw new GuardrailException("Failed to parse OpenAI response", e);
        }
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link OpenAiClient}. */
    public static final class Builder {
        private String apiKey;
        private String baseUrl = "https://api.openai.com/v1";
        private String model = "gpt-4o-mini";
        private int timeoutMs = 5000;
        private int requestTimeoutMs = -1;
        private int maxResponseBytes = DEFAULT_MAX_RESPONSE_BYTES;

        private Builder() {}

        public Builder apiKey(String apiKey) { this.apiKey = apiKey; return this; }
        public Builder baseUrl(String baseUrl) { this.baseUrl = baseUrl; return this; }
        public Builder model(String model) { this.model = model; return this; }
        public Builder timeoutMs(int timeoutMs) { this.timeoutMs = timeoutMs; return this; }
        public Builder requestTimeoutMs(int requestTimeoutMs) {
            this.requestTimeoutMs = requestTimeoutMs;
            return this;
        }
        public Builder maxResponseBytes(int maxResponseBytes) {
            this.maxResponseBytes = maxResponseBytes;
            return this;
        }

        public OpenAiClient build() { return new OpenAiClient(this); }
    }
}
