package io.jguardrails.tool;

import io.jguardrails.core.RailContext;
import io.jguardrails.internal.json.JsonMappers;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

import java.util.Objects;

/**
 * Guards tool-call arguments as JSON: parses the document, runs the guardrail pipeline on
 * string values and checks numeric values without changing their JSON type. Invalid JSON and
 * any finding on a numeric value fail closed. If no string value changed, the original
 * arguments text is returned unchanged.
 */
public final class JsonArgumentsGuard {

    private static final ObjectMapper JSON = createStrictJsonMapper();

    private final GuardrailPipeline pipeline;
    private final ToolCallGuard toolCallGuard;

    /** Creates a JSON arguments guard backed by the pipeline. */
    public JsonArgumentsGuard(GuardrailPipeline pipeline) {
        this(pipeline, null);
    }

    /** Creates a guard with an optional pre-execution {@link ToolCallGuard}. */
    public JsonArgumentsGuard(GuardrailPipeline pipeline, ToolCallGuard toolCallGuard) {
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.toolCallGuard = toolCallGuard;
    }

    /** Guards tool-call arguments before execution (input phase). */
    public Result guardInput(String toolName, String arguments, RailContext context) {
        return guard(Phase.INPUT, toolName, arguments, "", context);
    }

    /** Guards tool-call arguments in a model response (output phase). */
    public Result guardOutput(String toolName, String arguments, String originalInput,
                              RailContext context) {
        return guard(Phase.OUTPUT, toolName, arguments, originalInput, context);
    }

    private Result guard(Phase phase, String toolName, String arguments,
                         String originalInput, RailContext context) {
        Objects.requireNonNull(context, "context must not be null");
        if (arguments == null) {
            return blocked(phase, context, false);
        }
        if (toolCallGuard != null && phase == Phase.INPUT) {
            ToolCallDecision decision = toolCallGuard.evaluate(new ToolCallRequest(
                    toolName == null || toolName.isBlank() ? "unknown" : toolName,
                    arguments, java.util.Set.of(), context));
            if (decision.isStopped()) {
                return new Result(null, true, false, decision.isBlocked(),
                        decision.isReviewRequired(), decision.explanation());
            }
        }
        JsonNode root;
        try {
            root = JSON.readTree(arguments);
        } catch (JacksonException e) {
            return blocked(phase, context, false);
        }
        if (root == null || root.isMissingNode()) {
            return blocked(phase, context, false);
        }
        State state = new State();
        JsonNode guarded = guardNode(root, null, state, phase, originalInput, context);
        if (state.stopped) {
            return new Result(null, true, state.modified, state.blocked,
                    state.reviewRequired,
                    state.blockedMessage != null
                            ? state.blockedMessage : pipeline.blockedResponse(context));
        }
        if (!state.modified) {
            return new Result(arguments, false, false, false, false, null);
        }
        try {
            return new Result(JSON.writeValueAsString(guarded), false, true,
                    false, false, null);
        } catch (JacksonException e) {
            return blocked(phase, context, false);
        }
    }

    private Result blocked(Phase phase, RailContext context, boolean review) {
        return new Result(null, true, false, true, review,
                pipeline.blockedResponse(context));
    }

