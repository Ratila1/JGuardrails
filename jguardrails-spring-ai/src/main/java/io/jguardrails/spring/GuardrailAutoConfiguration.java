package io.jguardrails.spring;

import io.jguardrails.audit.AuditLogger;
import io.jguardrails.audit.DefaultAuditLogger;
import io.jguardrails.config.GuardrailConfig;
import io.jguardrails.config.RailDefinition;
import io.jguardrails.config.YamlConfigLoader;
import io.jguardrails.core.GuardrailException;
import io.jguardrails.core.OnBlock;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.decision.ThresholdProfile;
import io.jguardrails.decision.ThresholdProfileRegistry;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.rag.RagContextGuard;
import io.jguardrails.llm.LlmJudgeFactory;
import io.jguardrails.metrics.DefaultMetrics;
import io.jguardrails.metrics.GuardrailMetrics;
import io.jguardrails.metrics.NoOpMetrics;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineBuilder;
import io.jguardrails.policy.PolicyBundleRegistry;
import io.jguardrails.policy.PolicyLoader;
import io.jguardrails.policy.PolicySet;
import io.jguardrails.policy.Slf4jPolicyAuditLogger;
import io.jguardrails.tool.ToolCallGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientCustomizer;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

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
@ConditionalOnClass(name = {
        "org.springframework.ai.chat.client.ChatClient$Builder",
        "org.springframework.ai.chat.client.advisor.api.CallAdvisor",
        "org.springframework.ai.chat.client.advisor.api.StreamAdvisor"
})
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
     * @param properties               JGuardrails Spring properties
     * @param auditLoggerProvider      optional custom audit logger
     * @param metricsProvider          optional custom metrics collector
     * @param contextFactoryProvider   optional application context factory
     * @return configured pipeline
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    public GuardrailPipeline guardrailPipeline(
            GuardrailProperties properties,
            ObjectProvider<AuditLogger> auditLoggerProvider,
            ObjectProvider<GuardrailMetrics> metricsProvider,
            ObjectProvider<GuardrailContextFactory> contextFactoryProvider) {

        log.info("Initialising JGuardrails pipeline from config: {}", properties.getConfigPath());

        GuardrailConfig config = loadConfig(properties);
        validateConfig(config);
        buildToolGuardConfig(config);
        ThresholdProfileRegistry thresholdProfiles = buildThresholdProfiles(config);
        ThresholdProfile defaultProfile = resolveDefaultProfile(config, thresholdProfiles);
        PolicyEngineSetup policySetup = loadPolicySetup(config, thresholdProfiles);
        LlmJudgeFactory.Result llmJudge = config.getLlmJudge() != null
                ? LlmJudgeFactory.create(config.getLlmJudge())
                : null;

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
                .thresholdProfile(defaultProfile)
                .thresholdProfiles(thresholdProfiles)
                .metrics(metrics);

        if (policySetup != null) {
            if (policySetup.bundles() != null) {
                builder.policyBundles(policySetup.bundles());
            } else if (policySetup.policySet() != null) {
                builder.policy(policySetup.policySet());
            }
        }

        int activeRails = 0;
        List<RailDefinition> inputRails = config.getInputRails() != null
                ? config.getInputRails() : List.of();
        List<RailDefinition> outputRails = config.getOutputRails() != null
                ? config.getOutputRails() : List.of();
        List<String> activeRailNames = new ArrayList<>();

        for (RailDefinition railDef : inputRails) {
            int added = RailFactory.addInputRail(builder, railDef);
            if (added > 0) {
                activeRails += added;
                activeRailNames.add(railLabel(railDef));
            }
        }
        for (RailDefinition railDef : outputRails) {
            int added = RailFactory.addOutputRail(builder, railDef);
            if (added > 0) {
                activeRails += added;
                activeRailNames.add(railLabel(railDef));
            }
        }

        if (activeRails == 0 && !properties.isAllowEmpty()) {
            throw new GuardrailException(
                    "JGuardrails configuration contains no enabled rails. "
                    + "Add rails or set jguardrails.allow-empty=true explicitly.");
        }

        if (activeRailNames.stream().anyMatch(name -> name.startsWith("reversible-pii-mask"))
                && contextFactoryProvider.getIfAvailable() == null) {
            throw new GuardrailException(
                    "ReversiblePiiMasker requires a GuardrailContextFactory bean that supplies "
                    + "sessionId, userId and tenant from the application. Register a "
                    + "GuardrailContextFactory bean or remove the reversible-pii-masker rail.");
        }

        if (llmJudge != null) {
            builder.escalationJudge(llmJudge.judge(), llmJudge.config());
        }

        GuardrailPipeline pipeline = builder.build();
        String startupEvent = "JGuardrails pipeline started: activeRails=" + activeRailNames
                + ", failOpen=" + config.isFailOpen();
        if (config.isFailOpen()) {
            log.warn(startupEvent);
        } else {
            log.info(startupEvent);
        }
        return pipeline;
    }

    private static String railLabel(RailDefinition definition) {
        String type = definition.getType().trim();
        RailMode mode = RailFactory.modeOf(definition);
        return type + "(" + mode.name().toLowerCase(Locale.ROOT) + ")";
    }

    /**
     * Creates the tool-call guard bean from YAML configured under {@code jguardrails.tool-guard}.
     * Without explicit configuration the safe default denies unknown tools.
     *
     * @param pipeline   guardrail pipeline used for argument/result scanning
     * @param properties JGuardrails properties locating the YAML configuration
     * @return tool-call guard
     */
    @Bean
    @ConditionalOnMissingBean
    public ToolCallGuard toolCallGuard(GuardrailPipeline pipeline,
                                       GuardrailProperties properties) {
        GuardrailConfig config = loadConfig(properties);
        return new ToolCallGuard(buildToolGuardConfig(config), pipeline);
    }

    /**
     * Creates the RAG retrieved-document guard bean from YAML configured under
     * {@code jguardrails.rag-guard}. Accepted documents are forced untrusted by default.
     *
     * @param pipeline   guardrail pipeline used to scan documents
     * @param properties JGuardrails properties locating the YAML configuration
     * @return RAG context guard
     */
    @Bean
    @ConditionalOnMissingBean
    public RagContextGuard ragContextGuard(GuardrailPipeline pipeline,
                                           GuardrailProperties properties) {
        GuardrailConfig config = loadConfig(properties);
        GuardrailConfig.RagGuardConfig rag = config.getRagGuard();
        boolean forceUntrusted = rag == null || rag.isForceUntrusted();
        return new RagContextGuard(pipeline, forceUntrusted);
    }

    private io.jguardrails.tool.ToolGuardConfig buildToolGuardConfig(GuardrailConfig config) {
        GuardrailConfig.ToolGuardConfig settings = config.getToolGuard();
        io.jguardrails.tool.ToolGuardConfig.Builder builder =
                io.jguardrails.tool.ToolGuardConfig.builder();
        if (settings == null) {
            return builder.build();
        }
        try {
            if (settings.getAllowedTools() != null) {
                for (String tool : settings.getAllowedTools()) {
                    builder.allowTool(tool);
                }
            }
            if (settings.getDeniedTools() != null) {
                for (String tool : settings.getDeniedTools()) {
                    builder.denyTool(tool);
                }
            }
            if (settings.getRequiredPermissions() != null) {
                for (var entry : settings.getRequiredPermissions().entrySet()) {
                    if (entry.getKey() == null || entry.getKey().isBlank()
                            || entry.getValue() == null || entry.getValue().isEmpty()) {
                        throw new GuardrailException(
                                "tool-guard.required-permissions requires non-blank tool and "
                                        + "at least one permission");
                    }
                    for (String permission : entry.getValue()) {
                        builder.requirePermission(entry.getKey(), permission);
                    }
                }
            }
            builder.denyUnknownTools(settings.isDenyUnknownTools());
            builder.maxArgumentChars(settings.getMaxArgumentChars());
            return builder.build();
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new GuardrailException("Invalid tool-guard configuration: " + e.getMessage());
        }
    }

    /**
     * Creates the default {@link GuardrailAdvisor} bean, using an optional application
     * {@code Function<ChatClientRequest, RailContext>} bean as the shared context factory and
     * {@code jguardrails.guard-system-messages}.
     *
     * @param pipeline                the guardrail pipeline
     * @param properties              JGuardrails Spring properties
     * @param contextFactoryProvider  optional context factory bean
     * @return the advisor
     */
    @Bean
    @ConditionalOnMissingBean
    public GuardrailAdvisor guardrailAdvisor(
            GuardrailPipeline pipeline,
            GuardrailProperties properties,
            ObjectProvider<GuardrailContextFactory> guardrailContextFactoryProvider,
            ObjectProvider<Function<ChatClientRequest, RailContext>> contextFactoryProvider) {
        GuardrailContextFactory guardrailContextFactory =
                guardrailContextFactoryProvider.getIfAvailable();
        Function<ChatClientRequest, RailContext> contextFactory = guardrailContextFactory != null
                ? guardrailContextFactory
                : contextFactoryProvider.getIfAvailable();
        Set<PiiEntity> reidentifyEntities =
                RailFactory.parseReidentifyEntities(properties.getReidentifyEntities());
        return new GuardrailAdvisor(pipeline, 0, contextFactory,
                properties.isGuardSystemMessages(), resolveOnBlock(properties),
                reidentifyEntities);
    }

    private static OnBlock resolveOnBlock(GuardrailProperties properties) {
        try {
            return OnBlock.parse(properties.getOnBlock());
        } catch (IllegalArgumentException e) {
            throw new GuardrailException(e.getMessage());
        }
    }

    /**
     * Creates the streaming advisor using {@code jguardrails.streaming} ({@code buffered} by
     * default, or {@code reject}), {@code jguardrails.streaming-max-chars}, and the same
     * {@code contextFactory} and {@code guardSystemMessages} configuration as the blocking
     * {@link GuardrailAdvisor}.
     *
     * @param pipeline          guardrail pipeline
     * @param properties        JGuardrails Spring properties
     * @param guardrailAdvisor  the configured blocking advisor
     * @return streaming advisor
     */
    @Bean
    @ConditionalOnMissingBean
    public GuardrailStreamAroundAdvisor guardrailStreamAroundAdvisor(
            GuardrailPipeline pipeline,
            GuardrailProperties properties,
            GuardrailAdvisor guardrailAdvisor) {
        return new GuardrailStreamAroundAdvisor(pipeline, 0,
                properties.getStreaming(), properties.getStreamingMaxChars(),
                guardrailAdvisor.contextFactory(), guardrailAdvisor.guardSystemMessages(),
                guardrailAdvisor.onBlock(), guardrailAdvisor.reidentifyEntities());
    }

    /**
     * Registers both blocking and streaming-refusal advisors on Spring AI's auto-configured
     * {@code ChatClient.Builder}. Without this customizer, merely declaring the advisor beans
     * would not attach them to a {@code ChatClient}.
     *
     * @param guardrailAdvisor blocking advisor
     * @param streamAdvisor    streaming refusal advisor
     * @return ChatClient customizer
     */
    @Bean
    public ChatClientCustomizer guardrailChatClientCustomizer(
            GuardrailAdvisor guardrailAdvisor,
            GuardrailStreamAroundAdvisor streamAdvisor) {
        return builder -> builder.defaultAdvisors(guardrailAdvisor, streamAdvisor);
    }

    private void validateConfig(GuardrailConfig config) {
        if (config.getFailStrategy() == null) {
            throw new GuardrailException("fail-strategy must not be null");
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

    private ThresholdProfileRegistry buildThresholdProfiles(GuardrailConfig config) {
        ThresholdProfileRegistry.Builder builder = ThresholdProfileRegistry.builder();
        if (config.getThresholdProfiles() != null) {
            for (var entry : config.getThresholdProfiles().entrySet()) {
                String name = entry.getKey();
                GuardrailConfig.ThresholdProfileConfig profile = entry.getValue();
                if (name == null || name.isBlank() || profile == null
                        || profile.getAllowBelow() == null || profile.getBlockFrom() == null) {
                    throw new GuardrailException(
                            "threshold-profiles entries require a name, allow-below and block-from");
                }
                try {
                    builder.register(new ThresholdProfile(name, profile.getAllowBelow(),
                            profile.getBlockFrom()));
                } catch (IllegalArgumentException e) {
                    throw new GuardrailException(
                            "Invalid threshold profile '" + name + "': " + e.getMessage());
                }
            }
        }
        return builder.build();
    }

    private ThresholdProfile resolveDefaultProfile(GuardrailConfig config,
                                                   ThresholdProfileRegistry registry) {
        String name = config.getThresholdProfile() == null
                ? "balanced" : config.getThresholdProfile().trim();
        return registry.byName(name).orElseThrow(() -> new GuardrailException(
                "Unknown threshold profile '" + name + "'. Supported profiles: "
                        + registry.names()));
    }

    private PolicyEngineSetup loadPolicySetup(GuardrailConfig config,
                                              ThresholdProfileRegistry profiles) {
        GuardrailConfig.PolicyConfig policyConfig = config.getPolicy();
        if (policyConfig == null) {
            return null;
        }
        String defaultPath = policyConfig.getPath();
        if (defaultPath == null || defaultPath.isBlank()) {
            throw new GuardrailException(
                    "jguardrails.policy.path is required when policy is configured");
        }
        PolicyBundleRegistry.Builder registryBuilder = PolicyBundleRegistry.builder()
                .auditLogger(new Slf4jPolicyAuditLogger());
        registryBuilder.defaultBundle("default", loadPolicy(defaultPath, profiles));
        boolean hasTenants = policyConfig.getTenantPaths() != null
                && !policyConfig.getTenantPaths().isEmpty();
        if (hasTenants) {
            for (var entry : policyConfig.getTenantPaths().entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank()
                        || entry.getValue() == null || entry.getValue().isBlank()) {
                    throw new GuardrailException(
                            "jguardrails.policy.tenant-paths requires non-blank tenant and path");
                }
                registryBuilder.tenantBundle(entry.getKey().trim(), entry.getKey().trim(),
                        loadPolicy(entry.getValue().trim(), profiles));
            }
            return new PolicyEngineSetup(null, registryBuilder.build());
        }
        PolicySet policySet = loadPolicy(defaultPath, profiles);
        return new PolicyEngineSetup(policySet, null);
    }

    private PolicySet loadPolicy(String location, ThresholdProfileRegistry profiles) {
        Resource resource = resolveResource(location);
        if (!resource.exists()) {
            throw new GuardrailException("Policy resource not found at '" + location + "'");
        }
        try (InputStream stream = resource.getInputStream()) {
            return PolicyLoader.loadFromStream(stream, profiles);
        } catch (IOException e) {
            throw new GuardrailException("Failed to read policy resource '" + location + "'", e);
        }
    }

    private Resource resolveResource(String location) {
        if (location.startsWith("classpath:")) {
            return new ClassPathResource(location.substring("classpath:".length()));
        }
        if (location.startsWith("file:")) {
            return new FileSystemResource(location.substring("file:".length()));
        }
        return new ClassPathResource(location);
    }

    private record PolicyEngineSetup(PolicySet policySet, PolicyBundleRegistry bundles) {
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
