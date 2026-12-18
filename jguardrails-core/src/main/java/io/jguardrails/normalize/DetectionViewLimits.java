package io.jguardrails.normalize;

import java.time.Duration;
import java.util.Objects;

/**
 * Explicit resource bounds for detection-view generation.
 *
 * <p>All limits are enforced by {@link DefaultDetectionViewGenerator}; exceeding a limit stops
 * further view creation and records the reason in {@link DetectionViews#limitsReached()}.
 * The canonical view is always produced when the input is within {@code maxInputLength}.</p>
 *
 * @param maxInputLength     maximum input length for full view generation
 * @param maxViews           maximum number of views in one set (including canonical)
 * @param maxDecodeDepth     maximum number of decode steps (base64/hex/percent/html)
 * @param maxViewLength      maximum length of an optional view's text
 * @param maxGenerationTime  wall-clock budget for optional view generation
 */
public record DetectionViewLimits(
        int maxInputLength,
        int maxViews,
        int maxDecodeDepth,
        int maxViewLength,
        Duration maxGenerationTime
) {

    public static final int DEFAULT_MAX_INPUT_LENGTH = 100_000;
    public static final int DEFAULT_MAX_VIEWS = 24;
    public static final int DEFAULT_MAX_DECODE_DEPTH = 2;
    public static final int DEFAULT_MAX_VIEW_LENGTH = 200_000;
    public static final Duration DEFAULT_MAX_GENERATION_TIME = Duration.ofMillis(200);

    public DetectionViewLimits {
        if (maxInputLength <= 0) {
            throw new IllegalArgumentException("maxInputLength must be > 0");
        }
        if (maxViews < 1) {
            throw new IllegalArgumentException("maxViews must be >= 1");
        }
        if (maxDecodeDepth < 0) {
            throw new IllegalArgumentException("maxDecodeDepth must be >= 0");
        }
        if (maxDecodeDepth > 32) {
            throw new IllegalArgumentException("maxDecodeDepth must be <= 32");
        }
        if (maxViewLength <= 0) {
            throw new IllegalArgumentException("maxViewLength must be > 0");
        }
        Objects.requireNonNull(maxGenerationTime, "maxGenerationTime must not be null");
        if (maxGenerationTime.isNegative()) {
            throw new IllegalArgumentException("maxGenerationTime must not be negative");
        }
    }

    /**
     * Default limits: 100k chars input, 24 views, decode depth 2, 200k chars per view, 200 ms.
     *
     * @return default limits
     */
    public static DetectionViewLimits defaults() {
        return new DetectionViewLimits(
                DEFAULT_MAX_INPUT_LENGTH,
                DEFAULT_MAX_VIEWS,
                DEFAULT_MAX_DECODE_DEPTH,
                DEFAULT_MAX_VIEW_LENGTH,
                DEFAULT_MAX_GENERATION_TIME);
    }
}
