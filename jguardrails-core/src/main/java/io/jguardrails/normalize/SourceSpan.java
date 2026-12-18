package io.jguardrails.normalize;

/**
 * A half-open range in the original text.
 *
 * <p>Offsets are UTF-16 char indices, matching {@link String#substring(int, int)}.</p>
 *
 * @param start inclusive start offset
 * @param end   exclusive end offset
 */
public record SourceSpan(int start, int end) {

    public SourceSpan {
        if (start < 0 || end < start) {
            throw new IllegalArgumentException("Invalid source span: [" + start + ", " + end + ")");
        }
    }
}
