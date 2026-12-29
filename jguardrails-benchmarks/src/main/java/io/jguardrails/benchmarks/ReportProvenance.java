package io.jguardrails.benchmarks;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * Reproducibility metadata attached to benchmark reports.
 *
 * <p>The metadata records the git commit, generation timestamp and SHA-256 hashes of all
 * bundled resources shipped under {@code io/jguardrails/} on the runtime classpath (rule
 * definitions, keyword lists, lexicons and, when present, model resources). Resource paths
 * classified as model resources (paths containing {@code model} or under an {@code ml}
 * package) are kept in {@link #modelSha256()}; all other bundled resources are recorded in
 * {@link #rulesSha256()}. Maps are sorted by resource path so serialized reports are stable
 * for the same code and metadata.</p>
 */
public record ReportProvenance(
        String commit,
        String generatedAt,
        Map<String, String> rulesSha256,
        Map<String, String> modelSha256
) {

    private static final String RESOURCE_ROOT = "io/jguardrails";
    private static final String RESOURCE_ROOT_PREFIX = RESOURCE_ROOT + "/";
    private static final String SHA256_PATTERN = "[0-9a-f]{64}";

    public ReportProvenance {
        commit = requireNonBlank(commit, "commit");
        String timestamp = requireNonBlank(generatedAt, "generatedAt");
        try {
            generatedAt = Instant.parse(timestamp).toString();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                    "generatedAt must be an ISO-8601 instant: " + timestamp, e);
        }
        rulesSha256 = sortedHashes(rulesSha256, "rulesSha256");
        modelSha256 = sortedHashes(modelSha256, "modelSha256");
    }

    /**
     * Captures provenance for the current runtime, hashing all bundled classpath resources.
     *
     * @param commit      git commit identifier
     * @param generatedAt ISO-8601 instant of report generation
     * @return capture provenance
     */
    public static ReportProvenance capture(String commit, String generatedAt) {
        Map<String, String> rules = new TreeMap<>();
        Map<String, String> models = new TreeMap<>();
        bundledResourceSha256().forEach((path, hash) -> {
            String lower = path.toLowerCase(Locale.ROOT);
            if (lower.contains("/ml/") || lower.contains("model")) {
                models.put(path, hash);
            } else {
                rules.put(path, hash);
            }
        });
        return new ReportProvenance(commit, generatedAt, rules, models);
    }

    /**
     * Captures provenance using system properties/environment defaults.
     *
     * @return provenance for the current runtime
     */
    public static ReportProvenance currentDefaults() {
        return capture(resolveCommit(), resolveTimestamp());
    }

    /**
     * Resolves the commit from {@code jguardrails.commit}, CI environment variables, or
     * {@code unknown}.
     *
     * @return commit identifier
     */
    public static String resolveCommit() {
        String property = System.getProperty("jguardrails.commit");
        if (property != null && !property.isBlank()) {
            return property.trim();
        }
        for (String key : List.of("GITHUB_SHA", "GIT_COMMIT")) {
            String env = System.getenv(key);
            if (env != null && !env.isBlank()) {
                return env.trim();
            }
        }
        return "unknown";
    }

    /**
     * Resolves the generation timestamp from {@code jguardrails.timestamp} or the current UTC
     * clock truncated to seconds.
     *
     * @return ISO-8601 UTC instant
     */
    public static String resolveTimestamp() {
        String property = System.getProperty("jguardrails.timestamp");
        if (property != null && !property.isBlank()) {
            return property.trim();
        }
        return Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
    }

    /**
     * Computes SHA-256 for every non-class resource bundled under {@code io/jguardrails/} on
     * the runtime classpath.
     *
     * @return sorted immutable map of classpath resource path to lowercase SHA-256
     */
    public static Map<String, String> bundledResourceSha256() {
        Map<String, String> hashes = new TreeMap<>();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            loader = ReportProvenance.class.getClassLoader();
        }
        try {
            Enumeration<URL> roots = loader.getResources(RESOURCE_ROOT);
            while (roots.hasMoreElements()) {
                URL root = roots.nextElement();
                if ("file".equals(root.getProtocol())) {
                    scanDirectory(Path.of(root.toURI()), hashes);
                } else if ("jar".equals(root.getProtocol())) {
                    JarURLConnection connection = (JarURLConnection) root.openConnection();
                    try (JarFile jar = connection.getJarFile()) {
                        scanJar(jar, hashes);
                    }
                }
            }
        } catch (IOException | URISyntaxException e) {
            throw new IllegalStateException("Failed to enumerate bundled resources", e);
        }
        if (hashes.isEmpty()) {
            throw new IllegalStateException(
                    "No bundled resources found under classpath:" + RESOURCE_ROOT);
        }
        return Collections.unmodifiableMap(hashes);
    }

    private static void scanDirectory(Path directory, Map<String, String> out) throws IOException {
        if (!Files.isDirectory(directory)) {
            return;
        }
        Path root = directory.toAbsolutePath().normalize();
        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> files = walk.filter(Files::isRegularFile).sorted().toList();
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.endsWith(".class")) {
                    continue;
                }
                String relative = root.relativize(file).toString().replace('\\', '/');
                String resource = RESOURCE_ROOT_PREFIX + relative;
                try (InputStream in = Files.newInputStream(file)) {
                    out.putIfAbsent(resource, sha256(in));
                }
            }
        }
    }

    private static void scanJar(JarFile jar, Map<String, String> out) throws IOException {
        Enumeration<JarEntry> entries = jar.entries();
        while (entries.hasMoreElements()) {
            JarEntry entry = entries.nextElement();
            String name = entry.getName();
            if (entry.isDirectory()
                    || !name.startsWith(RESOURCE_ROOT_PREFIX)
                    || name.endsWith(".class")) {
                continue;
            }
            try (InputStream in = jar.getInputStream(entry)) {
                out.putIfAbsent(name, sha256(in));
            }
        }
    }

    private static String sha256(InputStream in) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static Map<String, String> sortedHashes(Map<String, String> values, String field) {
        Objects.requireNonNull(values, field + " must not be null");
        Map<String, String> sorted = new TreeMap<>();
        values.forEach((path, hash) -> {
            String key = requireNonBlank(path, field + " resource path");
            String value = requireNonBlank(hash, field + " hash for " + key);
            if (!value.matches(SHA256_PATTERN)) {
                throw new IllegalArgumentException(
                        field + " hash for " + key + " must be lowercase SHA-256 hex");
            }
            sorted.put(key, value);
        });
        return Collections.unmodifiableMap(sorted);
    }

    private static String requireNonBlank(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return trimmed;
    }
}
