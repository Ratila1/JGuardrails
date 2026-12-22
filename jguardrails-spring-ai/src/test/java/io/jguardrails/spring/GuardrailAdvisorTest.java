package io.jguardrails.spring;

import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.advisor.api.AdvisedRequest;
import org.springframework.ai.chat.client.advisor.api.AdvisedResponse;
import org.springframework.ai.chat.client.advisor.api.CallAroundAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GuardrailAdvisor")
class GuardrailAdvisorTest {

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

        AdvisedRequest request = AdvisedRequest.builder()
                .chatModel(mock(ChatModel.class))
                .userText("user question")
                .build();

        AssistantMessage originalMessage = new AssistantMessage("secret output", Map.of("source", "model"));
        ChatResponse chatResponse = new ChatResponse(List.of(new Generation(originalMessage)));
        AdvisedResponse originalResponse = AdvisedResponse.builder()
                .response(chatResponse)
                .adviseContext(Map.of("trace", "abc"))
                .build();

        CallAroundAdvisorChain chain = mock(CallAroundAdvisorChain.class);
        when(chain.nextAroundCall(any(AdvisedRequest.class))).thenReturn(originalResponse);

        AdvisedResponse result = advisor.aroundCall(request, chain);

        assertThat(result.response().getResult().getOutput().getText()).isEqualTo("masked output");
        assertThat(result.response().getResult().getOutput().getMetadata())
                .containsEntry("source", "model");
        assertThat(result.adviseContext()).containsEntry("trace", "abc");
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
        AdvisedRequest request = AdvisedRequest.builder()
                .chatModel(mock(ChatModel.class))
                .userText("question")
                .build();
        Generation first = new Generation(new AssistantMessage("first SECRET",
                Map.of("id", "1")));
        Generation second = new Generation(new AssistantMessage("second SECRET",
                Map.of("id", "2")));
        ChatResponse chatResponse = new ChatResponse(List.of(first, second));
        AdvisedResponse originalResponse = AdvisedResponse.builder()
                .response(chatResponse)
                .adviseContext(Map.of("trace", "multi"))
                .build();
        CallAroundAdvisorChain chain = mock(CallAroundAdvisorChain.class);
        when(chain.nextAroundCall(any(AdvisedRequest.class))).thenReturn(originalResponse);

        AdvisedResponse result = advisor.aroundCall(request, chain);

        assertThat(result.response().getResults()).hasSize(2);
        assertThat(result.response().getResults().get(0).getOutput().getText())
                .isEqualTo("first [MASKED]");
        assertThat(result.response().getResults().get(1).getOutput().getText())
                .isEqualTo("second [MASKED]");
        assertThat(result.response().getResults().get(0).getOutput().getMetadata())
                .containsEntry("id", "1");
        assertThat(result.response().getResults().get(1).getOutput().getMetadata())
                .containsEntry("id", "2");
        assertThat(result.adviseContext()).containsEntry("trace", "multi");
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
        AdvisedRequest request = AdvisedRequest.builder()
                .chatModel(mock(ChatModel.class))
                .userText("question")
                .build();
        ChatResponse chatResponse = new ChatResponse(List.of(
                new Generation(new AssistantMessage("clean")),
                new Generation(new AssistantMessage("FORBIDDEN"))));
        AdvisedResponse originalResponse = AdvisedResponse.builder()
                .response(chatResponse)
                .adviseContext(Map.of("trace", "block"))
                .build();
        CallAroundAdvisorChain chain = mock(CallAroundAdvisorChain.class);
        when(chain.nextAroundCall(any(AdvisedRequest.class))).thenReturn(originalResponse);

        AdvisedResponse result = advisor.aroundCall(request, chain);

        assertThat(result.response().getResult().getOutput().getText()).isEqualTo("safe fallback");
        assertThat(result.adviseContext()).containsEntry("trace", "block");
    }
}
