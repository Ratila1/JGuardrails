package io.jguardrails.tool;

import io.jguardrails.core.RailContext;
import io.jguardrails.internal.json.JsonMappers;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.JsonNodeFactory;

import java.util.Objects;

/**
 * Guards tool-call arguments as JSON: parses the document, runs the guardrail pipeline on
 * string values and checks numeric values without changing their JSON type. Invalid JSON and
 * any finding on a numeric value fail closed. If no string value changed, the original
 * arguments text is returned unchanged.
 */
public final class JsonArgumentsGuard {

    private static final ObjectMapper JSON = JsonMappers.json();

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
        JsonNode guarded = guardNode(root, state, phase, originalInput, context);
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

    private JsonNode guardNode(JsonNode node, State state, Phase phase,
                               String originalInput, RailContext context) {
        if (state.stopped) {
            return node;
        }
        if (node.isString()) {
            PipelineExecutionResult result = check(node.asString(), phase,
                    originalInput, context);
            if (result.isStopped()) {
                state.markStopped(result);
                return node;
            }
            if (!Objects.equals(node.asString(), result.getText())) {
                state.modified = true;
                return JsonNodeFactory.instance.stringNode(result.getText());
            }
            return node;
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
                state.stopped = true;
                state.blocked = true;
                state.blockedMessage = pipeline.blockedResponse(context);
            }
            return node;
        }
        if (node.isObject()) {
            var copy = JsonNodeFactory.instance.objectNode();
            for (var property : node.properties()) {
                copy.set(property.getKey(), guardNode(property.getValue(), state,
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
                copy.add(guardNode(child, state, phase, originalInput, context));
                if (state.stopped) {
                    return copy;
                }
            }
            return copy;
        }
        return node;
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
