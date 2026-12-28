package io.jguardrails.langchain4j;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.PiiMasker;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static io.jguardrails.langchain4j.LangchainTestSupport.model;
import static io.jguardrails.langchain4j.LangchainTestSupport.request;
import static io.jguardrails.langchain4j.LangchainTestSupport.response;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("LangChain4j JSON tool-call arguments")
class GuardrailJsonArgumentsTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static GuardrailPipeline piiPipeline() {
        return GuardrailPipeline.builder()
                .addInputRail(PiiMasker.builder().entities(PiiEntity.EMAIL).build())
                .blockedResponse("Blocked safely")
                .build();
    }

    private static ToolExecutionRequest toolCall(String arguments) {
        return ToolExecutionRequest.builder()
                .id("call-1")
                .name("send")
                .arguments(arguments)
                .build();
    }

    @Test
    @DisplayName("masks emails in nested JSON arrays and preserves tool-call argument types")
    void masksNestedJsonToolArguments() throws Exception {
        String arguments = "{\"recipient\":\"alice@example.com\","
                + "\"items\":[{\"email\":\"alice@example.com\"}],"
                + "\"count\":5,\"flag\":true}";
        AtomicReference<List<ChatMessage>> forwarded = new AtomicReference<>();
        ChatModel delegate = model(messages -> {
            forwarded.set(messages);
            return response(AiMessage.from("ok"));
        });
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(delegate, piiPipeline());

        ChatResponse result = filter.chat(request(
                new AiMessage("calling", List.of(toolCall(arguments))),
                new ToolExecutionResultMessage("call-1", "send", "{\"ok\":true}"),
                UserMessage.from("What is the weather?")));

        assertThat(result.aiMessage().text()).isEqualTo("ok");
        AiMessage sentAssistant = (AiMessage) forwarded.get().get(0);
        String sentArguments = sentAssistant.toolExecutionRequests().get(0).arguments();
        JsonNode parsed = JSON.readTree(sentArguments);
        assertThat(parsed.get("recipient").asString()).isEqualTo("[EMAIL REDACTED]");
        assertThat(parsed.get("items").get(0).get("email").asString())
                .isEqualTo("[EMAIL REDACTED]");
        assertThat(parsed.get("count").isNumber()).isTrue();
        assertThat(parsed.get("count").asInt()).isEqualTo(5);
        assertThat(parsed.get("flag").isBoolean()).isTrue();
        assertThat(sentArguments).doesNotContain("alice@example.com");
    }

    @Test
    @DisplayName("invalid JSON in current-turn tool arguments blocks before the model")
    void invalidJsonToolArgumentsBlock() {
        AtomicBoolean delegateCalled = new AtomicBoolean(false);
        ChatModel delegate = model(messages -> {
            delegateCalled.set(true);
            return response(AiMessage.from("never"));
        });
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(delegate, piiPipeline());

        ChatResponse result = filter.chat(request(
                UserMessage.from("current"),
                new AiMessage("calling", List.of(toolCall("{not-json")))));

        assertThat(delegateCalled).isFalse();
        assertThat(result.aiMessage().text()).isEqualTo("Blocked safely");
        assertThat(result.finishReason()).isEqualTo(dev.langchain4j.model.output.FinishReason.CONTENT_FILTER);
    }
}
