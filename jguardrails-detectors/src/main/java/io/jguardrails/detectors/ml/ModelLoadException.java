package io.jguardrails.detectors.ml;

/**
 * Thrown when an embedded linear model resource is missing, corrupt, truncated,
 * has an unsupported format, or does not match its pinned SHA-256 digest.
 */
public final class ModelLoadException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ModelLoadException(String message) {
        super(message);
    }

    public ModelLoadException(String message, Throwable cause) {
        super(message, cause);
    }
}
