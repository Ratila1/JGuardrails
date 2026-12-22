package io.jguardrails.langchain4j;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.StreamingResponseHandler;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

@DisplayName("GuardrailStreamingChatModelFilter")
class GuardrailStreamingChatModelFilterTest {

    @Test
    @DisplayName("streaming is refused before the delegate model is invoked")
    void streamingRefused() {
        AtomicInteger delegateCalls = new AtomicInteger();
        StreamingChatLanguageModel delegate = new StreamingChatLanguageModel() {
            @Override
            public void generate(List<ChatMessage> messages,
                                 StreamingResponseHandler<AiMessage> handler) {
                delegateCalls.incrementAndGet();
            }
        };
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();
        GuardrailStreamingChatModelFilter filter =
                new GuardrailStreamingChatModelFilter(delegate, pipeline);
        StreamingResponseHandler<AiMessage> handler = mock(StreamingResponseHandler.class);

        assertThatThrownBy(() -> filter.generate(List.of(UserMessage.from("hello")), handler))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("Streaming is not supported");
        assertThat(delegateCalls).hasValue(0);
    }
}
