package io.jguardrails.tool;

import io.jguardrails.core.RailContext;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Trusted application-supplied tool invocation request.
 *
 * @param toolName           tool being invoked
 * @param arguments          serialized tool arguments
 * @param grantedPermissions permissions granted to the caller by the application
 * @param context            execution context (never {@code null}; use {@link RailContext#empty()})
 */
public record ToolCallRequest(
        String toolName,
        String arguments,
        Set<String> grantedPermissions,
        RailContext context
) {

    public ToolCallRequest {
        if (toolName == null || toolName.isBlank()) {
            throw new IllegalArgumentException("toolName must not be blank");
        }
        Objects.requireNonNull(arguments, "arguments must not be null");
        grantedPermissions = grantedPermissions == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(grantedPermissions));
        for (String permission : grantedPermissions) {
            if (permission == null || permission.isBlank()) {
                throw new IllegalArgumentException("permissions must contain non-blank names");
            }
        }
        context = context == null ? RailContext.empty() : context;
    }

    /** Creates a request with no explicit permissions and an empty context. */
    public static ToolCallRequest of(String toolName, String arguments) {
        return new ToolCallRequest(toolName, arguments, Set.of(), RailContext.empty());
    }
}
