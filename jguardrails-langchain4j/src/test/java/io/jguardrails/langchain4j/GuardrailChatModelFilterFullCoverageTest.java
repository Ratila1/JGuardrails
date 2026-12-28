package io.jguardrails.langchain4j;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.policy.PolicyFacts;
import io.jguardrails.policy.PolicyLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static io.jguardrails.langchain4j.LangchainTestSupport.model;
import static io.jguardrails.langchain4j.LangchainTestSupport.request;
import static io.jguardrails.langchain4j.LangchainTestSupport.response;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GuardrailChatModelFilter full-message coverage and context hooks")
class GuardrailChatModelFilterFullCoverageTest {

    private static InputRail markerInput() {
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
                return "marker-input";
            }
        };
    }

    private static OutputRail markerOutput() {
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
                return "marker-output";
            }
        };
    }

    private static ToolExecutionRequest toolCall(String id, String name, String args) {
        return ToolExecutionRequest.builder().id(id).name(name).arguments(args).build();
    }

    @Test
    @DisplayName("scans and modifies system, user history, assistant/tool calls and tool results")
    void scansAndModifiesAllMessageTypes() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(markerInput())
                .addOutputRail(markerOutput())
                .blockedResponse("Blocked safely")
                .build();
        AtomicReference<List<ChatMessage>> forwarded = new AtomicReference<>();
        ChatModel delegate = model(messages -> {
            forwarded.set(messages);
            return response(AiMessage.from("ok"));
        });
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(delegate, pipeline, true);
        List<ChatMessage> input = List.of(
                SystemMessage.from("system SECRET"),
                UserMessage.from("earlier user SECRET"),
                new AiMessage("assistant SECRET",
                        List.of(toolCall("t1", "lookup", "{\"q\":\"SECRET\"}"))),
                new ToolExecutionResultMessage("t1", "lookup", "result SECRET"),
                UserMessage.from("current SECRET question"));

        ChatResponse result = filter.chat(request(input));

        assertThat(result.aiMessage().text()).isEqualTo("ok");
        List<ChatMessage> sent = forwarded.get();
        assertThat(sent).hasSize(5);
        assertThat(((SystemMessage) sent.get(0)).text()).isEqualTo("system [MASKED]");
        assertThat(((UserMessage) sent.get(1)).singleText()).isEqualTo("earlier user [MASKED]");
        AiMessage sentAssistant = (AiMessage) sent.get(2);
        assertThat(sentAssistant.text()).isEqualTo("assistant [MASKED]");
        assertThat(sentAssistant.toolExecutionRequests().get(0).arguments())
                .isEqualTo("{\"q\":\"[MASKED]\"}");
        assertThat(((ToolExecutionResultMessage) sent.get(3)).text())
                .isEqualTo("result [MASKED]");
        assertThat(((UserMessage) sent.get(4)).singleText()).isEqualTo("current [MASKED] question");
    }

    @Test
    @DisplayName("blocks before model invocation when a current-turn tool result or tool-call argument leaks")
    void blocksToolCallAndToolResult() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(markerInput())
                .blockedResponse("Blocked safely")
                .build();
        AtomicBoolean called = new AtomicBoolean(false);
        ChatModel delegate = model(messages -> {
            called.set(true);
            return response(AiMessage.from("never"));
        });
        GuardrailChatModelFilter filter = new GuardrailChatModelFilter(delegate, pipeline);

        ChatResponse toolResultBlocked = filter.chat(request(
                UserMessage.from("hello"),
                new ToolExecutionResultMessage("t1", "lookup", "LEAK")));
        assertThat(called).isFalse();
        assertThat(toolResultBlocked.aiMessage().text()).isEqualTo("Blocked safely");

        ChatResponse toolCallBlocked = filter.chat(request(
                UserMessage.from("hello"),
                new AiMessage("current", List.of(toolCall("t2", "lookup", "{\"q\":\"LEAK\"}")))));
        assertThat(called).isFalse();
        assertThat(toolCallBlocked.aiMessage().text()).isEqualTo("Blocked safely");
    }

    @Test
    @DisplayName("derives structured context length and honors a custom context factory")
    void structuredContextAndContextFactory() {
        var lengthPolicy = PolicyLoader.loadFromString("""
                version: 1
                rules:
                  - id: history-review
                    priority: 10
                    when: { fact: conversation.length, op: gte, value: 2 }
                    then: { action: REQUIRE_REVIEW, reason: history-too-long }
                """);
        GuardrailPipeline lengthPipeline = GuardrailPipeline.builder()
                .policy(lengthPolicy)
                .blockedResponse("History review")
                .build();
        AtomicBoolean called = new AtomicBoolean(false);
        ChatModel delegate = model(messages -> {
            called.set(true);
            return response(AiMessage.from("ok"));
        });
        ChatResponse derived = new GuardrailChatModelFilter(delegate, lengthPipeline)
                .chat(request(new SystemMessage("sys"), UserMessage.from("hello")));
        assertThat(called).isFalse();
        assertThat(derived.aiMessage().text()).isEqualTo("History review");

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
                .blockedResponse("Role review")
                .build();
        AtomicBoolean factoryCalled = new AtomicBoolean(false);
        GuardrailChatModelFilter withHook = new GuardrailChatModelFilter(delegate, rolePipeline,
                messages -> {
                    factoryCalled.set(true);
                    RailContext context = RailContext.builder().correlationId("lc4j-corr").build();
                    PolicyFacts.attach(context, PolicyFacts.builder().userRole("GUEST").build());
                    return context;
                });
        ChatResponse hooked = withHook.chat(request(UserMessage.from("hello")));
        assertThat(factoryCalled).isTrue();
        assertThat(called).isFalse();
        assertThat(hooked.aiMessage().text()).isEqualTo("Role review");
    }

    @Test
    @DisplayName("output guardrails scan response text and tool-call arguments")
    void scansOutputToolCallArguments() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addOutputRail(markerOutput())
                .blockedResponse("Output blocked")
                .build();
        ChatModel delegate = model(messages -> response(new AiMessage("safe answer",
                List.of(toolCall("c1", "search", "{\"q\":\"SECRET\"}")))));
        ChatResponse result = new GuardrailChatModelFilter(delegate, pipeline)
                .chat(request(UserMessage.from("hello")));

        assertThat(result.aiMessage().text()).isEqualTo("safe answer");
        assertThat(result.aiMessage().toolExecutionRequests().get(0).arguments())
                .isEqualTo("{\"q\":\"[MASKED]\"}");
    }
}
