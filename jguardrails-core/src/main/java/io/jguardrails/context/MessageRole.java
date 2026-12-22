package io.jguardrails.context;

import java.util.Locale;

/** Role of a message in a structured conversation context. */
public enum MessageRole {
    SYSTEM,
    USER,
    ASSISTANT,
    TOOL;

    /** @return lower-case role name used by policy facts such as {@code turn.role} */
    public String factValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
