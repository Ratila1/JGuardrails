package io.jguardrails.detectors.input.pii;

/**
 * Confidence class of a {@link PiiEntity}.
 *
 * <p><strong>STRONG</strong> entities carry an intrinsic checksum, format or credential shape
 * (email, Luhn/BIN-validated card, mod-97 validated IBAN, API key, JWT, private key, secret
 * assignment) and are masked wherever they appear, including inside URLs.</p>
 *
 * <p><strong>WEAK</strong> entities (phone, SSN, passport, date of birth, IP address) are
 * numerically ambiguous and are masked only with a confirming context or anchor. They are never
 * matched inside protected benign spans such as URLs, e-mail addresses, versions, unlabeled dates
 * and order/invoice/ticket references.</p>
 */
public enum PiiConfidence {
    /** Intrinsically identifying shape or checksum; no surrounding context required. */
    STRONG,
    /** Ambiguous format; requires supporting context or anchor and respects benign spans. */
    WEAK
}
