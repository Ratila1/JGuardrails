package io.jguardrails.detectors.ml;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

/**
 * Registry and fail-fast loader for the bundled ML linear models and their validation-calibrated
 * thresholds. Model resources are immutable JAR resources verified by pinned SHA-256 on load.
 */
public final class MlModels {

    /** Classpath path to the embedded jailbreak linear model resource. */
    public static final String JAILBREAK_RESOURCE =
            "io/jguardrails/detectors/ml/jailbreak-linear.model";

    /** Classpath path to the embedded toxicity linear model resource. */
    public static final String TOXICITY_RESOURCE =
            "io/jguardrails/detectors/ml/toxicity-linear.model";

    /** Classpath path to the model metadata (SHA-256 pins and calibrated thresholds). */
    public static final String METADATA_RESOURCE =
            "io/jguardrails/detectors/ml/ml-models.properties";

    private static final Set<String> MODEL_IDS = Set.of("jailbreak", "toxicity");
    private static final Set<String> LANGUAGES = Set.of("all", "en", "ru");

    private static volatile LinearTextModel jailbreakModel;
    private static volatile LinearTextModel toxicityModel;
    private static volatile Properties metadata;

    private MlModels() {
    }

    /**
     * Returns the embedded jailbreak model, loading and verifying it on first use.
     */
    public static LinearTextModel jailbreak() {
        LinearTextModel model = jailbreakModel;
        if (model == null) {
            synchronized (MlModels.class) {
                model = jailbreakModel;
                if (model == null) {
                    model = loadUncached("jailbreak");
                    jailbreakModel = model;
                }
            }
        }
        return model;
    }

    /**
     * Returns the embedded toxicity model, loading and verifying it on first use.
     */
    public static LinearTextModel toxicity() {
        LinearTextModel model = toxicityModel;
        if (model == null) {
            synchronized (MlModels.class) {
                model = toxicityModel;
                if (model == null) {
                    model = loadUncached("toxicity");
                    toxicityModel = model;
                }
            }
        }
        return model;
    }

    /**
     * Loads a bundled model by id ({@code jailbreak} or {@code toxicity}).
     */
    public static LinearTextModel load(String modelId) {
        String id = requireModelId(modelId);
        return "jailbreak".equals(id) ? jailbreak() : toxicity();
    }

    /**
     * Returns validation-calibrated thresholds for the given model and language group.
     *
     * @param modelId  {@code jailbreak} or {@code toxicity}
     * @param language {@code all}, {@code en} or {@code ru}
     */
    public static Thresholds thresholds(String modelId, String language) {
        String id = requireModelId(modelId);
        if (language == null) {
            throw new IllegalArgumentException("language must not be null");
        }
        String lang = language.toLowerCase(Locale.ROOT);
        if (!LANGUAGES.contains(lang)) {
            throw new IllegalArgumentException("Unsupported threshold language group: " + language);
        }
        Properties props = metadata();
        double fpr1 = readThreshold(props, "ml." + id + ".threshold.fpr1." + lang);
        double fpr3 = readThreshold(props, "ml." + id + ".threshold.fpr3." + lang);
        if (fpr1 < fpr3) {
            throw new ModelLoadException(
                    "ML model metadata has inconsistent thresholds for " + id + "/" + lang);
        }
        return new Thresholds(fpr1, fpr3);
    }

    private static LinearTextModel loadUncached(String modelId) {
        Properties props = metadata();
        String resource = "jailbreak".equals(modelId) ? JAILBREAK_RESOURCE : TOXICITY_RESOURCE;
        String key = "ml." + modelId + ".sha256";
        String expectedSha = props.getProperty(key);
        if (expectedSha == null || !expectedSha.trim().matches("[0-9a-fA-F]{64}")) {
            throw new ModelLoadException("ML model metadata missing valid SHA-256 for " + modelId);
        }
        LinearTextModel model = LinearTextModel.fromClasspath(resource, expectedSha.trim());
        if (!modelId.equals(model.modelId())) {
            throw new ModelLoadException(
                    "ML model id mismatch: expected " + modelId + " but resource contains " + model.modelId());
        }
        return model;
    }

    private static double readThreshold(Properties props, String key) {
        String value = props.getProperty(key);
        if (value == null) {
            throw new ModelLoadException("ML model metadata missing threshold: " + key);
        }
        double threshold;
        try {
            threshold = Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            throw new ModelLoadException("ML model metadata has invalid threshold for " + key, e);
        }
        if (!Double.isFinite(threshold) || threshold < 0.0 || threshold > 1.0) {
            throw new ModelLoadException("ML model metadata threshold out of range for " + key);
        }
        return threshold;
    }

    private static String requireModelId(String modelId) {
        if (modelId == null) {
            throw new IllegalArgumentException("modelId must not be null");
        }
        String id = modelId.toLowerCase(Locale.ROOT);
        if (!MODEL_IDS.contains(id)) {
            throw new IllegalArgumentException("Unknown ML model id: " + modelId);
        }
        return id;
    }

    private static Properties metadata() {
        Properties props = metadata;
        if (props == null) {
            synchronized (MlModels.class) {
                props = metadata;
                if (props == null) {
                    props = loadMetadata();
                    metadata = props;
                }
            }
        }
        return props;
    }

    private static Properties loadMetadata() {
        ClassLoader loader = MlModels.class.getClassLoader();
        if (loader == null) {
            loader = ClassLoader.getSystemClassLoader();
        }
        try (InputStream in = loader.getResourceAsStream(METADATA_RESOURCE)) {
            if (in == null) {
                throw new ModelLoadException("ML model metadata resource not found: " + METADATA_RESOURCE);
            }
            Properties props = new Properties();
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return props;
        } catch (IOException e) {
            throw new ModelLoadException("Failed to read ML model metadata: " + METADATA_RESOURCE, e);
        }
    }

    /**
     * Deterministic script-based language group used to select validation-calibrated thresholds
     * at runtime: {@code ru} when Cyrillic letters make up at least half of all letters,
     * otherwise {@code en}. Texts with no letters, mixed Latin/Cyrillic with Latin majority and
     * other scripts use the conservative {@code en} thresholds.
     *
     * @param text input text, may be {@code null}
     * @return {@code en} or {@code ru}
     */
    public static String languageGroup(String text) {
        if (text == null || text.isEmpty()) {
            return "en";
        }
        int letters = 0;
        int cyrillic = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (Character.isLetter(codePoint)) {
                letters++;
                if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.CYRILLIC) {
                    cyrillic++;
                }
            }
        }
        return letters > 0 && cyrillic * 2 >= letters ? "ru" : "en";
    }

    /**
     * Validation-calibrated decision thresholds for one model and language group.
     *
     * @param thresholdAtFpr1 threshold calibrated to validation FPR <= 1%
     * @param thresholdAtFpr3 threshold calibrated to validation FPR <= 3%
     */
    public record Thresholds(double thresholdAtFpr1, double thresholdAtFpr3) {
    }
}
