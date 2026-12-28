package io.jguardrails.core;

import java.util.Locale;

/**
 * Behaviour when a guardrail stops a request or response (BLOCK or REVIEW).
 *
 * <p>{@link #RESPOND} returns the configured safe response (default);
 * {@link #THROW} throws a {@link BlockedRequestException} instead.</p>
 */
public enum OnBlock {
    /** Return the configured safe response. */
    RESPOND,
    /** Throw {@link BlockedRequestException}. */
    THROW;

    /**
     * Parses a case-insensitive option value ({@code respond} or {@code throw}).
     *
     * @param value configured value
     * @return parsed option
     * @throws IllegalArgumentException when the value is blank or unsupported
     */
    public static OnBlock parse(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("on-block must not be blank; supported: respond, throw");
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "respond" -> RESPOND;
            case "throw" -> THROW;
            default -> throw new IllegalArgumentException(
                    "Invalid on-block value '" + value + "'; supported: respond, throw");
        };
    }
}
