package io.jguardrails.detectors.input.pii;

import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailMode;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ReversiblePiiAdapterSupport adapter policy")
class ReversiblePiiAdapterSupportTest {

    private static final RailContext SESSION = RailContext.builder()
            .sessionId("session-1").userId("user-1").build();

    @Test
    @DisplayName("secret entities are classified and rejected from automatic allow-lists")
    void secretEntitiesAreRejected() {
        List<PiiEntity> secrets = List.of(PiiEntity.API_KEY, PiiEntity.JWT,
                PiiEntity.PRIVATE_KEY, PiiEntity.SECRET_ASSIGNMENT);
        assertThat(PiiEntity.values())
                .filteredOn(PiiEntity::isSecret)
                .containsExactlyInAnyOrderElementsOf(secrets);
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(ReversiblePiiMasker.builder().build())
                .build();
        for (PiiEntity secret : secrets) {
            assertThatThrownBy(() -> new ReversiblePiiAdapterSupport(pipeline, Set.of(secret)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("never restores secret entities")
                    .hasMessageContaining(secret.name());
        }
    }

    @Test
    @DisplayName("null allow-list means empty and null element is rejected")
    void allowListValidation() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();
        assertThat(new ReversiblePiiAdapterSupport(pipeline, null).allowedEntities()).isEmpty();
        assertThatThrownBy(() -> new ReversiblePiiAdapterSupport(
                pipeline, Arrays.asList(PiiEntity.EMAIL, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not contain null");
    }

    @Test
    @DisplayName("empty allow-list and missing session policy")
    void emptyAllowListAndSessionPolicy() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL, PiiEntity.PHONE)
                .build();
        GuardrailPipeline reversiblePipeline = GuardrailPipeline.builder()
                .addInputRail(masker)
                .build();
        ReversiblePiiAdapterSupport support =
                new ReversiblePiiAdapterSupport(reversiblePipeline, Set.of());
        assertThat(support.hasReversibleMaskers()).isTrue();
        assertThat(support.isSessionMissing(SESSION)).isFalse();
        assertThat(support.isSessionMissing(RailContext.empty())).isTrue();
        assertThat(support.isSessionMissing(
                RailContext.builder().sessionId("   ").build())).isTrue();

        RailContext context = RailContext.builder().sessionId("session-1").build();
        String tokenized = masker.process("alice@example.com +1 555 010 1234", context).text();
        ReversiblePiiAdapterSupport restoring =
                new ReversiblePiiAdapterSupport(reversiblePipeline, Set.of(PiiEntity.EMAIL));
        assertThat(restoring.reidentify(tokenized, context))
                .contains("alice@example.com")
                .contains("<PHONE_2>");
        assertThat(support.reidentify(tokenized, context)).isEqualTo(tokenized);
        assertThatThrownBy(() -> support.reidentify(tokenized, RailContext.empty()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sessionId");
    }

    @Test
    @DisplayName("monitor-mode reversible masker does not block modify or require a session")
    void monitorModeReversibleMaskerDoesNotParticipate() {
        ReversiblePiiMasker masker = ReversiblePiiMasker.builder()
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(masker, RailMode.MONITOR)
                .build();
        ReversiblePiiAdapterSupport support =
                new ReversiblePiiAdapterSupport(pipeline, Set.of(PiiEntity.EMAIL));

        assertThat(support.hasReversibleMaskers()).isFalse();
        assertThat(support.isSessionMissing(RailContext.empty())).isFalse();
        assertThat(support.reidentify("Contact <EMAIL_1>", RailContext.empty()))
                .isEqualTo("Contact <EMAIL_1>");
        PipelineExecutionResult result =
                pipeline.processInput("Email alice@example.com", RailContext.empty());
        assertThat(result.isStopped()).isFalse();
        assertThat(result.getText()).isEqualTo("Email alice@example.com");
    }

    @Test
    @DisplayName("only enforce-mode reversible maskers require a session")
    void onlyEnforceModeMaskersRequireSession() {
        ReversiblePiiMasker monitor = ReversiblePiiMasker.builder()
                .name("monitor-masker")
                .entities(PiiEntity.EMAIL)
                .build();
        ReversiblePiiMasker enforce = ReversiblePiiMasker.builder()
                .name("enforce-masker")
                .entities(PiiEntity.EMAIL)
                .build();
        GuardrailPipeline pipeline = GuardrailPipeline.builder()
                .addInputRail(monitor, RailMode.MONITOR)
                .addInputRail(enforce, RailMode.ENFORCE)
                .build();
        ReversiblePiiAdapterSupport support =
                new ReversiblePiiAdapterSupport(pipeline, Set.of(PiiEntity.EMAIL));

        assertThat(support.hasReversibleMaskers()).isTrue();
        assertThat(support.isSessionMissing(RailContext.empty())).isTrue();
        assertThat(support.isSessionMissing(SESSION)).isFalse();

        RailContext session = RailContext.builder().sessionId("session-1").build();
        String tokenized = enforce.process("Email alice@example.com", session).text();
        assertThat(support.reidentify(tokenized, session)).contains("alice@example.com");
    }

    @Test
    @DisplayName("pipelines without reversible maskers do not require a session")
    void pipelineWithoutMaskerDoesNotRequireSession() {
        GuardrailPipeline pipeline = GuardrailPipeline.builder().build();
        ReversiblePiiAdapterSupport support =
                new ReversiblePiiAdapterSupport(pipeline, Set.of(PiiEntity.EMAIL));
        assertThat(support.hasReversibleMaskers()).isFalse();
        assertThat(support.isSessionMissing(RailContext.empty())).isFalse();
        assertThat(support.reidentify("<EMAIL_1>", RailContext.empty())).isEqualTo("<EMAIL_1>");
    }
}
