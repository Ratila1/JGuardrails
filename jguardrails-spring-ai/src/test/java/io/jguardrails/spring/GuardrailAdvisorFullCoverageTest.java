package io.jguardrails.spring;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineBuilder;
import io.jguardrails.policy.PolicyFacts;
import io.jguardrails.policy.PolicyLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.advisor.api.AdvisedRequest;
import org.springframework.ai.chat.client.advisor.api.AdvisedResponse;
import org.springframework.ai.chat.client.advisor.api.CallAroundAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("GuardrailAdvisor full-message coverage and context hooks")
class GuardrailAdvisorFullCoverageTest {

    private static GuardrailPipeline pipeline() {
        return GuardrailPipeline.builder()
                .addInputRail(secretRail())
                .addOutputRail(outputMarkerRail())
                .blockedResponse("Blocked safely")
                .build();
    }

    private static InputRail secretRail() {
        return new InputRail() {
            @Override
            public RailResult process(String input, RailContext context) {
                if (input.contains("LEAK")) {
                    return RailResult.block(name(), "marker leak");
                }
                if (input.contains("SECRET")) {
                    return RailResult.modify(input.replace("SECRET", "[MASKED]"),
                            name(), "masked marker");
                }
                return RailResult.pass(input, name());
            }

            @Override
            public String name() {
                return "marker-rail";
            }
        };
    }

