package io.jguardrails.stage;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.OutputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.signal.SignalSpan;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Compatibility adapter that exposes a legacy {@link InputRail} or {@link OutputRail} as a
 * {@link GuardrailStage}.
 *
 * <p>Mapping:</p>
 * <ul>
 *   <li>PASS → no signals, no modification;</li>
 *   <li>BLOCK → a signal labelled {@code hard-deny} and {@code legacy-block};</li>
 *   <li>REVIEW → a signal labelled {@code require-review};</li>
 *   <li>MODIFY → a {@code sanitizer} signal and proposed replacement text.</li>
 * </ul>
 *
 * <p>The original reason, confidence and metadata are preserved. Metadata with a {@code view},
 * {@code matchedStart} and {@code matchedEnd} key is lifted into the signal's provenance fields.</p>
 */
public final class RailStageAdapter implements GuardrailStage {

    private final InputRail inputRail;
    private final OutputRail outputRail;

    private RailStageAdapter(InputRail inputRail, OutputRail outputRail) {
        this.inputRail = inputRail;
        this.outputRail = outputRail;
    }

    /**
     * Wraps an input rail.
     *
     * @param rail input rail
     * @return stage adapter
     */
    public static RailStageAdapter forInput(InputRail rail) {
        return new RailStageAdapter(
                Objects.requireNonNull(rail, "rail must not be null"), null);
    }

    /**
     * Wraps an output rail.
     *
     * @param rail output rail
     * @return stage adapter
     */
    public static RailStageAdapter forOutput(OutputRail rail) {
        return new RailStageAdapter(
                null, Objects.requireNonNull(rail, "rail must not be null"));
    }

    @Override
    public String name() {
        return inputRail != null ? inputRail.name() : outputRail.name();
    }

    @Override
    public int priority() {
        return inputRail != null ? inputRail.priority() : outputRail.priority();
    }

    @Override
    public boolean isEnabled() {
        return inputRail != null ? inputRail.isEnabled() : outputRail.isEnabled();
    }

    @Override
    public StageResult evaluate(StageInput input, RailContext context) {
        Objects.requireNonNull(input, "input must not be null");
        Objects.requireNonNull(context, "context must not be null");

        RailResult result;
        String category;
        if (input.phase() == StagePhase.INPUT) {
            if (inputRail == null) {
                throw new IllegalStateException("Output-rail adapter cannot run in INPUT phase");
            }
            result = inputRail.process(input.text(), context);
            category = inputRail.signalCategory();
        } else {
            if (outputRail == null) {
                throw new IllegalStateException("Input-rail adapter cannot run in OUTPUT phase");
            }
            result = outputRail.process(input.text(), input.originalInput(), context);
            category = outputRail.signalCategory();
        }
        return toStageResult(name(), category, result);
    }

    /**
     * Converts a legacy {@link RailResult} into a {@link StageResult}.
     *
     * @param source   rail name
     * @param category rail signal category
     * @param result   legacy result
     * @return stage result preserving the legacy semantics as signals
     */
    public static StageResult toStageResult(String source, String category, RailResult result) {
        Objects.requireNonNull(source, "source must not be null");
        Objects.requireNonNull(category, "category must not be null");
        Objects.requireNonNull(result, "result must not be null");

        if (result.action() == io.jguardrails.core.RailAction.PASS) {
            return StageResult.empty();
        }

        Map<String, Object> metadata = new LinkedHashMap<>(result.metadata());
        if (result.reason() != null) {
            metadata.put(Signal.REASON_METADATA_KEY, result.reason());
        }
        Signal.Builder builder = Signal.builder(source, category)
                .score(score(result.confidence()))
                .metadata(metadata)
                .span(span(metadata))
                .view(view(metadata));

        if (result.action() == io.jguardrails.core.RailAction.BLOCK) {
            builder.severity(Severity.HIGH)
                    .label(Signal.HARD_DENY_LABEL)
                    .label(Signal.LEGACY_BLOCK_LABEL);
            addMetadataLabels(builder, metadata);
            return new StageResult(List.of(builder.build()), null, result.reason());
        }

        if (result.action() == io.jguardrails.core.RailAction.REVIEW) {
            builder.severity(Severity.MEDIUM)
                    .label(Signal.REQUIRE_REVIEW_LABEL);
            addMetadataLabels(builder, metadata);
            return new StageResult(List.of(builder.build()), null, result.reason());
        }

        builder.severity(Severity.LOW)
                .label(Signal.SANITIZER_LABEL)
                .label(Signal.LEGACY_MODIFY_LABEL);
        addMetadataLabels(builder, metadata);
        return StageResult.modify(List.of(builder.build()), result.text(), result.reason());
    }

    private static double score(double confidence) {
        if (confidence < 0.0) {
            return 1.0;
        }
        return Math.max(0.0, Math.min(1.0, confidence));
    }

    private static void addMetadataLabels(Signal.Builder builder, Map<String, Object> metadata) {
        Object patternId = metadata.get("patternId");
        if (patternId instanceof String id && !id.isBlank()) {
            builder.label("pattern:" + id);
        }
        Object patternCategory = metadata.get("category");
        if (patternCategory instanceof String category && !category.isBlank()) {
            builder.label("category:" + category);
        }
        Object subtype = metadata.get("subtype");
        if (subtype instanceof String value && !value.isBlank()) {
            builder.label("subtype:" + value);
        }
    }

    private static String view(Map<String, Object> metadata) {
        Object value = metadata.get("view");
        return value instanceof String v && !v.isBlank() ? v : null;
    }

    private static SignalSpan span(Map<String, Object> metadata) {
        Object start = metadata.get("matchedStart");
        Object end = metadata.get("matchedEnd");
        if (start instanceof Number s && end instanceof Number e) {
            int startInt = s.intValue();
            int endInt = e.intValue();
            if (startInt >= 0 && endInt >= startInt) {
                return SignalSpan.of(startInt, endInt);
            }
        }
        return null;
    }
}