    private static ObjectMapper createStrictJsonMapper() {
        JsonFactory factory = JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder()
                        .maxDocumentLength(JsonMappers.MAX_DOCUMENT_LENGTH)
                        .maxStringLength(JsonMappers.MAX_STRING_LENGTH)
                        .maxNestingDepth(JsonMappers.MAX_NESTING_DEPTH)
                        .build())
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                .build();
        return JsonMapper.builder(factory)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .build();
    }

    private JsonNode guardNode(JsonNode node, String fieldName, State state, Phase phase,
                               String originalInput, RailContext context) {
        if (state.stopped) {
            return node;
        }
        if (node.isString()) {
            return guardString(node, fieldName, state, phase, originalInput, context);
        }
        if (node.isNumber()) {
            String originalNumber = node.asString();
            PipelineExecutionResult result = check(originalNumber, phase,
                    originalInput, context);
            if (result.isStopped()) {
                state.markStopped(result);
                return node;
            }
            if (!Objects.equals(originalNumber, result.getText())) {
                // Numeric values must never be rewritten; any finding fails closed.
                state.markBlocked(pipeline.blockedResponse(context));
                return node;
            }
            if (fieldName != null) {
                String contextText = fieldContext(fieldName, node);
                if (contextText == null) {
                    state.markBlocked(pipeline.blockedResponse(context));
                    return node;
                }
                PipelineExecutionResult contextual = check(contextText, phase,
                        originalInput, context);
                if (contextual.isStopped()) {
                    state.markStopped(contextual);
                    return node;
                }
                if (!Objects.equals(contextText, contextual.getText())) {
                    // Numeric values must never be rewritten; any finding fails closed.
                    state.markBlocked(pipeline.blockedResponse(context));
                }
            }
            return node;
        }
        if (node.isObject()) {
            var copy = JsonNodeFactory.instance.objectNode();
            for (var property : node.properties()) {
                String key = property.getKey();
                if (!guardPropertyName(key, state, phase, originalInput, context)) {
                    return copy;
                }
                copy.set(key, guardNode(property.getValue(), key, state,
                        phase, originalInput, context));
                if (state.stopped) {
                    return copy;
                }
            }
            return copy;
        }
        if (node.isArray()) {
            var copy = JsonNodeFactory.instance.arrayNode();
            for (JsonNode child : node) {
                copy.add(guardNode(child, fieldName, state, phase, originalInput, context));
                if (state.stopped) {
                    return copy;
                }
            }
            return copy;
        }
        return node;
    }

    private JsonNode guardString(JsonNode node, String fieldName, State state, Phase phase,
                                 String originalInput, RailContext context) {
        String originalValue = node.asString();
        PipelineExecutionResult standalone = check(originalValue, phase,
                originalInput, context);
        if (standalone.isStopped()) {
            state.markStopped(standalone);
            return node;
        }
        String standaloneValue = standalone.getText();
        String contextualValue = null;
        boolean contextualChanged = false;
        if (fieldName != null) {
            String contextText = fieldContext(fieldName, originalValue);
            if (contextText == null) {
                state.markBlocked(pipeline.blockedResponse(context));
                return node;
            }
            PipelineExecutionResult contextual = check(contextText, phase,
                    originalInput, context);
            if (contextual.isStopped()) {
                state.markStopped(contextual);
                return node;
            }
            String extracted = extractFieldValue(fieldName, contextual.getText());
            if (extracted == null) {
                state.markBlocked(pipeline.blockedResponse(context));
                return node;
            }
            contextualChanged = !Objects.equals(originalValue, extracted);
            contextualValue = extracted;
        }
        String finalValue;
        if (contextualChanged) {
            finalValue = contextualValue;
        } else if (!Objects.equals(originalValue, standaloneValue)) {
            finalValue = standaloneValue;
        } else {
            return node;
        }
        if (Objects.equals(originalValue, finalValue)) {
            return node;
        }
        state.modified = true;
        return JsonNodeFactory.instance.stringNode(finalValue);
    }

    private boolean guardPropertyName(String key, State state, Phase phase,
                                      String originalInput, RailContext context) {
        PipelineExecutionResult result = check(key, phase, originalInput, context);
        if (result.isStopped()) {
            state.markStopped(result);
            return false;
        }
        if (!Objects.equals(key, result.getText())) {
            state.markBlocked(pipeline.blockedResponse(context));
            return false;
        }
        return true;
    }

    private String fieldContext(String fieldName, String value) {
        return fieldContext(fieldName, JsonNodeFactory.instance.stringNode(value));
    }

    private String fieldContext(String fieldName, JsonNode value) {
        var contextObject = JsonNodeFactory.instance.objectNode();
        contextObject.set(fieldName, value);
        try {
            return JSON.writeValueAsString(contextObject);
        } catch (JacksonException e) {
            return null;
        }
    }

    private String extractFieldValue(String fieldName, String guardedContext) {
        JsonNode parsed;
        try {
            parsed = JSON.readTree(guardedContext);
        } catch (JacksonException e) {
            return null;
        }
        if (parsed == null || !parsed.isObject() || parsed.size() != 1
                || !parsed.has(fieldName)) {
            return null;
        }
        JsonNode value = parsed.get(fieldName);
        return value != null && value.isString() ? value.asString() : null;
    }

    private PipelineExecutionResult check(String text, Phase phase,
                                          String originalInput, RailContext context) {
        return phase == Phase.INPUT
                ? pipeline.processInput(text, context)
                : pipeline.processOutput(text,
                        originalInput == null ? "" : originalInput, context);
    }

    private enum Phase {
        INPUT,
        OUTPUT
    }

    private static final class State {
        private boolean stopped;
        private boolean modified;
        private boolean blocked;
        private boolean reviewRequired;
        private String blockedMessage;

        private void markBlocked(String message) {
            stopped = true;
            blocked = true;
            blockedMessage = message;
        }

        private void markStopped(PipelineExecutionResult result) {
            stopped = true;
            blocked |= result.isBlocked();
            reviewRequired |= result.isReviewRequired();
            if (blockedMessage == null) {
                blockedMessage = result.getText();
            }
        }
    }

    /**
     * Result of guarding JSON tool-call arguments.
     *
     * @param arguments         guarded JSON when modified and not stopped; original arguments
     *                          when unchanged; {@code null} when stopped
     * @param stopped           whether a rail blocked or required review
     * @param modified          whether a string value was rewritten
     * @param blocked           whether the stop is a BLOCK decision (or fail-closed JSON error)
     * @param reviewRequired    whether the stop requires manual review
     * @param blockedMessage    safe response text when stopped
     */
    public record Result(String arguments, boolean stopped, boolean modified,
                         boolean blocked, boolean reviewRequired, String blockedMessage) {

        public boolean isStopped() {
            return stopped;
        }

        public boolean isModified() {
            return modified;
        }

        public boolean isBlocked() {
            return blocked;
        }

        public boolean isReviewRequired() {
            return reviewRequired;
        }
    }
}
