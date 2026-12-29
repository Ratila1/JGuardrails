package io.jguardrails.langchain4j;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.guardrail.ChatExecutor;
import dev.langchain4j.guardrail.GuardrailRequestParams;
import dev.langchain4j.guardrail.OutputGuardrail;
import dev.langchain4j.guardrail.OutputGuardrailRequest;
import dev.langchain4j.guardrail.OutputGuardrailResult;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.jguardrails.context.MessageRole;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import io.jguardrails.tool.JsonArgumentsGuard;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Native LangChain4j {@link OutputGuardrail} backed by a {@link GuardrailPipeline}.
 *
 * <p>MODIFY returns the pipeline's rewritten text as a successful rewritten {@link AiMessage}.
 * Tool execution requests are preserved and their JSON arguments are guarded with the same
 * {@link JsonArgumentsGuard} as the blocking filters. BLOCK and REVIEW return a fatal failure:
 * LangChain4j raises {@link dev.langchain4j.guardrail.OutputGuardrailException} without
 * retrying or reprompting the model, and the unsafe output is never returned. The failure
 * message is the pipeline's safe blocked response, never the raw model output.</p>
 *
 * <p>The {@link GuardrailPipeline} uses the original user input as the output-phase
 * {@code originalInput} argument (resolved from the invocation context, chat request or chat
 * memory). Without a context factory, a structured conversation context is derived
 * automatically. Async/reactive AI Service paths are not overridden and follow LangChain4j's
 * default {@code validateAsync} behavior.</p>
 */
public class GuardrailOutputGuardrail implements OutputGuardrail {

    private static final ChatExecutor NO_OP_CHAT_EXECUTOR = new ChatExecutor() {
        @Override
        public ChatResponse execute() {
            throw new UnsupportedOperationException("Not used during output guardrail validation");
        }

        @Override
        public ChatResponse execute(List<ChatMessage> chatMessages) {
            throw new UnsupportedOperationException("Not used during output guardrail validation");
        }
    };

    private final GuardrailPipeline pipeline;
    private final Function<OutputGuardrailRequest, RailContext> contextFactory;
    private final JsonArgumentsGuard jsonArgumentsGuard;

    /** Creates an output guardrail backed by the given pipeline. */
    public GuardrailOutputGuardrail(GuardrailPipeline pipeline) {
        this(pipeline, null);
    }

    /**
     * Creates an output guardrail with an application-supplied context factory.
     *
     * @param pipeline       the guardrail pipeline
     * @param contextFactory factory receiving the LangChain4j request; must return non-null
     */
    public GuardrailOutputGuardrail(GuardrailPipeline pipeline,
                                    Function<OutputGuardrailRequest, RailContext> contextFactory) {
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.contextFactory = contextFactory;
        this.jsonArgumentsGuard = new JsonArgumentsGuard(this.pipeline);
    }

    /** @return the guardrail pipeline used by this wrapper */
    public GuardrailPipeline pipeline() {
        return pipeline;
    }

    @Override
    public OutputGuardrailResult validate(AiMessage responseFromLLM) {
        Objects.requireNonNull(responseFromLLM, "responseFromLLM must not be null");
        OutputGuardrailRequest request = OutputGuardrailRequest.builder()
                .responseFromLLM(ChatResponse.builder()
                        .aiMessage(responseFromLLM)
                        .build())
                .chatExecutor(NO_OP_CHAT_EXECUTOR)
                .requestParams(GuardrailRequestParams.builder()
                        .userMessageTemplate("")
                        .variables(Map.of())
                        .build())
                .build();
        return validate(request);
    }

    @Override
    public OutputGuardrailResult validate(OutputGuardrailRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        AiMessage aiMessage = request.responseFromLLM().aiMessage();
        if (aiMessage == null) {
            aiMessage = AiMessage.from("");
        }
        String text = text(aiMessage);
        String originalInput = GuardrailRequestSupport.originalUserInput(request);
        RailContext context = contextFactory != null
                ? Objects.requireNonNull(contextFactory.apply(request),
                        "contextFactory returned null")
                : GuardrailRequestSupport.defaultContext("langchain4j:output-guardrail",
                        originalInput.isEmpty() ? MessageRole.ASSISTANT : MessageRole.USER,
                        originalInput.isEmpty() ? text : originalInput);
        return evaluate(text, originalInput, context, aiMessage);
    }

    private OutputGuardrailResult evaluate(String text, String originalInput,
                                           RailContext context, AiMessage originalMessage) {
        PipelineExecutionResult result = pipeline.processOutput(text, originalInput, context);
        if (result.isStopped()) {
            return fatal(GuardrailRequestSupport.stopMessage(result));
        }
        String processed = result.getText();
        List<ToolExecutionRequest> originalCalls = originalMessage.toolExecutionRequests() == null
                ? List.of() : originalMessage.toolExecutionRequests();
        List<ToolExecutionRequest> updatedCalls = new ArrayList<>(originalCalls.size());
        boolean callsModified = false;
        for (ToolExecutionRequest call : originalCalls) {
            if (call.arguments() == null || call.arguments().isEmpty()) {
                updatedCalls.add(call);
                continue;
            }
            JsonArgumentsGuard.Result argsResult = jsonArgumentsGuard.guardOutput(
                    call.name(), call.arguments(), originalInput, context);
            if (argsResult.isStopped()) {
                String blockedMessage = argsResult.blockedMessage();
                if (blockedMessage == null || blockedMessage.isBlank()) {
                    blockedMessage = pipeline.blockedResponse(context);
                }
                return fatal(blockedMessage);
            }
            String guardedArguments = argsResult.arguments();
            if (Objects.equals(call.arguments(), guardedArguments)) {
                updatedCalls.add(call);
            } else {
                updatedCalls.add(ToolExecutionRequest.builder()
                        .id(call.id())
                        .name(call.name())
                        .arguments(guardedArguments)
                        .build());
                callsModified = true;
            }
        }
        boolean textChanged = !Objects.equals(text, processed);
        if (!textChanged && !callsModified) {
            return success();
        }
        AiMessage rewritten = GuardrailChatSupport.aiMessage(
                processed, callsModified ? updatedCalls : originalCalls);
        return successWith(rewritten);
    }

    private static String text(AiMessage aiMessage) {
        String text = aiMessage.text();
        return text == null ? "" : text;
    }
}
