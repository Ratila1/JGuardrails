package io.jguardrails.normalize;

import java.util.List;
import java.util.Objects;

/**
 * One representation of the original text produced by the normalization layer.
 *
 * <p>The original text is never overwritten. A view carries its own text, the transformation
 * chain that produced it and the span of the original text it originated from. Whole-text
 * transforms use {@code sourceStart=0} and {@code sourceEnd=original.length()}; a future
 * token-level decoder can point at the decoded token while keeping the same provenance
 * contract.</p>
 *
 * @param id              unique id within a {@link DetectionViews} set
 * @param kind            transformation kind, stable for metrics
 * @param text            transformed text, never {@code null}
 * @param transformations ordered transformation chain; never {@code null}
 * @param decodeDepth     number of decoding steps applied; 0 for plain transforms
 * @param sourceStart     inclusive start of the originating span in the original text
 * @param sourceEnd       exclusive end of the originating span in the original text
 */
public record DetectionView(
        String id,
        DetectionViewKind kind,
        String text,
        List<String> transformations,
        int decodeDepth,
        int sourceStart,
        int sourceEnd
) {

    public DetectionView {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        Objects.requireNonNull(kind, "kind must not be null");
        Objects.requireNonNull(text, "text must not be null");
        transformations = transformations == null ? List.of() : List.copyOf(transformations);
        if (decodeDepth < 0) {
            throw new IllegalArgumentException("decodeDepth must be >= 0");
        }
        if (sourceStart < 0 || sourceEnd < sourceStart) {
            throw new IllegalArgumentException(
                    "Invalid source span: [" + sourceStart + ", " + sourceEnd + ")");
        }
    }
}
