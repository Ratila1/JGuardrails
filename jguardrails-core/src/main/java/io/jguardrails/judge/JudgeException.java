package io.jguardrails.judge;

import io.jguardrails.core.GuardrailException;

/** Failure raised by an {@link EscalationJudge}. */
public class JudgeException extends GuardrailException {

    private final String code;
    private final String errorType;
    private final Integer httpStatus;
    private final Long durationMs;

    public JudgeException(String code, String message) {
        super(message);
        this.code = code == null || code.isBlank() ? "judge-error" : code;
        this.errorType = null;
        this.httpStatus = null;
        this.durationMs = null;
    }

    public JudgeException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code == null || code.isBlank() ? "judge-error" : code;
        this.errorType = null;
        this.httpStatus = null;
        this.durationMs = null;
    }

    public JudgeException(String code, String message, Throwable cause,
                          String errorType, Integer httpStatus, Long durationMs) {
        super(message, cause);
        this.code = code == null || code.isBlank() ? "judge-error" : code;
        this.errorType = errorType == null || errorType.isBlank() ? null : errorType;
        this.httpStatus = httpStatus;
        this.durationMs = durationMs;
    }

    /** @return stable machine-readable failure code */
    public String getCode() {
        return code;
    }

    /** @return exception type of the failed provider call, when known */
    public String getErrorType() {
        return errorType;
    }

    /** @return HTTP status returned by the provider, when available */
    public Integer getHttpStatus() {
        return httpStatus;
    }

    /** @return duration of the failed provider call in milliseconds, when available */
    public Long getDurationMs() {
        return durationMs;
    }
}
