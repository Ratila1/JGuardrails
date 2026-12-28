package io.jguardrails.spring;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Guardrail startup observability")
class GuardrailStartupObservabilityTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(GuardrailAutoConfiguration.class));

    @Test
    @DisplayName("startup event logs active rails, modes and failOpen at INFO when fail-closed")
    void startupEventListsRailsModesAndFailClosed() {
        ListAppender<ILoggingEvent> appender = attachAppender();
        try {
            runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-test.yml")
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        List<ILoggingEvent> events = startupEvents(appender);
                        assertThat(events).singleElement().satisfies(event -> {
                            assertThat(event.getLevel()).isEqualTo(Level.INFO);
                            assertThat(event.getFormattedMessage())
                                    .contains("input-length(enforce)")
                                    .contains("jailbreak-detect(enforce)")
                                    .contains("pii-mask(enforce)")
                                    .contains("topic-filter(enforce)")
                                    .contains("toxicity-check(enforce)")
                                    .contains("output-pii-scan(enforce)")
                                    .contains("output-length(enforce)")
                                    .contains("failOpen=false");
                        });
                    });
        } finally {
            detachAppender(appender);
        }
    }

    @Test
    @DisplayName("startup event logs active rails, modes and failOpen at WARN when fail-open")
    void startupEventWarnsWhenFailOpen() {
        ListAppender<ILoggingEvent> appender = attachAppender();
        try {
            runner.withPropertyValues("jguardrails.config-path=classpath:guardrails-fail-open.yml")
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        List<ILoggingEvent> events = startupEvents(appender);
                        assertThat(events).singleElement().satisfies(event -> {
                            assertThat(event.getLevel()).isEqualTo(Level.WARN);
                            assertThat(event.getFormattedMessage())
                                    .contains("input-length(monitor)")
                                    .contains("failOpen=true");
                        });
                    });
        } finally {
            detachAppender(appender);
        }
    }

    private static ListAppender<ILoggingEvent> attachAppender() {
        Logger logger = (Logger) LoggerFactory.getLogger(GuardrailAutoConfiguration.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        return appender;
    }

    private static void detachAppender(ListAppender<ILoggingEvent> appender) {
        Logger logger = (Logger) LoggerFactory.getLogger(GuardrailAutoConfiguration.class);
        logger.detachAppender(appender);
        appender.stop();
    }

    private static List<ILoggingEvent> startupEvents(ListAppender<ILoggingEvent> appender) {
        return List.copyOf(appender.list).stream()
                .filter(event -> event.getFormattedMessage().contains("pipeline started"))
                .toList();
    }
}
