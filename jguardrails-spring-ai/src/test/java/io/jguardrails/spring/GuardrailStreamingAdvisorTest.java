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
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("GuardrailStreamAroundAdvisor buffered streaming")
class GuardrailStreamingAdvisorTest {

    private static ChatClientRequest request() {
        return ChatClientRequest.builder()
                .prompt(Prompt.builder().messages(new UserMessage("hello")).build())
                .context(Map.of("trace", "stream"))
                .build();
    }

    private static ChatClientResponse chunk(String text) {
        return ChatClientResponse.builder()
                .chatResponse(new ChatResponse(List.of(
                        new Generation(new AssistantMessage(text)))))
                .context(Map.of("trace", "stream"))
                .build();
    }

    private static ChatClientResponse chunk(String text, ChatResponseMetadata metadata,
                                            ChatGenerationMetadata generationMetadata) {
        return ChatClientResponse.builder()
                .chatResponse(new ChatResponse(
                        List.of(new Generation(new AssistantMessage(text), generationMetadata)),
                        metadata))
                .context(Map.of("trace", "stream"))
                .build();
    }

    private static OutputRail emailMasker() {
        return new OutputRail() {
            @Override
            public String name() {
                return "email-masker";
            }

            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                String masked = output.replaceAll("[\\w.]+@[\\w.]+", "[EMAIL REDACTED]");
                return masked.equals(output)
                        ? RailResult.pass(output, name())
                        : RailResult.modify(masked, name(), "masked");
            }
        };
    }

    private static OutputRail blocker() {
        return new OutputRail() {
            @Override
            public String name() {
                return "blocker";
            }

            @Override
            public RailResult process(String output, String originalInput, RailContext context) {
                return output.contains("FORBIDDEN")
                        ? RailResult.block(name(), "toxic", 1.0)
                        : RailResult.pass(output, name());
            }
        };
    }

    @Test
    @DisplayName("buffers chunks, masks PII split between chunks, and emits one guarded response")
    void bufferedStreamMasksSplitPii() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addOutputRail(emailMasker())
                .blockedResponse("blocked safely")
                .build();
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor(pipeline);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(any(ChatClientRequest.class))).thenReturn(
                Flux.just(chunk("Contact ali"), chunk("ce@example.com now")));

        List<ChatClientResponse> responses = advisor.adviseStream(request(), chain)
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).chatResponse().getResult().getOutput().getText())
                .isEqualTo("Contact [EMAIL REDACTED] now")
                .doesNotContain("alice@example.com");
    }

    @Test
    @DisplayName("a blocked stream never emits raw chunks and returns one safe response")
    void blockedStreamDoesNotEmitPartialToxicity() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addOutputRail(blocker())
                .blockedResponse("blocked safely")
                .build();
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor(pipeline);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(any(ChatClientRequest.class))).thenReturn(
                Flux.just(chunk("FORBID"), chunk("DEN")));

        List<ChatClientResponse> responses = advisor.adviseStream(request(), chain)
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).chatResponse().getResult().getOutput().getText())
                .isEqualTo("blocked safely")
                .doesNotContain("FORBIDDEN");
    }

    @Test
    @DisplayName("provider errors propagate to the subscriber")
    void providerErrorPropagates() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor(pipeline);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(any(ChatClientRequest.class)))
                .thenReturn(Flux.error(new IllegalStateException("provider down")));

        assertThatThrownBy(() -> advisor.adviseStream(request(), chain)
                .collectList()
                .block(Duration.ofSeconds(5)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("provider down");
    }

    @Test
    @DisplayName("buffer limit stops the stream with a safe response")
    void bufferLimitStopsWithSafeResponse() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .blockedResponse("blocked safely")
                .build();
        GuardrailStreamAroundAdvisor advisor =
                new GuardrailStreamAroundAdvisor(pipeline, 0, "buffered", 10);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(any(ChatClientRequest.class)))
                .thenReturn(Flux.just(chunk("012345"), chunk("67890")));

        List<ChatClientResponse> responses = advisor.adviseStream(request(), chain)
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).chatResponse().getResult().getOutput().getText())
                .isEqualTo("blocked safely")
                .doesNotContain("01234567890");
    }

    @Test
    @DisplayName("aggregation preserves usage metadata and finish reason")
    void aggregationPreservesMetadata() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();
        GuardrailStreamAroundAdvisor advisor = new GuardrailStreamAroundAdvisor(pipeline);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);
        ChatResponseMetadata metadata = ChatResponseMetadata.builder()
                .id("response-id")
                .model("test-model")
                .usage(new DefaultUsage(3, 4, 7))
                .build();
        ChatGenerationMetadata generationMetadata =
                ChatGenerationMetadata.builder().finishReason("STOP").build();
        when(chain.nextStream(any(ChatClientRequest.class))).thenReturn(
                Flux.just(chunk("hel", metadata, generationMetadata),
                        chunk("lo", metadata, generationMetadata)));

        List<ChatClientResponse> responses = advisor.adviseStream(request(), chain)
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(responses).hasSize(1);
        ChatResponse response = responses.get(0).chatResponse();
        assertThat(response.getResult().getOutput().getText()).isEqualTo("hello");
        assertThat(response.getMetadata().getId()).isEqualTo("response-id");
        assertThat(response.getMetadata().getModel()).isEqualTo("test-model");
        assertThat(response.getMetadata().getUsage().getPromptTokens()).isEqualTo(3);
        assertThat(response.getMetadata().getUsage().getCompletionTokens()).isEqualTo(4);
        assertThat(response.getMetadata().getUsage().getTotalTokens()).isEqualTo(7);
        assertThat(response.getResult().getMetadata().getFinishReason()).isEqualTo("STOP");
    }

    @Test
    @DisplayName("reject mode keeps refusing before the chain is called")
    void rejectModeRefusesBeforeChain() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();
        GuardrailStreamAroundAdvisor advisor =
                new GuardrailStreamAroundAdvisor(pipeline, 0, "reject", 100_000);
        StreamAdvisorChain chain = mock(StreamAdvisorChain.class);

        assertThatThrownBy(() -> advisor.adviseStream(request(), chain))
                .isInstanceOf(GuardrailException.class)
                .hasMessageContaining("Streaming is not supported");
        verifyNoInteractions(chain);
    }
}
