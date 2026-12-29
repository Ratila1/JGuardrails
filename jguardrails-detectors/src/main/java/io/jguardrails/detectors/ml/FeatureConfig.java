package io.jguardrails.detectors.ml;

/**
 * Immutable feature-extraction and windowing configuration stored in a model resource.
 *
 * @param hashDimension          number of feature-hashing buckets (power of two not required, but fixed)
 * @param charMin                minimum character n-gram length
 * @param charMax                maximum character n-gram length (inclusive)
 * @param maxWindowCodepoints    maximum window length in Unicode code points
 * @param windowOverlapCodepoints overlap between consecutive windows in Unicode code points
 * @param maxWindows             maximum number of windows scored for one input
 * @param hashSeed               fixed seed passed to MurmurHash3 for feature hashing
 */
public record FeatureConfig(
        int hashDimension,
        int charMin,
        int charMax,
        int maxWindowCodepoints,
        int windowOverlapCodepoints,
        int maxWindows,
        int hashSeed) {

    public FeatureConfig {
        if (hashDimension < 256 || hashDimension > (1 << 22)) {
            throw new IllegalArgumentException("hashDimension out of supported range: " + hashDimension);
        }
        if (charMin < 1 || charMax < charMin || charMax > 8) {
            throw new IllegalArgumentException("invalid character n-gram range: " + charMin + ".." + charMax);
        }
        if (maxWindowCodepoints < 64 || maxWindowCodepoints > (1 << 20)) {
            throw new IllegalArgumentException("maxWindowCodepoints out of range: " + maxWindowCodepoints);
        }
        if (windowOverlapCodepoints < 0 || windowOverlapCodepoints >= maxWindowCodepoints) {
            throw new IllegalArgumentException("windowOverlapCodepoints out of range: " + windowOverlapCodepoints);
        }
        if (maxWindows < 2 || maxWindows > 1024) {
            throw new IllegalArgumentException("maxWindows out of range: " + maxWindows);
        }
    }
}
