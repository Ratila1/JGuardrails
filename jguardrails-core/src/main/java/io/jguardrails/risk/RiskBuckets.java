package io.jguardrails.risk;

import java.util.Locale;

/**
 * Stable score-bucket labels used by metrics, logs and calibration reports.
 *
 * <p>Ten equal buckets cover {@code [0, 1]}; the last bucket is closed at 1.0.</p>
 */
public final class RiskBuckets {

    /** Number of score buckets. */
    public static final int BUCKET_COUNT = 10;

    private RiskBuckets() {
    }

    /**
     * Returns the bucket label for a score.
     *
     * @param score score in {@code [0, 1]}
     * @return label such as {@code 0.3-0.4}
     */
    public static String bucket(double score) {
        if (!Double.isFinite(score)) {
            throw new IllegalArgumentException("score must be finite");
        }
        double clamped = Math.max(0.0, Math.min(1.0, score));
        int index = Math.min(BUCKET_COUNT - 1, (int) Math.floor(clamped * BUCKET_COUNT));
        return String.format(Locale.ROOT, "%.1f-%.1f", index / 10.0, (index + 1) / 10.0);
    }
}
