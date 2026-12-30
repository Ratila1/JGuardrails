package io.jguardrails.langchain4j;

import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.MessageRole;
import io.jguardrails.context.TrustLevel;
import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.ReversiblePiiAdapterSupport;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Helper for manually wrapping LangChain4j AiServices calls with guardrail protection.
 *
 * <p>LangChain4j AiServices do not natively support interceptors, so this helper
 * wraps the invoke pattern manually.</p>
 *
 * <p>Usage:</p>
 * <pre>{@code
 * GuardrailAiServiceInterceptor interceptor = new GuardrailAiServiceInterceptor(pipeline);
 *
 * // Instead of: String response = aiService.chat(userInput);
 * // Use:
 * String response = interceptor.intercept(userInput, processedInput -> aiService.chat(processedInput));
 * }</pre>
 */
public class GuardrailAiServiceInterceptor {

    private static final Logger log = LoggerFactory.getLogger(GuardrailAiServiceInterceptor.class);

    private final GuardrailPipeline pipeline;
    private final Function<String, RailContext> contextFactory;
    private final ReversiblePiiAdapterSupport piiReidentifier;

    /**
     * Creates an interceptor backed by the given pipeline. A structured conversation context
     * containing the current user turn is derived for each invocation.
     *
     * @param pipeline the guardrail pipeline
     */
    public GuardrailAiServiceInterceptor(GuardrailPipeline pipeline) {
        this(pipeline, null);
    }

    /**
     * Creates an interceptor with an application-supplied context factory.
     *
     * @param pipeline       the guardrail pipeline
     * @param contextFactory factory receiving the raw user input; must return a non-null context
     */
    public GuardrailAiServiceInterceptor(GuardrailPipeline pipeline,
                                         Function<String, RailContext> contextFactory) {
        this(pipeline, contextFactory, Set.of());
    }

    /**
     * Creates an interceptor with a context factory and an explicit allow-list of entity types
     * that may be restored in the response after output rails.
     */
    public GuardrailAiServiceInterceptor(GuardrailPipeline pipeline,
                                         Function<String, RailContext> contextFactory,
                                         Set<PiiEntity> reidentifyEntities) {
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.contextFactory = contextFactory;
        this.piiReidentifier = new ReversiblePiiAdapterSupport(
                this.pipeline, reidentifyEntities);
    }

    /**
     * Intercepts a call to an AiService method, applying input and output guardrails.
     *
     * @param userInput the raw user input
     * @param aiInvoker function that calls the AI service and returns its response
     * @return the guardrail-processed response
     */
    public String intercept(String userInput, Function<String, String> aiInvoker) {
        Objects.requireNonNull(userInput, "userInput must not be null");
        Objects.requireNonNull(aiInvoker, "aiInvoker must not be null");

        return intercept(userInput, createContext(userInput), aiInvoker);
    }

    /**
     * Intercepts a call to an AiService method using an explicit application-supplied
     * {@link RailContext}.
     *
     * <p>Use this overload when the application already knows the trusted session, user and
     * tenant identifiers (for example for reversible PII masking). The supplied context is used
     * unchanged for both the input and output phases.</p>
     *
     * @param userInput the raw user input
     * @param context   explicit execution context with trusted identifiers
     * @param aiInvoker function that calls the AI service and returns its response
     * @return the guardrail-processed response
     */
    public String intercept(String userInput, RailContext context,
                            Function<String, String> aiInvoker) {
        Objects.requireNonNull(userInput, "userInput must not be null");
        Objects.requireNonNull(context, "context must not be null");
        Objects.requireNonNull(aiInvoker, "aiInvoker must not be null");

        if (piiReidentifier.isSessionMissing(context)) {
            log.info("GuardrailAiServiceInterceptor: input stopped");
            return pipeline.blockedResponse(context);
        }
        PipelineExecutionResult inputResult = pipeline.processInput(userInput, context);
        if (inputResult.isStopped()) {
            log.info("GuardrailAiServiceInterceptor: input stopped");
            return inputResult.getText();
        }

        String aiResponse = aiInvoker.apply(inputResult.getText());

        PipelineExecutionResult outputResult = pipeline.processOutput(aiResponse, userInput, context);
        if (outputResult.isStopped()) {
            return outputResult.getText();
        }
        return piiReidentifier.reidentify(outputResult.getText(), context);
    }

    private RailContext createContext(String userInput) {
        if (contextFactory != null) {
            RailContext supplied = contextFactory.apply(userInput);
            return Objects.requireNonNull(supplied, "contextFactory returned null");
        }
        ConversationContext conversation = ConversationContext.builder()
                .message(new ConversationMessage("langchain4j-interceptor-user",
                        MessageRole.USER, userInput, TrustLevel.UNTRUSTED,
                        "langchain4j:interceptor", null))
                .build();
        return RailContext.builder().conversationContext(conversation).build();
    }
}
