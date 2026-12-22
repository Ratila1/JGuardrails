package io.jguardrails.spring;

import io.jguardrails.core.GuardrailException;
import org.springframework.ai.chat.client.advisor.api.AdvisedRequest;
import org.springframework.ai.chat.client.advisor.api.AdvisedResponse;
import org.springframework.ai.chat.client.advisor.api.StreamAroundAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAroundAdvisorChain;
import reactor.core.publisher.Flux;

import java.util.Objects;

/**
 * Explicit streaming guardrail refusal for Spring AI (M8).
 *
 * <p>Streaming responses cannot be fully validated before tokens reach the caller. When
 * guardrails are active this advisor fails closed before the model is called instead of silently
 * letting a stream bypass input/output protection. Use blocking calls with
 * {@link GuardrailAdvisor} or implement an application-level buffering strategy.</p>
 */
public class GuardrailStreamAroundAdvisor implements StreamAroundAdvisor {

    /** Advisor bean name. */
    public static final String NAME = "JGuardrailsStreamAdvisor";

    private final int order;

    public GuardrailStreamAroundAdvisor() {
        this(0);
    }

    public GuardrailStreamAroundAdvisor(int order) {
        this.order = order;
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public int getOrder() {
        return order;
    }

    @Override
    public Flux<AdvisedResponse> aroundStream(AdvisedRequest advisedRequest,
                                              StreamAroundAdvisorChain chain) {
        Objects.requireNonNull(advisedRequest, "advisedRequest must not be null");
        Objects.requireNonNull(chain, "chain must not be null");
        throw new GuardrailException(
                "Streaming is not supported while guardrails are active; "
                        + "use blocking ChatClient calls with GuardrailAdvisor");
    }
}
