package io.jguardrails.spring;

import io.jguardrails.audit.AuditLogger;
import io.jguardrails.audit.DefaultAuditLogger;
import io.jguardrails.config.GuardrailConfig;
import io.jguardrails.config.RailDefinition;
import io.jguardrails.config.YamlConfigLoader;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.metrics.DefaultMetrics;
import io.jguardrails.metrics.GuardrailMetrics;
import io.jguardrails.metrics.NoOpMetrics;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Spring Boot auto-configuration for JGuardrails.
 *
 * <p>Creates and registers a {@link GuardrailPipeline} bean and a {@link GuardrailAdvisor} when
 * {@code jguardrails.enabled=true} (the default). Configuration is validated at startup:
 * missing or malformed config, unknown rail types, unknown options and an empty pipeline all
 * fail unless {@code jguardrails.allow-empty=true} is set explicitly.</p>
 *
 * <p>Configure via {@code application.yml}:</p>
 * <pre>{@code
 * jguardrails:
 *   enabled: true
 *   config-path: classpath:guardrails.yml
 * }</pre>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "jguardrails", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(GuardrailProperties.class)
public class GuardrailAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(GuardrailAutoConfiguration.class);

    /**
     * Creates the default {@link GuardrailPipeline} bean from the YAML configuration.
     *
     * <p>A user-defined {@link AuditLogger} or {@link GuardrailMetrics} bean is used when present;
     * otherwise the defaults are constructed from the configuration.</p>
     *
     * @param properties          JGuardrails Spring properties
     * @param auditLoggerProvider optional custom audit logger
     * @param metricsProvider     optional custom metrics collector
     * @return configured pipeline
     */
    @Bean
    @ConditionalOnMissingBean
    public GuardrailPipeline guardrailPipeline(
            GuardrailProperties properties,
            ObjectProvider<AuditLogger> auditLoggerProvider,
            ObjectProvider<GuardrailMetrics> metricsProvider) {

        log.info("Initialising JGuardrails pipeline from config: {}", properties.getConfigPath());

        GuardrailConfig config = loadConfig(properties);
        validateConfig(config);

        GuardrailConfig.AuditConfig audit = config.getAudit() != null
                ? config.getAudit() : new GuardrailConfig.AuditConfig();
        GuardrailConfig.MetricsConfig metricsConfig = config.getMetrics() != null
                ? config.getMetrics() : new GuardrailConfig.MetricsConfig();

        // Validate the level even when a custom audit logger is supplied.
        DefaultAuditLogger defaultAuditLogger = new DefaultAuditLogger(audit.getLogLevel());
        AuditLogger auditLogger = auditLoggerProvider.getIfAvailable(() -> defaultAuditLogger);

        GuardrailMetrics metrics = metricsConfig.isEnabled()
                ? metricsProvider.getIfAvailable(DefaultMetrics::new)
                : new NoOpMetrics();

        PipelineBuilder builder = GuardrailPipeline.builder()
                .failOpen(config.isFailOpen())
                .blockedResponse(config.getBlockedResponse())
                .auditLogger(auditLogger)
                .auditEnabled(audit.isEnabled())
                .includeAuditText(audit.isIncludeOriginalText())
                .metrics(metrics);

        int activeRails = 0;
        List<RailDefinition> inputRails = config.getInputRails() != null
                ? config.getInputRails() : List.of();
        List<RailDefinition> outputRails = config.getOutputRails() != null
                ? config.getOutputRails() : List.of();

        for (RailDefinition railDef : inputRails) {
            activeRails += RailFactory.addInputRail(builder, railDef);
        }
        for (RailDefinition railDef : outputRails) {
            activeRails += RailFactory.addOutputRail(builder, railDef);
        }

        if (activeRails == 0 && !properties.isAllowEmpty()) {
            throw new GuardrailException(
                    "JGuardrails configuration contains no enabled rails. "
                    + "Add rails or set jguardrails.allow-empty=true explicitly.");
        }

        return builder.build();
    }

    /**
     * Creates the default {@link GuardrailAdvisor} bean.
     *
     * @param pipeline the guardrail pipeline
     * @return the advisor
     */
    @Bean
    @ConditionalOnMissingBean
    public GuardrailAdvisor guardrailAdvisor(GuardrailPipeline pipeline) {
        return new GuardrailAdvisor(pipeline);
    }

    private void validateConfig(GuardrailConfig config) {
        if (config.getLlmJudge() != null) {
            throw new GuardrailException(
                    "jguardrails.llm-judge is not implemented in this release; remove it from the configuration");
        }
        String failStrategy = config.getFailStrategy();
        if (!"closed".equalsIgnoreCase(failStrategy) && !"open".equalsIgnoreCase(failStrategy)) {
            throw new GuardrailException(
                    "Invalid fail-strategy '" + failStrategy + "'. Supported values: closed, open");
        }
        if (config.getBlockedResponse() == null || config.getBlockedResponse().isBlank()) {
            throw new GuardrailException("jguardrails.blocked-response must not be blank");
        }
    }

    private GuardrailConfig loadConfig(GuardrailProperties properties) {
        String configPath = properties.getConfigPath();
        if (configPath == null || configPath.isBlank()) {
            if (properties.isAllowEmpty()) {
                log.warn("JGuardrails config-path is blank; starting with empty pipeline because allow-empty=true");
                return new GuardrailConfig();
            }
            throw new GuardrailException(
                    "JGuardrails config-path must not be blank. "
                    + "Set jguardrails.config-path or explicitly enable jguardrails.allow-empty.");
        }

        Resource resource;
        if (configPath.startsWith("classpath:")) {
            resource = new ClassPathResource(configPath.substring("classpath:".length()));
        } else if (configPath.startsWith("file:")) {
            resource = new FileSystemResource(configPath.substring("file:".length()));
        } else {
            resource = new ClassPathResource(configPath);
        }

        if (!resource.exists()) {
            if (properties.isAllowEmpty()) {
                log.warn("JGuardrails config not found at '{}'; starting with empty pipeline because allow-empty=true",
                        configPath);
                return new GuardrailConfig();
            }
            throw new GuardrailException(
                    "JGuardrails config not found at '" + configPath
                    + "'. Add the file or set jguardrails.allow-empty=true explicitly.");
        }

        try (InputStream is = resource.getInputStream()) {
            return YamlConfigLoader.loadFromStream(is);
        } catch (IOException e) {
            throw new GuardrailException(
                    "Failed to read JGuardrails config from '" + configPath + "'", e);
        }
    }
}
