package io.jguardrails.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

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

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getConfigPath() { return configPath; }
    public void setConfigPath(String configPath) { this.configPath = configPath; }

    public boolean isAllowEmpty() { return allowEmpty; }
    public void setAllowEmpty(boolean allowEmpty) { this.allowEmpty = allowEmpty; }
}
