package io.jguardrails.stage;

/** Pipeline phase a stage operates in. */
public enum StagePhase {
    /** Input text before it reaches the LLM. */
    INPUT,
    /** LLM output before it reaches the user. */
    OUTPUT
}
