package io.jguardrails.langchain4j;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static io.jguardrails.langchain4j.LangchainTestSupport.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

@DisplayName("GuardrailStreamingChatModelFilter")
class GuardrailStreamingChatModelFilterTest {

    @Test
    @DisplayName("streaming is refused before the delegate model is invoked")
    void streamingRefused() {
        AtomicInteger delegateCalls = new AtomicInteger();
        StreamingChatModel delegate = new StreamingChatModel() {
            @Override
            public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
                delegateCalls.incrementAndGet();
            }
        };
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();
        GuardrailStreamingChatModelFilter filter =
                new GuardrailStreamingChatModelFilter(delegate, pipeline);
        StreamingChatResponseHandler handler = mock(StreamingChatResponseHandler.class);

        assertThatThrownBy(() -> filter.chat(request(UserMessage.from("hello")), handler))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("Streaming is not supported");
        assertThat(delegateCalls).hasValue(0);
        verifyNoInteractions(handler);
    }
}
