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

@DisplayName("OllamaClient")
class OllamaClientTest {

    @Test
    @DisplayName("sends model, temperature and num_predict and parses response")
    void chatSendsOptionsAndParses() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"message\":{\"content\":\"ok\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        try {
            OllamaClient client = OllamaClient.builder()
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                    .model("client-model")
                    .build();
            LlmResponse response = client.chat(LlmRequest.builder("request-model")
                    .userMessage("hello").temperature(0.2).maxTokens(123).build());

            assertThat(response.getContent()).isEqualTo("ok");
            assertThat(body.get())
                    .contains("\"model\":\"request-model\"")
                    .contains("\"stream\":false")
                    .contains("\"temperature\":0.2")
                    .contains("\"num_predict\":123");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("slow Ollama body is bounded by total deadline")
    void slowBodyTimesOut() throws Exception {
        CountDownLatch releaseResponse = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            try {
                exchange.getRequestBody().readAllBytes();
                byte[] response = "{\"message\":{\"content\":\"slow\"}}"
                        .getBytes(StandardCharsets.UTF_8);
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
            OllamaClient client = OllamaClient.builder()
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                    .requestTimeoutMs(100)
                    .build();
            long start = System.nanoTime();
            assertThatThrownBy(() -> client.chat(
                    LlmRequest.builder("model").userMessage("hi").build()))
                    .isInstanceOf(GuardrailException.class)
                    .hasMessageContaining("timed out");
            assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                    .isLessThan(900L);
        } finally {
            releaseResponse.countDown();
            server.stop(0);
        }
    }

    @Test
    @DisplayName("oversized Ollama response is rejected")
    void oversizedResponseRejected() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] response = ("x".repeat(200)).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        try {
            OllamaClient client = OllamaClient.builder()
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                    .maxResponseBytes(50)
                    .build();
            assertThatThrownBy(() -> client.chat(
                    LlmRequest.builder("model").userMessage("hi").build()))
                    .isInstanceOf(GuardrailException.class)
                    .hasMessageContaining("exceeded size limit");
        } finally {
            server.stop(0);
        }
    }
}
