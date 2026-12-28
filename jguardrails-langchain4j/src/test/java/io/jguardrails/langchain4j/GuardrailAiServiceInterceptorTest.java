package io.jguardrails.langchain4j;

import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.ReversiblePiiMasker;
import io.jguardrails.pipeline.GuardrailPipeline;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GuardrailAiServiceInterceptor")
class GuardrailAiServiceInterceptorTest {

    @Test
    @DisplayName("intercept(input, context, invoker) uses the supplied context for masking")
    void interceptWithExplicitContextUsesProvidedContext() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(ReversiblePiiMasker.builder()
                        .entities(PiiEntity.EMAIL)
                        .build())
                .blockedResponse("Blocked safely")
                .build();
        GuardrailAiServiceInterceptor interceptor =
                new GuardrailAiServiceInterceptor(pipeline,
                        input -> RailContext.empty());
        RailContext context = RailContext.builder()
                .sessionId("session-1")
                .userId("user-1")
                .build();
        AtomicReference<String> seenByInvoker = new AtomicReference<>();

        String response = interceptor.intercept(
                "Contact alice@example.com", context,
                input -> {
                    seenByInvoker.set(input);
                    return "ok";
                });

        assertThat(response).isEqualTo("ok");
        assertThat(seenByInvoker.get())
                .contains("<EMAIL_1>")
                .doesNotContain("alice@example.com");
    }

    @Test
    @DisplayName("intercept(input, context, invoker) blocks without invoking when context lacks sessionId")
    void interceptWithExplicitContextBlocksWhenRequiredContextIsMissing() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(ReversiblePiiMasker.builder()
                        .entities(PiiEntity.EMAIL)
                        .build())
                .blockedResponse("Blocked safely")
                .build();
        GuardrailAiServiceInterceptor interceptor = new GuardrailAiServiceInterceptor(pipeline);
        AtomicBoolean invoked = new AtomicBoolean(false);

        String response = interceptor.intercept(
                "Contact alice@example.com", RailContext.empty(),
                input -> {
                    invoked.set(true);
                    return "never";
                });

        assertThat(response).isEqualTo("Blocked safely");
        assertThat(invoked).isFalse();
    }
}
