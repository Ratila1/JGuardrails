package io.jguardrails.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Spring Boot configuration properties for JGuardrails auto-configuration.
 *
 * <p>Configure via {@code application.yml}:</p>
 * <pre>{@code
 * jguardrails:
 *   enabled: true
 *   config-path: classpath:guardrails.yml
 * }</pre>
 */
@ConfigurationProperties(prefix = "jguardrails")
public class GuardrailProperties {

    /** Whether JGuardrails auto-configuration is enabled. Default: {@code true}. */
    private boolean enabled = true;

    /**
     * Path to the guardrails YAML configuration file.
     * Supports {@code classpath:} and {@code file:} prefixes.
     */
    private String configPath = "classpath:guardrails.yml";

    /**
     * Allows starting with an empty pipeline when the configuration file is missing or contains
     * no enabled rails. Disabled by default so a misconfiguration cannot silently remove all
     * protection.
     */
    private boolean allowEmpty;

    /**
     * Streaming guard mode: {@code buffered} (default) collects chunks, validates the full
     * response and emits one safe response; {@code reject} refuses streaming before calling the
     * model.
     */
    private String streaming = "buffered";

    /** Maximum response characters buffered in {@code streaming=buffered} mode. */
    private int streamingMaxChars = 100_000;

    /** Whether system messages are guarded by auto-configured advisors. */
    private boolean guardSystemMessages;

    /** Behaviour when guardrails stop a request: {@code respond} (default) or {@code throw}. */
    private String onBlock = "respond";

    /**
     * Explicit allow-list of PII entity types that adapters may restore in model responses
     * after output rails. Empty by default (placeholders stay masked). Secret entities
     * ({@code API_KEY}, {@code JWT}, {@code PRIVATE_KEY}, {@code SECRET_ASSIGNMENT}) are
     * rejected at startup.
     */
    private List<String> reidentifyEntities = new ArrayList<>();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getConfigPath() { return configPath; }
    public void setConfigPath(String configPath) { this.configPath = configPath; }

    public boolean isAllowEmpty() { return allowEmpty; }
    public void setAllowEmpty(boolean allowEmpty) { this.allowEmpty = allowEmpty; }

    public String getStreaming() { return streaming; }
    public void setStreaming(String streaming) { this.streaming = streaming; }

    public int getStreamingMaxChars() { return streamingMaxChars; }
    public void setStreamingMaxChars(int streamingMaxChars) {
        this.streamingMaxChars = streamingMaxChars;
    }

    public boolean isGuardSystemMessages() { return guardSystemMessages; }
    public void setGuardSystemMessages(boolean guardSystemMessages) {
        this.guardSystemMessages = guardSystemMessages;
    }

    public String getOnBlock() { return onBlock; }
    public void setOnBlock(String onBlock) { this.onBlock = onBlock; }

    public List<String> getReidentifyEntities() { return reidentifyEntities; }
    public void setReidentifyEntities(List<String> reidentifyEntities) {
        this.reidentifyEntities = reidentifyEntities == null
                ? new ArrayList<>() : new ArrayList<>(reidentifyEntities);
    }
}
