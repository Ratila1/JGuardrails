package io.jguardrails.spring;

import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.PiiMasker;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Spring AI JSON tool-call arguments")
class GuardrailJsonArgumentsTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static GuardrailPipeline piiPipeline() {
        return GuardrailPipeline.builder()
                .addInputRail(PiiMasker.builder().entities(PiiEntity.EMAIL).build())
                .blockedResponse("Blocked safely")
                .build();
    }

    private static ChatClientRequest request(Message... messages) {
        return ChatClientRequest.builder()
                .prompt(Prompt.builder().messages(messages).build())
                .build();
    }

    @Test
    @DisplayName("masks emails in nested JSON arrays and preserves tool-call argument types")
    void masksNestedJsonToolArguments() throws Exception {
        String arguments = "{\"recipient\":\"alice@example.com\","
                + "\"items\":[{\"email\":\"alice@example.com\"}],"
                + "\"count\":5,\"flag\":true}";
        AssistantMessage assistant = AssistantMessage.builder()
                .content("calling")
                .toolCalls(List.of(new AssistantMessage.ToolCall(
                        "call-1", "function", "send", arguments)))
                .build();
        ToolResponseMessage toolResponse = ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse(
                        "call-1", "send", "{\"ok\":true}")))
                .build();
        ChatClientRequest request = request(
                assistant, toolResponse, new UserMessage("What is the weather?"));
        AtomicReference<ChatClientRequest> forwarded = new AtomicReference<>();
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            ChatClientRequest sent = invocation.getArgument(0);
            forwarded.set(sent);
            return ChatClientResponse.builder()
                    .chatResponse(new org.springframework.ai.chat.model.ChatResponse(
                            List.of(new org.springframework.ai.chat.model.Generation(
                                    new AssistantMessage("ok")))))
                    .context(sent.context())
                    .build();
        });

        new GuardrailAdvisor(piiPipeline()).adviseCall(request, chain);

        AssistantMessage sentAssistant = (AssistantMessage)
                forwarded.get().prompt().getInstructions().get(0);
        String sentArguments = sentAssistant.getToolCalls().get(0).arguments();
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
        AssistantMessage assistant = AssistantMessage.builder()
                .content("calling")
                .toolCalls(List.of(new AssistantMessage.ToolCall(
                        "call-1", "function", "send", "{not-json")))
                .build();
        ChatClientRequest request = request(
                new UserMessage("current"), assistant);
        CallAdvisorChain chain = mock(CallAdvisorChain.class);

        ChatClientResponse result = new GuardrailAdvisor(piiPipeline())
                .adviseCall(request, chain);

        assertThat(result.chatResponse().getResult().getOutput().getText())
                .isEqualTo("Blocked safely");
        assertThat(result.chatResponse().getResult().getOutput().getMetadata())
                .containsEntry("jguardrails.blocked", true);
        verifyNoInteractions(chain);
    }
}
