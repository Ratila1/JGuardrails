package io.jguardrails.normalize;

import java.util.List;

/**
 * Generator used when a legacy caller configures a single {@link TextNormalizer}.
 *
 * <p>It preserves the pre-M3 contract: exactly one view is produced by the provided normalizer
 * and no additional v2 transformations are generated. Callers that want the full view set use
 * {@link DefaultDetectionViewGenerator} (the pipeline default).</p>
 */
public final class SingleViewDetectionViewGenerator implements DetectionViewGenerator {

    private final TextNormalizer normalizer;

    public SingleViewDetectionViewGenerator(TextNormalizer normalizer) {
        this.normalizer = java.util.Objects.requireNonNull(normalizer, "normalizer must not be null");
    }

    @Override
    public DetectionViews generate(String text) {
        DetectionView view = new DetectionView(
                DetectionViewKind.CUSTOM_NORMALIZED.id(),
                DetectionViewKind.CUSTOM_NORMALIZED,
                normalizer.normalize(text),
                normalizer.transformations(),
                0,
                0,
                text.length());
        return new DetectionViews(text, List.of(view), List.of(), false, java.util.Set.of(),
                List.of(), List.of(), java.time.Duration.ZERO);
    }
}
