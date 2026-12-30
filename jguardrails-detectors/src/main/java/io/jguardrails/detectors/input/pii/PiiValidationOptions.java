package io.jguardrails.detectors.input.pii;

/**
 * Runtime switches for post-2.1.2 PII validation behavior changes.
 *
 * <p>All flags default to the current behavior. Setting a flag to {@code false} restores the
 * corresponding 2.1.2 rule behavior for applications that need a controlled upgrade.</p>
 */
record PiiValidationOptions(
        boolean dateLikePhoneMasking,
        boolean trailingDelimiterIsolation,
        boolean russianCodeSecretContext
) {
    static final PiiValidationOptions DEFAULTS =
            new PiiValidationOptions(true, true, true);
}
