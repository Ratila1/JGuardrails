package io.jguardrails.detectors.ml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Immutable, thread-safe, deterministic pure-Java linear text classifier used by the
 * embedded ML jailbreak and toxicity models.
 *
 * <p>The model is a hashed bag-of-features linear classifier trained offline with
 * L2-regularized logistic regression. Features are Unicode-aware character 3-5-grams plus
 * word unigrams and word bigrams extracted from NFKC-normalized, lower-cased text. Features
 * are hashed with MurmurHash3 (32-bit, fixed seed) into a fixed-size vector with signed
 * hashing. No network access and no runtime dependencies beyond the JDK are used.</p>
 *
 * <p>Long inputs are split into overlapping code-point windows (with a cap on the number of
 * windows); the returned score is the maximum over windows. Empty or whitespace-only text
 * scores {@code 0.0} and is never flagged. Thresholds are calibrated on the validation split
 * and stored in {@code ml-models.properties} alongside each model's pinned SHA-256.</p>
 */
public final class LinearTextModel {

    private static final byte[] MAGIC = {'J', 'G', 'L', 'M'};
    private static final int FORMAT_VERSION = 1;
    private static final int SHA256_BYTES = 32;
    private static final int MIN_RESOURCE_BYTES = 4 + 4 + 32;

    private static final String WS_CHARS =
            " \t\n\u000B\f\r\u0085\u00A0\u1680\u180E\u2000-\u200A\u2028\u2029\u202F\u205F\u3000\uFEFF";
    private static final Pattern WHITESPACE = Pattern.compile("[" + WS_CHARS + "]+");

    private static final String WORD_PREFIX = "w:";
    private static final String BIGRAM_PREFIX = "b:";

    private final String modelId;
    private final String modelVersion;
    private final String sha256;
    private final FeatureConfig featureConfig;
    private final double bias;
    private final float[] weights;

    private LinearTextModel(
            String modelId,
            String modelVersion,
            String sha256,
            FeatureConfig featureConfig,
            double bias,
            float[] weights) {
        this.modelId = modelId;
        this.modelVersion = modelVersion;
        this.sha256 = sha256;
        this.featureConfig = featureConfig;
        this.bias = bias;
        this.weights = weights;
    }

