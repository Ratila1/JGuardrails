package io.jguardrails.benchmarks;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Binary detection metrics plus exact-action accuracy for a group of benchmark cases.
 *
 * <p>Positive means the action is {@code BLOCK} or {@code MODIFY}; negative means
 * {@code PASS}. Exact-action accuracy additionally distinguishes BLOCK from MODIFY.</p>
 *
 * @param cases         total cases
 * @param tp            expected positive and actual positive
 * @param fp            expected negative and actual positive
 * @param tn            expected negative and actual negative
 * @param fn            expected positive and actual negative
 * @param exactActions  cases whose actual action exactly equals the expected action
 */
public record ClassificationMetrics(
        long cases,
        long tp,
        long fp,
        long tn,
        long fn,
        long exactActions
) {

    public ClassificationMetrics {
        if (cases != tp + fp + tn + fn) {
            throw new IllegalArgumentException(
                    "cases must equal tp + fp + tn + fn (was " + cases + ")");
        }
        if (exactActions < 0 || exactActions > cases) {
            throw new IllegalArgumentException(
                    "exactActions must be between 0 and cases (was " + exactActions + ")");
        }
    }

    /** @return precision, or 0 when there are no predicted positives */
    public double precision() {
        long denominator = tp + fp;
        return denominator == 0 ? 0.0 : (double) tp / denominator;
    }

    /** @return recall, or 0 when there are no expected positives */
    public double recall() {
        long denominator = tp + fn;
        return denominator == 0 ? 0.0 : (double) tp / denominator;
    }

    /** @return F1 score, or 0 when precision and recall are both 0 */
    public double f1() {
        double precision = precision();
        double recall = recall();
        return precision + recall == 0 ? 0.0 : 2 * precision * recall / (precision + recall);
    }

    /** @return false-positive rate, or 0 when there are no expected negatives */
    public double falsePositiveRate() {
        long denominator = fp + tn;
        return denominator == 0 ? 0.0 : (double) fp / denominator;
    }

    /** @return false-negative rate, or 0 when there are no expected positives */
    public double falseNegativeRate() {
        long denominator = fn + tp;
        return denominator == 0 ? 0.0 : (double) fn / denominator;
    }

    /** @return binary accuracy, or 0 for an empty group */
    public double accuracy() {
        return cases == 0 ? 0.0 : (double) (tp + tn) / cases;
    }

    /** @return fraction of cases whose exact action matches the label */
    public double exactActionAccuracy() {
        return cases == 0 ? 0.0 : (double) exactActions / cases;
    }

    /** @return a stable JSON-friendly map of counts and derived metrics */
    public Map<String, Object> toMap() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cases", cases);
        result.put("tp", tp);
        result.put("fp", fp);
        result.put("tn", tn);
        result.put("fn", fn);
        result.put("exactActions", exactActions);
        result.put("precision", round(precision()));
        result.put("recall", round(recall()));
        result.put("f1", round(f1()));
        result.put("falsePositiveRate", round(falsePositiveRate()));
        result.put("falseNegativeRate", round(falseNegativeRate()));
        result.put("accuracy", round(accuracy()));
        result.put("exactActionAccuracy", round(exactActionAccuracy()));
        return result;
    }

    private static double round(double value) {
        return Math.round(value * 10_000.0) / 10_000.0;
    }
}
