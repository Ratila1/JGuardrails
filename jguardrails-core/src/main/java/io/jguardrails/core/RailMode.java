package io.jguardrails.core;

import java.util.Locale;

/**
 * Execution mode for a rail or stage.
 *
 * <p>{@link #ENFORCE} applies the normal decision/modification behavior. {@link #MONITOR} runs
 * the rail and records signals, audit events and metrics, but never blocks, reviews or modifies
 * text; instead a warning is attached to the pipeline result.</p>
 */
public enum RailMode {
    ENFORCE,
    MONITOR;

    /**
     * Parses a configuration value ({@code enforce} or {@code monitor}, case-insensitive).
     *
     * @param value configured value, or {@code null}/blank for {@link #ENFORCE}
     * @return parsed mode
     * @throws IllegalArgumentException for an unknown value
     */
    public static RailMode from(String value) {
        if (value == null || value.isBlank()) {
            return ENFORCE;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "enforce" -> ENFORCE;
            case "monitor" -> MONITOR;
            default -> throw new IllegalArgumentException(
                    "Unknown rail mode '" + value + "'. Supported values: enforce, monitor");
        };
    }
}
