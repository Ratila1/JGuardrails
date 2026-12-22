package io.jguardrails.tool;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable policy for tool-call guardrails: tool allow/deny lists, required permissions and
 * bounded argument size.
 */
public final class ToolGuardConfig {

    private final Set<String> allowedTools;
    private final Set<String> deniedTools;
    private final Map<String, Set<String>> requiredPermissions;
    private final boolean denyUnknownTools;
    private final int maxArgumentChars;

    private ToolGuardConfig(Builder builder) {
        this.allowedTools = Set.copyOf(builder.allowedTools);
        this.deniedTools = Set.copyOf(builder.deniedTools);
        Map<String, Set<String>> permissions = new LinkedHashMap<>();
        builder.requiredPermissions.forEach((tool, perms) ->
                permissions.put(tool, Set.copyOf(perms)));
        this.requiredPermissions = Collections.unmodifiableMap(permissions);
        this.denyUnknownTools = builder.denyUnknownTools;
        this.maxArgumentChars = builder.maxArgumentChars;
    }

    /** @return a new builder with fail-closed defaults */
    public static Builder builder() {
        return new Builder();
    }

    /** @return default config: deny unknown tools, no tool allowed explicitly */
    public static ToolGuardConfig defaults() {
        return builder().build();
    }

    public Set<String> allowedTools() { return allowedTools; }
    public Set<String> deniedTools() { return deniedTools; }
    public Map<String, Set<String>> requiredPermissions() { return requiredPermissions; }
    public boolean denyUnknownTools() { return denyUnknownTools; }
    public int maxArgumentChars() { return maxArgumentChars; }

    /**
     * Checks whether a tool name is permitted by the configured allow/deny lists.
     *
     * @param toolName tool name
     * @return {@code true} when the tool is explicitly allowed or unknown tools are permitted
     */
    public boolean isToolPermitted(String toolName) {
        if (deniedTools.contains(toolName)) {
            return false;
        }
        if (!allowedTools.isEmpty()) {
            return allowedTools.contains(toolName);
        }
        return !denyUnknownTools;
    }

    /**
     * Returns permissions required for a tool.
     *
     * @param toolName tool name
     * @return immutable required permission set (possibly empty)
     */
    public Set<String> requiredPermissionsFor(String toolName) {
        return requiredPermissions.getOrDefault(toolName, Set.of());
    }

    /** Builder for {@link ToolGuardConfig}. */
    public static final class Builder {
        private final Set<String> allowedTools = new LinkedHashSet<>();
        private final Set<String> deniedTools = new LinkedHashSet<>();
        private final Map<String, Set<String>> requiredPermissions = new LinkedHashMap<>();
        private boolean denyUnknownTools = true;
        private int maxArgumentChars = 8192;

        private Builder() {
        }

        public Builder allowTool(String toolName) {
            allowedTools.add(requireName(toolName, "toolName"));
            return this;
        }

        public Builder allowedTools(String... toolNames) {
            for (String toolName : Objects.requireNonNull(toolNames, "toolNames")) {
                allowTool(toolName);
            }
            return this;
        }

        public Builder denyTool(String toolName) {
            deniedTools.add(requireName(toolName, "toolName"));
            return this;
        }

        public Builder deniedTools(String... toolNames) {
            for (String toolName : Objects.requireNonNull(toolNames, "toolNames")) {
                denyTool(toolName);
            }
            return this;
        }

        public Builder requirePermission(String toolName, String permission) {
            String tool = requireName(toolName, "toolName");
            String perm = requireName(permission, "permission");
            requiredPermissions.computeIfAbsent(tool, ignored -> new LinkedHashSet<>()).add(perm);
            return this;
        }

        public Builder denyUnknownTools(boolean denyUnknownTools) {
            this.denyUnknownTools = denyUnknownTools;
            return this;
        }

        public Builder maxArgumentChars(int maxArgumentChars) {
            if (maxArgumentChars < 1) {
                throw new IllegalArgumentException("maxArgumentChars must be >= 1");
            }
            this.maxArgumentChars = maxArgumentChars;
            return this;
        }

        public ToolGuardConfig build() {
            return new ToolGuardConfig(this);
        }

        private static String requireName(String value, String field) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(field + " must not be blank");
            }
            return value.trim();
        }
    }
}
