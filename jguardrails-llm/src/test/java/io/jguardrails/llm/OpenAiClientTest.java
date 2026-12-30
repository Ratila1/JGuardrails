package io.jguardrails.llm;

import com.sun.net.httpserver.HttpServer;
import io.jguardrails.core.GuardrailException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("OpenAiClient")
class OpenAiClientTest {

    @Test
    @DisplayName("request model and OpenAI-compatible response are handled")
    void chat_usesRequestModelAndParsesResponse() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));

            byte[] response = """
                    {"model":"request-model","choices":[{"message":{"content":"ok"}}],"usage":{"prompt_tokens":2,"completion_tokens":3}}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        try {
            OpenAiClient client = OpenAiClient.builder()
                    .apiKey("test-key")
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
                    .model("client-default")
                    .build();

            LlmRequest request = LlmRequest.builder("request-model")
                    .userMessage("hello")
                    .temperature(0.2)
                    .maxTokens(123)
                    .build();
            LlmResponse response = client.chat(request);

            assertThat(response.getContent()).isEqualTo("ok");
            assertThat(response.getPromptTokens()).isEqualTo(2);
            assertThat(response.getCompletionTokens()).isEqualTo(3);
            assertThat(authorization.get()).isEqualTo("Bearer test-key");
            assertThat(requestBody.get())
                    .contains("\"model\":\"request-model\"")
                    .contains("\"temperature\":0.2")
                    .contains("\"max_tokens\":123")
                    .contains("\"response_format\":{\"type\":\"json_object\"}");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("cleartext HTTP uses HTTP/1.1 without Upgrade header and delivers body")
    void chat_overHttp1ForCleartextBaseUrl_sendsNoUpgradeHeaderAndDeliversBody() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> upgradeHeader = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getRequestHeaders().entrySet().stream()
                    .filter(entry -> entry.getKey().equalsIgnoreCase("Upgrade"))
                    .findFirst()
                    .ifPresent(entry -> upgradeHeader.set(String.join(",", entry.getValue())));
            byte[] response = ("{\"model\":\"request-model\",\"choices\":[{\"message\":{\"content\":\"ok\"}}],"
                    + "\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":1}}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        try {
            OpenAiClient client = OpenAiClient.builder()
                    .apiKey("test-key")
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
                    .model("client-default")
                    .build();
            LlmResponse response = client.chat(LlmRequest.builder("request-model")
                    .userMessage("hello")
                    .temperature(0.0)
                    .maxTokens(16)
                    .build());

            assertThat(response.getContent()).isEqualTo("ok");
            assertThat(upgradeHeader.get()).as("Upgrade header must not be sent over cleartext HTTP").isNull();
            assertThat(requestBody.get()).contains("hello");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("slow body is bounded by total request deadline")
    void slowBodyTimesOut() throws Exception {
        CountDownLatch releaseResponse = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            try {
                exchange.getRequestBody().readAllBytes();
                byte[] response = "{\"choices\":[{\"message\":{\"content\":\"slow\"}}]}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write(response);
                exchange.getResponseBody().flush();
                try {
                    releaseResponse.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            OpenAiClient client = OpenAiClient.builder()
                    .apiKey("test-key")
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
                    .timeoutMs(100)
                    .requestTimeoutMs(100)
                    .build();
            long start = System.nanoTime();
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                            client.chat(LlmRequest.builder("model").userMessage("hi").build()))
                    .isInstanceOf(GuardrailException.class)
                    .hasMessageContaining("timed out");
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            org.assertj.core.api.Assertions.assertThat(elapsedMs).isLessThan(900L);
        } finally {
            releaseResponse.countDown();
            server.stop(0);
        }
    }

    @Test
    @DisplayName("oversized async response is rejected while streaming")
    void oversizedAsyncResponseRejected() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] response = ("x".repeat(200)).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        try {
            OpenAiClient client = OpenAiClient.builder()
                    .apiKey("test-key")
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
                    .maxResponseBytes(50)
                    .build();
            LlmRequest request = LlmRequest.builder("model").userMessage("hi").build();
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> client.chatAsync(request).join())
                    .hasRootCauseInstanceOf(GuardrailException.class)
                    .hasRootCauseMessage("OpenAI API response exceeded size limit");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("malformed LLM JSON fails without leaking the response body")
    void chat_malformedResponse_failsSafely() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            byte[] response = "{\"choices\": [ broken".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        try {
            OpenAiClient client = OpenAiClient.builder()
                    .apiKey("test-key")
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
                    .build();

            assertThatThrownBy(() -> client.chat(LlmRequest.builder("model").userMessage("hi").build()))
                    .isInstanceOf(GuardrailException.class)
                    .hasMessage("Failed to parse OpenAI response")
                    .satisfies(e -> assertThat(e.getCause()).isNotNull());
        } finally {
            server.stop(0);
        }
    }
}
