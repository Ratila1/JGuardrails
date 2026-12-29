package io.jguardrails.langchain4j;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.guardrail.GuardrailRequestParams;
import dev.langchain4j.guardrail.InputGuardrail;
import dev.langchain4j.guardrail.InputGuardrailRequest;
import dev.langchain4j.guardrail.InputGuardrailResult;
import io.jguardrails.context.MessageRole;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Native LangChain4j {@link InputGuardrail} backed by a {@link GuardrailPipeline}.
 *
 * <p>PASS returns a plain success. MODIFY returns the pipeline's rewritten text as a
 * successful rewritten {@link InputGuardrailResult}, which LangChain4j writes back to the
 * {@link UserMessage} before the model call. BLOCK and REVIEW return a fatal failure:
 * LangChain4j raises {@link dev.langchain4j.guardrail.InputGuardrailException}, stops the
 * remaining input guardrails and never calls the model. The failure message is the pipeline's
 * safe blocked response, never the raw user input.</p>
 *
 * <p>Input guardrails cannot rewrite a message that has zero or several text content parts;
 * a modification in that case fails closed. Without a context factory, a structured
 * conversation context containing the current user turn is derived automatically. Use
 * {@code AiServices.builder(...).inputGuardrails(new GuardrailInputGuardrail(pipeline))} to
 * wire this guardrail into an AI Service. Async/reactive AI Service paths are not overridden
 * and follow LangChain4j's default {@code validateAsync} behavior.</p>
 */
public class GuardrailInputGuardrail implements InputGuardrail {

    private final GuardrailPipeline pipeline;
    private final Function<InputGuardrailRequest, RailContext> contextFactory;

    /** Creates an input guardrail backed by the given pipeline. */
    public GuardrailInputGuardrail(GuardrailPipeline pipeline) {
        this(pipeline, null);
    }

    /**
     * Creates an input guardrail with an application-supplied context factory.
     *
     * @param pipeline       the guardrail pipeline
     * @param contextFactory factory receiving the LangChain4j request; must return non-null
     */
    public GuardrailInputGuardrail(GuardrailPipeline pipeline,
                                   Function<InputGuardrailRequest, RailContext> contextFactory) {
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.contextFactory = contextFactory;
    }

    /** @return the guardrail pipeline used by this wrapper */
    public GuardrailPipeline pipeline() {
        return pipeline;
    }

    @Override
    public InputGuardrailResult validate(UserMessage userMessage) {
        Objects.requireNonNull(userMessage, "userMessage must not be null");
        String text = GuardrailRequestSupport.userMessageText(userMessage);
        InputGuardrailRequest request = InputGuardrailRequest.builder()
                .userMessage(userMessage)
                .commonParams(GuardrailRequestParams.builder()
                        .userMessageTemplate(text)
                        .variables(Map.of())
                        .build())
                .build();
        return validate(request);
    }

    @Override
    public InputGuardrailResult validate(InputGuardrailRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        UserMessage userMessage = request.userMessage();
        String text = GuardrailRequestSupport.userMessageText(userMessage);
        RailContext context = contextFactory != null
                ? Objects.requireNonNull(contextFactory.apply(request),
                        "contextFactory returned null")
                : GuardrailRequestSupport.defaultContext(
                        "langchain4j:input-guardrail", MessageRole.USER, text);
        PipelineExecutionResult result = pipeline.processInput(text, context);
        if (result.isStopped()) {
            return fatal(GuardrailRequestSupport.stopMessage(result));
        }
        String processed = result.getText();
        if (!Objects.equals(text, processed)) {
            if (GuardrailRequestSupport.textContentCount(userMessage) != 1) {
                return fatal("Guardrails cannot rewrite a message without a single text part");
            }
            return successWith(processed);
        }
        return success();
    }
}
