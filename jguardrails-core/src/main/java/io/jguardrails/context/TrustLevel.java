package io.jguardrails.context;

/**
 * Trust assigned to a piece of conversational context by the application.
 *
 * <p>Only the application may assign trust levels. Content itself never upgrades its trust
 * level, regardless of what the text claims.</p>
 */
public enum TrustLevel {
    /** Content supplied or verified by the application or a trusted backend system. */
    TRUSTED,
    /** Content originating from a user, a document, a model or an external tool. */
    UNTRUSTED
}
