package io.jguardrails.normalize;

/**
 * Produces the {@link DetectionViews} used by detectors for one text.
 *
 * <p>The generator is called once per pipeline phase (input or output). Implementations must
 * be thread-safe and must preserve the original text. See
 * {@link DefaultDetectionViewGenerator} for the bounded default implementation.</p>
 */
@FunctionalInterface
public interface DetectionViewGenerator {

    /**
     * Generates all detection views for the given text.
     *
     * @param text original text; never {@code null}
     * @return non-empty view set; never {@code null}
     */
    DetectionViews generate(String text);

    /**
     * Returns a generator that performs no normalization: the only view is the original text.
     *
     * @return identity generator
     */
    static DetectionViewGenerator identity() {
        return text -> DetectionViews.single(text, DetectionViewKind.IDENTITY, "identity",
                java.util.List.of("identity"));
    }
}