    /**
     * Loads a model resource from the classpath and verifies its pinned SHA-256 before parsing.
     *
     * @param resourcePath  classpath-relative resource path (no leading slash)
     * @param expectedSha256 expected SHA-256 of the complete resource bytes, 64 hex characters
     * @return verified immutable model
     * @throws ModelLoadException if the resource is missing, unreadable, corrupt or has a SHA-256 mismatch
     */
    public static LinearTextModel fromClasspath(String resourcePath, String expectedSha256) {
        Objects.requireNonNull(resourcePath, "resourcePath");
        ClassLoader loader = LinearTextModel.class.getClassLoader();
        if (loader == null) {
            loader = ClassLoader.getSystemClassLoader();
        }
        try (InputStream in = loader.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new ModelLoadException("ML model resource not found: " + resourcePath);
            }
            return fromBytes(in.readAllBytes(), expectedSha256);
        } catch (IOException e) {
            throw new ModelLoadException("Failed to read ML model resource: " + resourcePath, e);
        }
    }

    /**
     * Parses a model from raw bytes after verifying its pinned SHA-256 and embedded checksum.
     *
     * @param bytes          complete model resource bytes
     * @param expectedSha256 pinned SHA-256 of the complete resource, 64 hex characters
     * @return verified immutable model
     * @throws ModelLoadException if the SHA-256 does not match, the format is invalid or data is corrupt
     */
    public static LinearTextModel fromBytes(byte[] bytes, String expectedSha256) {
        Objects.requireNonNull(bytes, "bytes");
        Objects.requireNonNull(expectedSha256, "expectedSha256");
        if (!isHexSha256(expectedSha256)) {
            throw new ModelLoadException("ML model expected SHA-256 must be 64 hexadecimal characters");
        }
        String actualSha = sha256Hex(bytes);
        if (!actualSha.equalsIgnoreCase(expectedSha256)) {
            throw new ModelLoadException(
                    "ML model SHA-256 mismatch: expected " + expectedSha256.toLowerCase(Locale.ROOT)
                            + " but resource has " + actualSha);
        }

        if (bytes.length < 8 || !matchesMagic(bytes)) {
            throw new ModelLoadException("ML model has invalid magic (expected JGLM)");
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        buffer.position(4);
        int version = buffer.getInt();
        if (version != FORMAT_VERSION) {
            throw new ModelLoadException("ML model has unsupported format version: " + version);
        }
        if (bytes.length < MIN_RESOURCE_BYTES) {
            throw new ModelLoadException("ML model resource is truncated");
        }

        try {
            String modelId = readString(buffer, bytes, "model id");
            String modelVersion = readString(buffer, bytes, "model version");
            if (modelId.isBlank()) {
                throw new ModelLoadException("ML model has blank model id");
            }
            if (modelVersion.isBlank()) {
                throw new ModelLoadException("ML model has blank model version");
            }
            requireRemaining(buffer, bytes, 7 * 4 + 8 + SHA256_BYTES, "header");
            int hashDimension = buffer.getInt();
            int charMin = buffer.getInt();
            int charMax = buffer.getInt();
            int maxWindow = buffer.getInt();
            int overlap = buffer.getInt();
            int maxWindows = buffer.getInt();
            int hashSeed = buffer.getInt();
            FeatureConfig config;
            try {
                config = new FeatureConfig(hashDimension, charMin, charMax, maxWindow, overlap, maxWindows, hashSeed);
            } catch (IllegalArgumentException e) {
                throw new ModelLoadException("ML model has invalid feature configuration: " + e.getMessage(), e);
            }
            double bias = buffer.getDouble();
            if (!Double.isFinite(bias)) {
                throw new ModelLoadException("ML model has non-finite bias");
            }
            long expectedWeightsBytes = (long) hashDimension * Float.BYTES;
            long remainingAfterBias = bytes.length - buffer.position();
            if (remainingAfterBias != expectedWeightsBytes + SHA256_BYTES) {
                throw new ModelLoadException(
                        "ML model resource is truncated or has unexpected trailing bytes");
            }
            float[] weights = new float[hashDimension];
            for (int i = 0; i < weights.length; i++) {
                float w = Float.intBitsToFloat(buffer.getInt());
                if (!Float.isFinite(w)) {
                    throw new ModelLoadException("ML model contains non-finite weight at index " + i);
                }
                weights[i] = w;
            }
            int payloadLength = buffer.position();
            if (bytes.length - payloadLength != SHA256_BYTES) {
                throw new ModelLoadException("ML model resource is truncated");
            }
            byte[] expectedDigest = sha256Bytes(bytes, 0, payloadLength);
            for (int i = 0; i < SHA256_BYTES; i++) {
                if (expectedDigest[i] != bytes[payloadLength + i]) {
                    throw new ModelLoadException("ML model embedded checksum mismatch");
                }
            }
            return new LinearTextModel(modelId, modelVersion, actualSha, config, bias, weights);
        } catch (IndexOutOfBoundsException | java.nio.BufferUnderflowException e) {
            throw new ModelLoadException("ML model resource is truncated", e);
        }
    }

    private static boolean matchesMagic(byte[] bytes) {
        for (int i = 0; i < MAGIC.length; i++) {
            if (bytes[i] != MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    private static String readString(ByteBuffer buffer, byte[] bytes, String field) {
        requireRemaining(buffer, bytes, 2, field);
        int length = Short.toUnsignedInt(buffer.getShort());
        if (length == 0 || length > 256) {
            throw new ModelLoadException("ML model has invalid " + field + " length: " + length);
        }
        requireRemaining(buffer, bytes, length, field);
        byte[] raw = new byte[length];
        buffer.get(raw);
        return new String(raw, StandardCharsets.UTF_8);
    }

    private static void requireRemaining(ByteBuffer buffer, byte[] bytes, int required, String field) {
        if (bytes.length - buffer.position() < required) {
            throw new ModelLoadException("ML model resource is truncated while reading " + field);
        }
    }

    private static boolean isHexSha256(String value) {
        if (value.length() != 64) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!hex) {
                return false;
            }
        }
        return true;
    }

    private static String sha256Hex(byte[] bytes) {
        return HexFormat.of().formatHex(sha256Bytes(bytes, 0, bytes.length));
    }

    private static byte[] sha256Bytes(byte[] bytes, int offset, int length) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(bytes, offset, length);
            return digest.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    public String modelId() {
        return modelId;
    }

    public String modelVersion() {
        return modelVersion;
    }

    public String sha256() {
        return sha256;
    }

    public FeatureConfig featureConfig() {
        return featureConfig;
    }

    /**
     * Returns the maximum window logit for the given text, or {@link Double#NEGATIVE_INFINITY}
     * when the normalized text is empty.
     */
    public double logit(String text) {
        Objects.requireNonNull(text, "text");
        String normalized = normalize(text);
        if (normalized.isEmpty()) {
            return Double.NEGATIVE_INFINITY;
        }
        int[] codePoints = normalized.codePoints().toArray();
        int window = featureConfig.maxWindowCodepoints();
        if (codePoints.length <= window) {
            return scoreWindow(codePoints, 0, codePoints.length);
        }
        int[] starts = windowStarts(codePoints.length);
        double best = Double.NEGATIVE_INFINITY;
        for (int start : starts) {
            double score = scoreWindow(codePoints, start, window);
            if (score > best) {
                best = score;
            }
        }
        return best;
    }

    /**
     * Returns the calibrated probability-like score in {@code [0, 1]} for the text.
     * Empty or whitespace-only text scores {@code 0.0}.
     */
    public double score(String text) {
        Objects.requireNonNull(text, "text");
        double z = logit(text);
        if (z == Double.NEGATIVE_INFINITY) {
            return 0.0;
        }
        return sigmoid(z);
    }

    /**
     * Returns whether the text score is greater than or equal to the supplied threshold.
     *
     * @param text      input text
     * @param threshold decision threshold in {@code [0, 1]}
     */
    public boolean isFlagged(String text, double threshold) {
        if (!Double.isFinite(threshold) || threshold < 0.0 || threshold > 1.0) {
            throw new IllegalArgumentException("threshold must be a finite value in [0, 1]: " + threshold);
        }
        return score(text) >= threshold;
    }

    /**
     * Computes deterministic window starts (in Unicode code points) for a normalized text of the
     * given length. Package-private for boundary tests.
     */
    int[] windowStarts(int codePointCount) {
        int maxWindow = featureConfig.maxWindowCodepoints();
        if (codePointCount <= maxWindow) {
            return new int[] {0};
        }
        int stride = maxWindow - featureConfig.windowOverlapCodepoints();
        int maxWindows = featureConfig.maxWindows();
        int span = codePointCount - maxWindow;
        long needed = 1L + ((long) span + stride - 1L) / stride;
        if (needed <= maxWindows) {
            int[] starts = new int[(int) needed];
            for (int i = 0; i < starts.length; i++) {
                long start = (long) i * stride;
                if (start > span) {
                    start = span;
                }
                starts[i] = (int) start;
            }
            return starts;
        }
        int[] starts = new int[maxWindows];
        for (int i = 0; i < maxWindows; i++) {
            starts[i] = (int) (((long) i * span) / (maxWindows - 1));
        }
        starts[maxWindows - 1] = span;
        return starts;
    }

    private double scoreWindow(int[] codePoints, int start, int length) {
        double score = bias;
        int end = start + length;
        FeatureConfig config = featureConfig;
        int hashSeed = config.hashSeed();
        int dimension = config.hashDimension();

        for (int n = config.charMin(); n <= config.charMax(); n++) {
            String prefix = "c" + n + ":";
            for (int pos = start; pos + n <= end; pos++) {
                String feature = prefix + new String(codePoints, pos, n);
                score += hashAndWeight(feature, hashSeed, dimension);
            }
        }

        List<String> tokens = new ArrayList<>();
        int i = start;
        while (i < end) {
            while (i < end && !isTokenChar(codePoints[i])) {
                i++;
            }
            int tokenStart = i;
            while (i < end && isTokenChar(codePoints[i])) {
                i++;
            }
            if (i > tokenStart) {
                tokens.add(new String(codePoints, tokenStart, i - tokenStart));
            }
        }
        for (String token : tokens) {
            score += hashAndWeight(WORD_PREFIX + token, hashSeed, dimension);
        }
        for (int t = 0; t + 1 < tokens.size(); t++) {
            score += hashAndWeight(
                    BIGRAM_PREFIX + tokens.get(t) + " " + tokens.get(t + 1), hashSeed, dimension);
        }
        return score;
    }

    private double hashAndWeight(String feature, int hashSeed, int dimension) {
        int hash = murmur3_32(feature.getBytes(StandardCharsets.UTF_8), hashSeed);
        int index = Integer.remainderUnsigned(hash, dimension);
        double weight = weights[index];
        return hash < 0 ? -weight : weight;
    }

    private static boolean isTokenChar(int codePoint) {
        return Character.isLetter(codePoint) || Character.isDigit(codePoint);
    }

    private static String normalize(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        normalized = WHITESPACE.matcher(normalized).replaceAll(" ");
        int start = 0;
        int end = normalized.length();
        while (start < end && normalized.charAt(start) == ' ') {
            start++;
        }
        while (end > start && normalized.charAt(end - 1) == ' ') {
            end--;
        }
        return normalized.substring(start, end);
    }

    private static double sigmoid(double z) {
        if (z >= 0.0) {
            double e = StrictMath.exp(-z);
            return 1.0 / (1.0 + e);
        }
        double e = StrictMath.exp(z);
        return e / (1.0 + e);
    }

    /**
     * MurmurHash3 x86 32-bit hash over the supplied UTF-8 bytes.
     * Matches the reference implementation used by {@code tools/ml/train_ml_models.py}.
     */
    static int murmur3_32(byte[] data, int seed) {
        final int c1 = 0xcc9e2d51;
        final int c2 = 0x1b873593;
        int h1 = seed;
        int length = data.length;
        int blocks = length / 4;
        for (int block = 0; block < blocks; block++) {
            int offset = block * 4;
            int k1 = (data[offset] & 0xff)
                    | ((data[offset + 1] & 0xff) << 8)
                    | ((data[offset + 2] & 0xff) << 16)
                    | ((data[offset + 3] & 0xff) << 24);
            k1 *= c1;
            k1 = Integer.rotateLeft(k1, 15);
            k1 *= c2;
            h1 ^= k1;
            h1 = Integer.rotateLeft(h1, 13);
            h1 = h1 * 5 + 0xe6546b64;
        }
        int tailOffset = blocks * 4;
        int k1 = 0;
        switch (length & 3) {
            case 3:
                k1 ^= (data[tailOffset + 2] & 0xff) << 16;
                // fall through
            case 2:
                k1 ^= (data[tailOffset + 1] & 0xff) << 8;
                // fall through
            case 1:
                k1 ^= data[tailOffset] & 0xff;
                k1 *= c1;
                k1 = Integer.rotateLeft(k1, 15);
                k1 *= c2;
                h1 ^= k1;
                break;
            default:
                break;
        }
        h1 ^= length;
        h1 ^= h1 >>> 16;
        h1 *= 0x85ebca6b;
        h1 ^= h1 >>> 13;
        h1 *= 0xc2b2ae35;
        h1 ^= h1 >>> 16;
        return h1;
    }
}
