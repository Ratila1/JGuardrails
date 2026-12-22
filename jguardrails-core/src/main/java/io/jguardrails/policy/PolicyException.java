package io.jguardrails.policy;

import io.jguardrails.core.GuardrailException;

/**
 * Raised when a policy document cannot be loaded, validated or evaluated.
 *
 * <p>Policy configuration errors are fail-closed: an unknown fact, operator, field, profile or a
 * conflicting rule is rejected rather than silently ignored.</p>
 */
public class PolicyException extends GuardrailException {

    /**
     * Creates a policy exception.
     *
     * @param message error description
     */
    public PolicyException(String message) {
        super(message);
    }

    /**
     * Creates a policy exception.
     *
     * @param message error description
     * @param cause   underlying cause
     */
    public PolicyException(String message, Throwable cause) {
        super(message, cause);
    }
}
