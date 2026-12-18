package io.jguardrails.risk;

import io.jguardrails.signal.Severity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RiskBuckets")
class RiskBucketsTest {

    @Test
    @DisplayName("maps scores to ten stable buckets")
    void mapsScoreBuckets() {
        assertThat(RiskBuckets.bucket(0.0)).isEqualTo("0.0-0.1");
        assertThat(RiskBuckets.bucket(0.0999)).isEqualTo("0.0-0.1");
        assertThat(RiskBuckets.bucket(0.1)).isEqualTo("0.1-0.2");
        assertThat(RiskBuckets.bucket(0.3)).isEqualTo("0.3-0.4");
        assertThat(RiskBuckets.bucket(0.999)).isEqualTo("0.9-1.0");
        assertThat(RiskBuckets.bucket(1.0)).isEqualTo("0.9-1.0");
    }

    @Test
    @DisplayName("clamps out-of-range scores")
    void clampsScores() {
        assertThat(RiskBuckets.bucket(-1.0)).isEqualTo("0.0-0.1");
        assertThat(RiskBuckets.bucket(2.0)).isEqualTo("0.9-1.0");
    }

    @Test
    @DisplayName("rejects non-finite scores")
    void rejectsNonFinite() {
        assertThatThrownBy(() -> RiskBuckets.bucket(Double.NaN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RiskBuckets.bucket(Double.POSITIVE_INFINITY))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
