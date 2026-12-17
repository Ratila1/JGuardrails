package io.jguardrails.llm;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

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
                    .contains("\"max_tokens\":123");
        } finally {
            server.stop(0);
        }
    }
}