    private static OutputRail outputMarkerRail() {
        return new OutputRail() {
            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                if (output.contains("LEAK")) {
                    return RailResult.block(name(), "output leak");
                }
                if (output.contains("SECRET")) {
                    return RailResult.modify(output.replace("SECRET", "[MASKED]"),
                            name(), "masked output marker");
                }
                return RailResult.pass(output, name());
            }

            @Override
            public String name() {
                return "output-marker-rail";
            }
        };
    }

    @Test
    @DisplayName("scans and sanitizes system, history, assistant tool-call arguments and tool responses")
    void scansAndModifiesAllMessageSources() {
        GuardrailAdvisor advisor = new GuardrailAdvisor(pipeline());
        AtomicReference<AdvisedRequest> forwarded = new AtomicReference<>();
        CallAroundAdvisorChain chain = request -> {
            forwarded.set(request);
            return new AdvisedResponse(new ChatResponse(List.of(
                    new Generation(new AssistantMessage("ok")))), request.adviseContext());
        };
        AssistantMessage.ToolCall call = new AssistantMessage.ToolCall(
                "t1", "function", "lookup", "{\"q\":\"SECRET\"}");
        AssistantMessage assistant = new AssistantMessage(
                "previous SECRET answer", Map.of("k", "v"), List.of(call), List.of());
        ToolResponseMessage toolResponse = new ToolResponseMessage(List.of(
                new ToolResponseMessage.ToolResponse("t1", "lookup", "result SECRET")));
        UserMessage user = new UserMessage("current user question");
        AdvisedRequest request = AdvisedRequest.builder()
                .chatModel(mock(ChatModel.class))
                .systemText("system SECRET text")
                .userText("current user question")
                .messages(List.of(new SystemMessage("message SECRET system"), assistant,
                        toolResponse, user))
                .adviseContext(Map.of("trace", "abc"))
                .build();

        AdvisedResponse response = advisor.aroundCall(request, chain);

        assertThat(response.response().getResult().getOutput().getText()).isEqualTo("ok");
        AdvisedRequest sent = forwarded.get();
        assertThat(sent).isNotNull();
        assertThat(sent.systemText()).isEqualTo("system [MASKED] text");
        assertThat(sent.userText()).isEqualTo("current user question");
        assertThat(((SystemMessage) sent.messages().get(0)).getText())
                .isEqualTo("message [MASKED] system");
        AssistantMessage sentAssistant = (AssistantMessage) sent.messages().get(1);
        assertThat(sentAssistant.getText()).isEqualTo("previous [MASKED] answer");
        assertThat(sentAssistant.getMetadata()).containsEntry("k", "v");
        assertThat(sentAssistant.getToolCalls().get(0).arguments())
                .isEqualTo("{\"q\":\"[MASKED]\"}");
        ToolResponseMessage sentTools = (ToolResponseMessage) sent.messages().get(2);
        assertThat(sentTools.getResponses().get(0).responseData())
                .isEqualTo("result [MASKED]");
        assertThat(sent.messages().get(3)).isSameAs(user);
    }

    @Test
    @DisplayName("blocks before the model when an assistant tool-call argument is malicious")
    void blocksToolCallArgumentLeak() {
        GuardrailAdvisor advisor = new GuardrailAdvisor(pipeline());
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        CallAroundAdvisorChain chain = request -> {
            chainCalled.set(true);
            return new AdvisedResponse(new ChatResponse(List.of(
                    new Generation(new AssistantMessage("should not run")))),
                    request.adviseContext());
        };
        AssistantMessage assistant = new AssistantMessage("history",
                Map.of(), List.of(new AssistantMessage.ToolCall(
                "t1", "function", "lookup", "{\"q\":\"LEAK\"}")), List.of());
        AdvisedRequest request = AdvisedRequest.builder()
                .chatModel(mock(ChatModel.class))
                .userText("hello")
                .messages(List.of(assistant, new UserMessage("hello")))
                .build();

        AdvisedResponse response = advisor.aroundCall(request, chain);

        assertThat(chainCalled).isFalse();
        assertThat(response.response().getResult().getOutput().getText())
                .isEqualTo("Blocked safely");
    }

    @Test
    @DisplayName("output guards scan tool-call arguments returned by the model")
    void scansOutputToolCallArguments() {
        GuardrailPipeline outputPipeline = GuardrailPipeline.builder()
                .addOutputRail(outputMarkerRail())
                .blockedResponse("Output blocked")
                .build();
        GuardrailAdvisor advisor = new GuardrailAdvisor(outputPipeline);
        AssistantMessage.ToolCall call = new AssistantMessage.ToolCall(
                "c1", "function", "search", "{\"q\":\"SECRET\"}");
        AssistantMessage output = new AssistantMessage(
                "safe answer", Map.of("m", "1"), List.of(call), List.of());
        CallAroundAdvisorChain chain = request -> new AdvisedResponse(
                new ChatResponse(List.of(new Generation(output))),
                request.adviseContext());
        AdvisedRequest request = AdvisedRequest.builder()
                .chatModel(mock(ChatModel.class))
                .userText("hello")
                .messages(List.of(new UserMessage("hello")))
                .build();

        AdvisedResponse response = advisor.aroundCall(request, chain);

        AssistantMessage guarded = response.response().getResult().getOutput();
        assertThat(guarded.getText()).isEqualTo("safe answer");
        assertThat(guarded.getToolCalls().get(0).arguments()).isEqualTo("{\"q\":\"[MASKED]\"}");
        assertThat(guarded.getMetadata()).containsEntry("m", "1");
    }

    @Test
    @DisplayName("default context is derived from messages and custom context factory is honored")
    void contextDerivationAndFactoryHook() {
        var lengthPolicy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: many-messages
                    priority: 10
                    when: { fact: conversation.length, op: gte, value: 3 }
                    then: { action: REQUIRE_REVIEW, reason: conversation-too-long }
                """);
        GuardrailPipeline lengthPipeline = GuardrailPipeline.builder()
                .policy(lengthPolicy)
                .blockedResponse("Review required")
                .build();
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        CallAroundAdvisorChain chain = request -> {
            chainCalled.set(true);
            return new AdvisedResponse(new ChatResponse(List.of(
                    new Generation(new AssistantMessage("ok")))), request.adviseContext());
        };
        AdvisedRequest threeMessages = AdvisedRequest.builder()
                .chatModel(mock(ChatModel.class))
                .userText("hello")
                .messages(List.of(new SystemMessage("sys"), new UserMessage("hello"),
                        new AssistantMessage("previous")))
                .build();
        AdvisedResponse derived = new GuardrailAdvisor(lengthPipeline)
                .aroundCall(threeMessages, chain);
        assertThat(chainCalled).isFalse();
        assertThat(derived.response().getResult().getOutput().getText())
                .isEqualTo("Review required");

        var rolePolicy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: guest-review
                    priority: 10
                    when: { fact: user.role, op: eq, value: GUEST }
                    then: { action: REQUIRE_REVIEW, reason: guest-role }
                """);
        GuardrailPipeline rolePipeline = GuardrailPipeline.builder()
                .policy(rolePolicy)
                .blockedResponse("Guest review")
                .build();
        AtomicBoolean injected = new AtomicBoolean(false);
        GuardrailAdvisor withHook = new GuardrailAdvisor(rolePipeline, request -> {
            injected.set(true);
            RailContext context = RailContext.builder().correlationId("spring-corr").build();
            PolicyFacts.attach(context, PolicyFacts.builder().userRole("GUEST").build());
            return context;
        });
        AdvisedResponse hooked = withHook.aroundCall(AdvisedRequest.builder()
                .chatModel(mock(ChatModel.class))
                .userText("hello")
                .messages(List.of(new UserMessage("hello")))
                .build(), chain);
        assertThat(injected).isTrue();
        assertThat(hooked.response().getResult().getOutput().getText())
                .isEqualTo("Guest review");
    }
}
