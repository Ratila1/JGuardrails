package io.jguardrails.spring;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.policy.PolicyFacts;
import io.jguardrails.policy.PolicyLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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

    private static ChatClientRequest request(List<Message> messages, Map<String, Object> context) {
        return ChatClientRequest.builder()
                .prompt(Prompt.builder().messages(messages).build())
                .context(context)
                .build();
    }

    private static ChatClientResponse response(ChatResponse chatResponse, Map<String, Object> context) {
        return ChatClientResponse.builder().chatResponse(chatResponse).context(context).build();
    }

    @Test
    @DisplayName("scans and sanitizes system, history, assistant tool-call arguments and tool responses")
    void scansAndModifiesAllMessageSources() {
        GuardrailAdvisor advisor = new GuardrailAdvisor(pipeline(), true);
        AtomicReference<ChatClientRequest> forwarded = new AtomicReference<>();
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            ChatClientRequest request = invocation.getArgument(0);
            forwarded.set(request);
            return response(new ChatResponse(List.of(
                    new Generation(new AssistantMessage("ok")))), request.context());
        });
        AssistantMessage.ToolCall call = new AssistantMessage.ToolCall(
                "t1", "function", "lookup", "{\"q\":\"SECRET\"}");
        AssistantMessage assistant = AssistantMessage.builder()
                .content("previous SECRET answer")
                .properties(Map.of("k", "v"))
                .toolCalls(List.of(call))
                .build();
        ToolResponseMessage toolResponse = ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse(
                        "t1", "lookup", "result SECRET")))
                .build();
        UserMessage user = new UserMessage("current user question");
        ChatClientRequest request = request(List.of(
                new SystemMessage("message SECRET system"), assistant, toolResponse, user),
                Map.of("trace", "abc"));

        ChatClientResponse response = advisor.adviseCall(request, chain);

        assertThat(response.chatResponse().getResult().getOutput().getText()).isEqualTo("ok");
        ChatClientRequest sent = forwarded.get();
        assertThat(sent).isNotNull();
        List<Message> sentMessages = sent.prompt().getInstructions();
        assertThat(((SystemMessage) sentMessages.get(0)).getText())
                .isEqualTo("message [MASKED] system");
        AssistantMessage sentAssistant = (AssistantMessage) sentMessages.get(1);
        assertThat(sentAssistant.getText()).isEqualTo("previous [MASKED] answer");
        assertThat(sentAssistant.getMetadata()).containsEntry("k", "v");
        assertThat(sentAssistant.getToolCalls().get(0).arguments())
                .isEqualTo("{\"q\":\"[MASKED]\"}");
        ToolResponseMessage sentTools = (ToolResponseMessage) sentMessages.get(2);
        assertThat(sentTools.getResponses().get(0).responseData())
                .isEqualTo("result [MASKED]");
        assertThat(sentMessages.get(3)).isSameAs(user);
    }

    @Test
    @DisplayName("blocks before the model when a current-turn assistant tool-call argument is malicious")
    void blocksToolCallArgumentLeak() {
        GuardrailAdvisor advisor = new GuardrailAdvisor(pipeline());
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            chainCalled.set(true);
            ChatClientRequest request = invocation.getArgument(0);
            return response(new ChatResponse(List.of(
                    new Generation(new AssistantMessage("should not run")))), request.context());
        });
        AssistantMessage assistant = AssistantMessage.builder()
                .content("current turn")
                .toolCalls(List.of(new AssistantMessage.ToolCall(
                        "t1", "function", "lookup", "{\"q\":\"LEAK\"}")))
                .build();
        ChatClientRequest request = request(
                List.of(new UserMessage("hello"), assistant), Map.of());

        ChatClientResponse response = advisor.adviseCall(request, chain);

        assertThat(chainCalled).isFalse();
        assertThat(response.chatResponse().getResult().getOutput().getText())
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
        AssistantMessage output = AssistantMessage.builder()
                .content("safe answer")
                .properties(Map.of("m", "1"))
                .toolCalls(List.of(call))
                .build();
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            ChatClientRequest request = invocation.getArgument(0);
            return response(new ChatResponse(List.of(new Generation(output))), request.context());
        });
        ChatClientRequest request = request(List.of(new UserMessage("hello")), Map.of());

        ChatClientResponse response = advisor.adviseCall(request, chain);

        AssistantMessage guarded = response.chatResponse().getResult().getOutput();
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
        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(any(ChatClientRequest.class))).thenAnswer(invocation -> {
            chainCalled.set(true);
            ChatClientRequest request = invocation.getArgument(0);
            return response(new ChatResponse(List.of(
                    new Generation(new AssistantMessage("ok")))), request.context());
        });
        ChatClientRequest threeMessages = request(List.of(
                new SystemMessage("sys"), new UserMessage("hello"),
                new AssistantMessage("previous")), Map.of());
        ChatClientResponse derived = new GuardrailAdvisor(lengthPipeline)
                .adviseCall(threeMessages, chain);
        assertThat(chainCalled).isFalse();
        assertThat(derived.chatResponse().getResult().getOutput().getText())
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
        ChatClientResponse hooked = withHook.adviseCall(
                request(List.of(new UserMessage("hello")), Map.of()), chain);
        assertThat(injected).isTrue();
        assertThat(hooked.chatResponse().getResult().getOutput().getText())
                .isEqualTo("Guest review");
    }
}
