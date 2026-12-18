package io.jguardrails.signal;

/**
 * A span reported by a detector.
 *
 * <p>The {@code start}/{@code end} pair is expressed in the coordinate space of the
 * {@link Signal#view() view} that produced the signal. The optional {@code originalStart}/
 * {@code originalEnd} pair identifies the source span in the original text when the view
 * generator was able to preserve it; both are {@code -1} when no source mapping is available.
 * Offsets are UTF-16 char indices, matching {@link String#substring(int, int)}.</p>
 *
 * @param start         match start in the view, inclusive, or {@code -1}
 * @param end           match end in the view, exclusive, or {@code -1}
 * @param originalStart match start in the original text, inclusive, or {@code -1}
 * @param originalEnd   match end in the original text, exclusive, or {@code -1}
 */
public record SignalSpan(int start, int end, int originalStart, int originalEnd) {

    public SignalSpan {
        if (start < -1 || end < -1 || originalStart < -1 || originalEnd < -1) {
            throw new IllegalArgumentException("Span offsets must be >= -1");
        }
        if ((start == -1) != (end == -1) || (start >= 0 && end < start)) {
            throw new IllegalArgumentException("Invalid view span: [" + start + ", " + end + ")");
        }
        if ((originalStart == -1) != (originalEnd == -1)
                || (originalStart >= 0 && originalEnd < originalStart)) {
            throw new IllegalArgumentException(
                    "Invalid original span: [" + originalStart + ", " + originalEnd + ")");
        }
    }

    /**
     * Creates a span in view coordinates without an original-text mapping.
     *
     * @param start inclusive start in the view
     * @param end   exclusive end in the view
     * @return span
     */
    public static SignalSpan of(int start, int end) {
        return new SignalSpan(start, end, -1, -1);
    }

    /**
     * Creates a span with both view and original-text coordinates.
     *
     * @param start         inclusive start in the view
     * @param end           exclusive end in the view
     * @param originalStart inclusive start in the original text
     * @param originalEnd   exclusive end in the original text
     * @return span
     */
    public static SignalSpan of(int start, int end, int originalStart, int originalEnd) {
        return new SignalSpan(start, end, originalStart, originalEnd);
    }

    /** @return {@code true} when the span carries a non-empty view range */
    public boolean isPresent() {
        return start >= 0 && end > start;
    }
}
