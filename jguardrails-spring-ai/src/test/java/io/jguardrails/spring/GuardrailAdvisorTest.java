package io.jguardrails.spring;

import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("GuardrailAdvisor")
class GuardrailAdvisorTest {

    private static ChatClientRequest request(String userText, Map<String, Object> context) {
        return ChatClientRequest.builder()
                .prompt(Prompt.builder().messages(new UserMessage(userText)).build())
                .context(context)
                .build();
    }

    private static ChatClientResponse response(ChatResponse chatResponse, Map<String, Object> context) {
        return ChatClientResponse.builder().chatResponse(chatResponse).context(context).build();
    }

    @Test
    @DisplayName("output MODIFY is applied to the returned response")
    void outputModify_isApplied() {
        OutputRail modifier = new OutputRail() {
            @Override
            public String name() {
                return "test-modifier";
            }

            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                return RailResult.modify("masked output", name(), "test modification");
            }
        };

        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addOutputRail(modifier)
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(pipeline);

        ChatClientRequest request = request("user question", Map.of("trace", "abc"));
        AssistantMessage originalMessage = AssistantMessage.builder()
                .content("secret output").properties(Map.of("source", "model")).build();
        ChatResponse chatResponse = new ChatResponse(List.of(new Generation(originalMessage)));
        ChatClientResponse originalResponse = response(chatResponse, Map.of("trace", "abc"));

        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenReturn(originalResponse);

        ChatClientResponse result = advisor.adviseCall(request, chain);

        assertThat(result.chatResponse().getResult().getOutput().getText()).isEqualTo("masked output");
        assertThat(result.chatResponse().getResult().getOutput().getMetadata())
                .containsEntry("source", "model");
        assertThat(result.context()).containsEntry("trace", "abc");
    }

    @Test
    @DisplayName("output MODIFY is applied to every generation and preserves metadata")
    void outputModifyAppliesToAllGenerations() {
        OutputRail modifier = new OutputRail() {
            @Override
            public String name() {
                return "test-masker";
            }

            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                if (output.contains("SECRET")) {
                    return RailResult.modify(output.replace("SECRET", "[MASKED]"),
                            name(), "masked");
                }
                return RailResult.pass(output, name());
            }
        };
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addOutputRail(modifier)
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(pipeline);
        ChatClientRequest request = request("question", Map.of("trace", "multi"));
        Generation first = new Generation(AssistantMessage.builder()
                .content("first SECRET").properties(Map.of("id", "1")).build());
        Generation second = new Generation(AssistantMessage.builder()
                .content("second SECRET").properties(Map.of("id", "2")).build());
        ChatResponse chatResponse = new ChatResponse(List.of(first, second));
        ChatClientResponse originalResponse = response(chatResponse, Map.of("trace", "multi"));
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenReturn(originalResponse);

        ChatClientResponse result = advisor.adviseCall(request, chain);

        assertThat(result.chatResponse().getResults()).hasSize(2);
        assertThat(result.chatResponse().getResults().get(0).getOutput().getText())
                .isEqualTo("first [MASKED]");
        assertThat(result.chatResponse().getResults().get(1).getOutput().getText())
                .isEqualTo("second [MASKED]");
        assertThat(result.chatResponse().getResults().get(0).getOutput().getMetadata())
                .containsEntry("id", "1");
        assertThat(result.chatResponse().getResults().get(1).getOutput().getMetadata())
                .containsEntry("id", "2");
        assertThat(result.context()).containsEntry("trace", "multi");
    }

    @Test
    @DisplayName("output STOP in any generation blocks the whole response")
    void outputBlockInLaterGenerationBlocks() {
        OutputRail blocker = new OutputRail() {
            @Override
            public String name() {
                return "test-blocker";
            }

            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                if (output.contains("FORBIDDEN")) {
                    return RailResult.block(name(), "forbidden output");
                }
                return RailResult.pass(output, name());
            }
        };
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addOutputRail(blocker)
                .blockedResponse("safe fallback")
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(pipeline);
        ChatClientRequest request = request("question", Map.of("trace", "block"));
        ChatResponse chatResponse = new ChatResponse(List.of(
                new Generation(new AssistantMessage("clean")),
                new Generation(new AssistantMessage("FORBIDDEN"))));
        ChatClientResponse originalResponse = response(chatResponse, Map.of("trace", "block"));
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenReturn(originalResponse);

        ChatClientResponse result = advisor.adviseCall(request, chain);

        assertThat(result.chatResponse().getResult().getOutput().getText()).isEqualTo("safe fallback");
        assertThat(result.context()).containsEntry("trace", "block");
    }

    @Test
    @DisplayName("streaming is refused synchronously before the chain or any cancellation/timeout")
    void streamingRefusedBeforeChain() {
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor();
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        ChatClientRequest request = request("hello", Map.of());

        assertThatThrownBy(() -> advisor.adviseStream(request, chain))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("Streaming is not supported");
        verifyNoInteractions(chain);
    }
}
