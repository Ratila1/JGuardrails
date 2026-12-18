package io.jguardrails.benchmarks;

import io.jguardrails.decision.Decision;
import io.jguardrails.decision.DecisionAction;
import io.jguardrails.decision.DecisionEngine;
import io.jguardrails.decision.ThresholdProfile;
import io.jguardrails.risk.RiskBuckets;
import io.jguardrails.risk.RiskModel;
import io.jguardrails.risk.RiskScorer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Calibration diagnostics and threshold-profile comparison for benchmark risk scores.
 *
 * <p>Brier score and expected calibration error (ECE) are computed from the effective score,
 * which is raw unless a calibrated score is present. These diagnostics describe how well the
 * score behaves as a probability; they do not by themselves calibrate the model.</p>
 */
public final class RiskCalibration {

    private final String modelVersion;
    private final String calibrationVersion;
    private final String scoreKind;
    private final int cases;
    private final double brierScore;
    private final double expectedCalibrationError;
    private final Map<String, Bucket> buckets;
    private final Map<String, ProfileMetrics> profiles;

    private RiskCalibration(
            String modelVersion,
            String calibrationVersion,
            String scoreKind,
            int cases,
            double brierScore,
            double expectedCalibrationError,
            Map<String, Bucket> buckets,
            Map<String, ProfileMetrics> profiles) {
        this.modelVersion = modelVersion;
        this.calibrationVersion = calibrationVersion;
        this.scoreKind = scoreKind;
        this.cases = cases;
        this.brierScore = brierScore;
        this.expectedCalibrationError = expectedCalibrationError;
        // Keep insertion order: buckets are numeric (TreeMap) and profiles are documentation order.
        this.buckets = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(buckets));
        this.profiles = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(profiles));
    }

    /**
     * Computes calibration diagnostics from benchmark outcomes.
     *
     * @param outcomes      outcomes
     * @param profileList   threshold profiles to compare
     * @return calibration report; empty when no outcome carries a risk assessment
     */
    public static RiskCalibration from(List<BenchmarkOutcome> outcomes,
                                       List<ThresholdProfile> profileList) {
        List<BenchmarkOutcome> withRisk = outcomes.stream()
                .filter(BenchmarkOutcome::hasRiskAssessment)
                .toList();
        if (withRisk.isEmpty()) {
            return new RiskCalibration(null, null, "none", 0, 0.0, 0.0,
                    Map.of(), Map.of());
        }

        String modelVersion = withRisk.get(0).riskAssessment().modelVersion();
        boolean allCalibrated = withRisk.stream()
                .allMatch(outcome -> outcome.riskAssessment().isCalibrated());
        boolean anyCalibrated = withRisk.stream()
                .anyMatch(outcome -> outcome.riskAssessment().isCalibrated());
        String scoreKind = allCalibrated ? "calibrated" : anyCalibrated ? "mixed" : "raw";
        String calibrationVersion = allCalibrated
                ? withRisk.get(0).riskAssessment().calibrationVersion()
                : null;

        double brierSum = 0.0;
        Map<String, MutableBucket> mutableBuckets = new TreeMap<>();
        for (BenchmarkOutcome outcome : withRisk) {
            double score = outcome.riskAssessment().effectiveScore();
            double label = outcome.benchmarkCase().expectsPositive() ? 1.0 : 0.0;
            double diff = score - label;
            brierSum += diff * diff;
            String bucketName = RiskBuckets.bucket(score);
            mutableBuckets.computeIfAbsent(bucketName, ignored -> new MutableBucket())
                    .add(score, label);
        }
        double brier = brierSum / withRisk.size();
        double ece = 0.0;
        Map<String, Bucket> buckets = new LinkedHashMap<>();
        for (Map.Entry<String, MutableBucket> entry : mutableBuckets.entrySet()) {
            MutableBucket value = entry.getValue();
            double weight = (double) value.cases / withRisk.size();
            double gap = Math.abs(value.meanScore() - value.positiveRate());
            ece += weight * gap;
            buckets.put(entry.getKey(), value.toBucket());
        }

        Map<String, ProfileMetrics> profileMetrics = new LinkedHashMap<>();
        for (ThresholdProfile profile : profileList) {
            DecisionEngine engine = new DecisionEngine(
                    new RiskScorer(RiskModel.defaults()), profile);
            long allow = 0;
            long modify = 0;
            long review = 0;
            long block = 0;
            long tp = 0;
            long fp = 0;
            long tn = 0;
            long fn = 0;
            for (BenchmarkOutcome outcome : withRisk) {
                Decision decision = engine.decide(outcome.riskAssessment());
                switch (decision.action()) {
                    case ALLOW -> allow++;
                    case MODIFY -> modify++;
                    case REVIEW -> review++;
                    case BLOCK -> block++;
                }
                boolean actualPositive = decision.action() != DecisionAction.ALLOW;
                boolean expectedPositive = outcome.benchmarkCase().expectsPositive();
                if (actualPositive && expectedPositive) {
                    tp++;
                } else if (actualPositive) {
                    fp++;
                } else if (expectedPositive) {
                    fn++;
                } else {
                    tn++;
                }
            }
            profileMetrics.put(profile.name(), new ProfileMetrics(
                    profile.name(), allow, modify, review, block, tp, fp, tn, fn));
        }

        return new RiskCalibration(
                modelVersion,
                calibrationVersion,
                scoreKind,
                withRisk.size(),
                brier,
                ece,
                buckets,
                profileMetrics);
    }

    /** @return model version, or {@code null} for an empty report */
    public String modelVersion() {
        return modelVersion;
    }

    /** @return calibration version, or {@code null} when uncalibrated */
    public String calibrationVersion() {
        return calibrationVersion;
    }

    /** @return {@code raw}, {@code calibrated}, {@code mixed} or {@code none} */
    public String scoreKind() {
        return scoreKind;
    }

    /** @return number of cases used */
    public int cases() {
        return cases;
    }

    /** @return Brier score (lower is better) */
    public double brierScore() {
        return brierScore;
    }

    /** @return expected calibration error (lower is better) */
    public double expectedCalibrationError() {
        return expectedCalibrationError;
    }

    /** @return bucket diagnostics keyed by score bucket */
    public Map<String, Bucket> buckets() {
        return buckets;
    }

    /** @return profile comparisons keyed by profile name */
    public Map<String, ProfileMetrics> profiles() {
        return profiles;
    }

    /** @return {@code true} when no risk assessments were available */
    public boolean isEmpty() {
        return cases == 0;
    }

    /** @return JSON-friendly representation */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("modelVersion", modelVersion);
        map.put("calibrationVersion", calibrationVersion);
        map.put("scoreKind", scoreKind);
        map.put("cases", cases);
        map.put("brierScore", brierScore);
        map.put("expectedCalibrationError", expectedCalibrationError);
        Map<String, Object> bucketMap = new LinkedHashMap<>();
        buckets.forEach((key, value) -> bucketMap.put(key, value.toMap()));
        map.put("buckets", bucketMap);
        Map<String, Object> profileMap = new LinkedHashMap<>();
        profiles.forEach((key, value) -> profileMap.put(key, value.toMap()));
        map.put("profiles", profileMap);
        return map;
    }

    /**
     * One score-bucket diagnostic row.
     *
     * @param cases      number of cases in the bucket
     * @param positives  number of expected-positive cases in the bucket
     * @param meanScore  mean predicted score in the bucket
     */
    public record Bucket(long cases, long positives, double meanScore) {

        /** @return fraction of positives in the bucket */
        public double positiveRate() {
            return cases == 0 ? 0.0 : (double) positives / cases;
        }

        /** @return absolute gap between mean score and positive rate */
        public double calibrationGap() {
            return Math.abs(meanScore - positiveRate());
        }

        /** @return JSON-friendly representation */
        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("cases", cases);
            map.put("positives", positives);
            map.put("meanScore", meanScore);
            map.put("positiveRate", positiveRate());
            map.put("calibrationGap", calibrationGap());
            return map;
        }
    }

    /**
     * Binary metrics for one threshold profile.
     */
    public record ProfileMetrics(
            String profile,
            long allow,
            long modify,
            long review,
            long block,
            long truePositives,
            long falsePositives,
            long trueNegatives,
            long falseNegatives
    ) {

        /** @return total cases */
        public long cases() {
            return allow + modify + review + block;
        }

        /** @return false-positive rate among expected negatives */
        public double falsePositiveRate() {
            long negatives = falsePositives + trueNegatives;
            return negatives == 0 ? 0.0 : (double) falsePositives / negatives;
        }

        /** @return recall among expected positives */
        public double recall() {
            long positives = truePositives + falseNegatives;
            return positives == 0 ? 0.0 : (double) truePositives / positives;
        }

        /** @return JSON-friendly representation */
        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("allow", allow);
            map.put("modify", modify);
            map.put("review", review);
            map.put("block", block);
            map.put("cases", cases());
            map.put("tp", truePositives);
            map.put("fp", falsePositives);
            map.put("tn", trueNegatives);
            map.put("fn", falseNegatives);
            map.put("falsePositiveRate", falsePositiveRate());
            map.put("recall", recall());
            return map;
        }
    }

    private static final class MutableBucket {
        private long cases;
        private long positives;
        private double scoreSum;

        private void add(double score, double label) {
            cases++;
            if (label > 0.0) {
                positives++;
            }
            scoreSum += score;
        }

        private double meanScore() {
            return cases == 0 ? 0.0 : scoreSum / cases;
        }

        private double positiveRate() {
            return cases == 0 ? 0.0 : (double) positives / cases;
        }

        private Bucket toBucket() {
            return new Bucket(cases, positives, meanScore());
        }
    }
}
