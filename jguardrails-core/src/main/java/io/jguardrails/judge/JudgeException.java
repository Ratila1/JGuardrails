package io.jguardrails.judge;

import io.jguardrails.core.GuardrailException;

/** Failure raised by an {@link EscalationJudge}. */
public class JudgeException extends GuardrailException {

    private final String code;

    public JudgeException(String code, String message) {
        super(message);
        this.code = code == null || code.isBlank() ? "judge-error" : code;
    }

    public JudgeException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code == null || code.isBlank() ? "judge-error" : code;
    }

    /** @return stable machine-readable failure code */
    public String getCode() {
        return code;
    }
}
