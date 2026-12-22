package io.jguardrails.benchmarks;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ClassificationMetrics")
class ClassificationMetricsTest {

    @Test
    @DisplayName("computes binary and exact-action metrics")
    void computesMetrics() {
        ClassificationMetrics metrics = new ClassificationMetrics(5, 2, 1, 1, 1, 3);

        assertThat(metrics.precision()).isEqualTo(2.0 / 3.0);
        assertThat(metrics.recall()).isEqualTo(2.0 / 3.0);
        assertThat(metrics.f1()).isEqualTo(2.0 / 3.0);
        assertThat(metrics.falsePositiveRate()).isEqualTo(1.0 / 2.0);
        assertThat(metrics.falseNegativeRate()).isEqualTo(1.0 / 3.0);
        assertThat(metrics.accuracy()).isEqualTo(3.0 / 5.0);
        assertThat(metrics.exactActionAccuracy()).isEqualTo(3.0 / 5.0);
    }

    @Test
    @DisplayName("returns zero for empty groups instead of NaN")
    void emptyGroup_returnsZero() {
        ClassificationMetrics metrics = new ClassificationMetrics(0, 0, 0, 0, 0, 0);

        assertThat(metrics.precision()).isZero();
        assertThat(metrics.recall()).isZero();
        assertThat(metrics.f1()).isZero();
        assertThat(metrics.falsePositiveRate()).isZero();
        assertThat(metrics.falseNegativeRate()).isZero();
        assertThat(metrics.accuracy()).isZero();
        assertThat(metrics.exactActionAccuracy()).isZero();
    }

    @Test
    @DisplayName("rejects counts that do not add up")
    void invalidCounts_rejected() {
        assertThatThrownBy(() -> new ClassificationMetrics(10, 1, 1, 1, 1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
