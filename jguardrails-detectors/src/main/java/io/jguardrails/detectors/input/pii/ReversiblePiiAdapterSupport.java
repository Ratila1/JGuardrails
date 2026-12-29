package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.pipeline.GuardrailPipeline;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Adapter-side policy for automatic re-identification of {@link ReversiblePiiMasker}
 * placeholders after output rails have accepted a model response.
 *
 * <p>The adapter discovers {@link ReversiblePiiMasker} input rails in the pipeline and keeps the
 * explicit, caller-supplied entity allow-list (empty by default). Secret entities
 * ({@link PiiEntity#API_KEY}, {@link PiiEntity#JWT}, {@link PiiEntity#PRIVATE_KEY},
 * {@link PiiEntity#SECRET_ASSIGNMENT}) are never restored automatically; listing one in the
 * allow-list fails fast instead of silently weakening the policy. Direct programmatic
 * {@link ReversiblePiiMasker#reidentify(String, RailContext, PiiEntity...)} calls remain under
 * the caller's control.</p>
 *
 * <p>Only enabled {@link RailMode#ENFORCE} reversible maskers participate in session
 * requirements and automatic restoration. A {@link RailMode#MONITOR} masker is observed by the
 * pipeline but never modifies input or requires a session from the adapters. Missing or blank
 * {@code sessionId} on a pipeline with an enforcing reversible masker is treated as a contract
 * violation by the adapters; {@link #isSessionMissing(RailContext)} lets them fail closed
 * before/after calling the model.</p>
 */
public final class ReversiblePiiAdapterSupport {

    private final List<ReversiblePiiMasker> maskers;
    private final Set<PiiEntity> allowedEntities;
    private final PiiEntity[] allowedArray;

    /**
     * Creates support for the given pipeline and explicit allow-list.
     *
     * @param pipeline          guardrail pipeline that may contain reversible PII masker rails
     * @param reidentifyEntities entity types allowed to be restored after output rails; empty
     *                           means placeholders are never restored automatically
     * @throws IllegalArgumentException when the allow-list contains a secret entity
     */
    public ReversiblePiiAdapterSupport(GuardrailPipeline pipeline,
                                       Collection<PiiEntity> reidentifyEntities) {
        Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.maskers = pipeline.getInputRails().stream()
                .filter(ReversiblePiiMasker.class::isInstance)
                .map(ReversiblePiiMasker.class::cast)
                .filter(ReversiblePiiMasker::isEnabled)
                .filter(masker -> pipeline.inputRailMode(masker.name()) == RailMode.ENFORCE)
                .toList();
        EnumSet<PiiEntity> validated = EnumSet.noneOf(PiiEntity.class);
        if (reidentifyEntities != null) {
            for (PiiEntity entity : reidentifyEntities) {
                if (entity == null) {
                    throw new IllegalArgumentException(
                            "Automatic PII re-identification allow-list must not contain null");
                }
                if (entity.isSecret()) {
                    throw new IllegalArgumentException(
                            "Automatic PII re-identification never restores secret entities: "
                                    + entity.name());
                }
                validated.add(entity);
            }
        }
        this.allowedEntities = Collections.unmodifiableSet(validated);
        this.allowedArray = validated.toArray(PiiEntity[]::new);
    }

    /** @return whether the pipeline contains at least one reversible PII masker rail */
    public boolean hasReversibleMaskers() {
        return !maskers.isEmpty();
    }

    /** @return immutable explicit allow-list used for automatic restoration */
    public Set<PiiEntity> allowedEntities() {
        return allowedEntities;
    }

    /**
     * Returns {@code true} when the pipeline needs a session scope and the context does not
     * provide a non-blank session id.
     */
    public boolean isSessionMissing(RailContext context) {
        if (maskers.isEmpty()) {
            return false;
        }
        return context == null
                || context.getSessionId().filter(id -> !id.isBlank()).isEmpty();
    }

    /**
     * Re-identifies allowed placeholders in text after output rails accepted it.
     *
     * @param text    guarded model output text
     * @param context execution context carrying the session scope
     * @return text with only allowed placeholders restored
     */
    public String reidentify(String text, RailContext context) {
        if (maskers.isEmpty()) {
            return text;
        }
        if (isSessionMissing(context)) {
            throw new IllegalArgumentException(
                    "Reversible PII re-identification requires a non-blank sessionId");
        }
        if (text == null || text.isEmpty() || allowedArray.length == 0) {
            return text;
        }
        String current = text;
        for (ReversiblePiiMasker masker : maskers) {
            current = masker.reidentify(current, context, allowedArray);
        }
        return current;
    }
}
