package io.jguardrails.context;

import io.jguardrails.core.RailContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ConversationContext (M6)")
class ConversationContextTest {

    @Test
    @DisplayName("applies deterministic limits, truncation and windowing")
    void limitsAndWindowAreBounded() {
        ConversationContextLimits limits = new ConversationContextLimits(2, 5, 1, 6, 1, 1, 4);
        ConversationContext context = ConversationContext.builder()
                .limits(limits)
                .message(message("m1", MessageRole.USER, "1234567890"))
                .message(message("m2", MessageRole.ASSISTANT, "abcdefghij"))
                .message(message("m3", MessageRole.USER, "klmnopqrst"))
                .document(new ContextDocument("d1", "faq", "12345678", TrustLevel.TRUSTED,
                        "kb", Instant.EPOCH))
                .document(new ContextDocument("d2", "example", "abcdefghi", TrustLevel.UNTRUSTED,
                        "kb", Instant.EPOCH))
                .toolCall(new ToolCall("c1", "search", "{}", TrustLevel.UNTRUSTED, "tool",
                        Instant.EPOCH))
                .toolCall(new ToolCall("c2", "read", "{\"q\":1}", TrustLevel.UNTRUSTED, "tool",
                        Instant.EPOCH))
                .toolResult(new ToolResult("r1", "c1", "first", TrustLevel.UNTRUSTED, "tool",
                        Instant.EPOCH))
                .toolResult(new ToolResult("r2", "c2", "second", TrustLevel.UNTRUSTED, "tool",
                        Instant.EPOCH))
                .summary("123456")
                .summary("abcdef")
                .build();

        assertThat(context.messageCount()).isEqualTo(2);
        assertThat(context.messages()).extracting(ConversationMessage::id)
                .containsExactly("m2", "m3");
        assertThat(context.messages()).extracting(ConversationMessage::content)
                .containsExactly("abcde", "klmno");
        assertThat(context.documents()).hasSize(1);
        assertThat(context.documents().get(0).id()).isEqualTo("d2");
        assertThat(context.documents().get(0).content()).isEqualTo("abcdef");
        assertThat(context.toolCalls()).extracting(ToolCall::id).containsExactly("c2");
        assertThat(context.toolResults()).extracting(ToolResult::id).containsExactly("r2");
        assertThat(context.summaries()).containsExactly("abcd");
        assertThat(context.latestTurnRole()).contains("user");
        assertThat(context.latestDocumentType()).contains("example");
        assertThat(context.latestUserMessage()).isPresent();
        assertThat(context.latestAssistantMessage()).isPresent();
        assertThat(context.latestAssistantMessage().orElseThrow().id()).isEqualTo("m2");

        ConversationContext windowed = context.withWindow(1);
        assertThat(windowed.messages()).extracting(ConversationMessage::id)
                .containsExactly("m3");
        assertThat(windowed.limits().maxMessages()).isEqualTo(1);
        assertThat(windowed.latestDocumentType()).contains("example");
    }

    @Test
    @DisplayName("is immutable and RailContext derives legacy history when needed")
    void immutableAndRailContextIntegration() {
        ConversationContext context = ConversationContext.builder()
                .message(message("m1", MessageRole.USER, "hello"))
                .message(message("m2", MessageRole.ASSISTANT, "hi"))
                .build();

        assertThatThrownBy(() -> context.messages().add(
                message("m3", MessageRole.USER, "x"))).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> context.documents().add(
                new ContextDocument("d", "faq", "x", TrustLevel.TRUSTED, "kb", null)))
                .isInstanceOf(UnsupportedOperationException.class);

        RailContext railContext = RailContext.builder()
                .conversationContext(context)
                .build();
        assertThat(railContext.getConversationContext()).containsSame(context);
        assertThat(railContext.getConversationHistory()).containsExactly("hello", "hi");

        RailContext legacy = RailContext.builder().addHistory("legacy").build();
        assertThat(legacy.getConversationContext()).isEmpty();
        assertThat(legacy.getConversationHistory()).containsExactly("legacy");
    }

    @Test
    @DisplayName("rejects invalid trust/role metadata at construction")
    void validatesFields() {
        assertThatThrownBy(() -> new ConversationMessage(" ", MessageRole.USER, "x",
                TrustLevel.UNTRUSTED, "chat", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ContextDocument("d1", " ", "x",
                TrustLevel.TRUSTED, "kb", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConversationContextLimits(0, 1, 1, 1, 1, 1, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static ConversationMessage message(String id, MessageRole role, String content) {
        return new ConversationMessage(id, role, content, TrustLevel.UNTRUSTED, "chat",
                Instant.EPOCH);
    }
}
