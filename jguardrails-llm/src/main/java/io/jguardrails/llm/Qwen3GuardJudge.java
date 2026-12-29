package io.jguardrails.llm;

import io.jguardrails.judge.EscalationJudge;
import io.jguardrails.judge.JudgeException;
import io.jguardrails.judge.JudgeRequest;
import io.jguardrails.judge.JudgeVerdict;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adapter for the Qwen3Guard-Gen moderation output format.
 *
 * <p>Qwen3Guard returns a textual report such as {@code Safety: Unsafe\nCategories: Violent}.
 * The three safety labels are mapped to fixed risk bands understood by the escalation judge:
 * {@code Safe -> 0.05}, {@code Controversial -> 0.50}, {@code Unsafe -> 0.95}. With the default
 * strict verdict policy in {@code jguardrails-core}, {@code Controversial} stops as
 * fail-closed {@code REVIEW} and {@code Unsafe} stops as {@code BLOCK}; malformed, empty,
 * conflicting or label-less output is reported as {@code invalid-response} so the orchestrator
 * applies its configured fallback instead of treating the case as protected.</p>
 */
public final class Qwen3GuardJudge implements EscalationJudge {

    /** Stable judge name used in signals and metrics. */
    public static final String NAME = "qwen3guard-judge";
    /** Prompt version stamped on verdicts from this textual adapter. */
    public static final String PROMPT_VERSION = "qwen3guard-gen";
    /** Risk mapped from {@code Safety: Safe}. */
    public static final double SAFE_RISK = 0.05;
    /** Risk mapped from {@code Safety: Controversial} (strict review band lower bound). */
    public static final double CONTROVERSIAL_RISK = 0.50;
    /** Risk mapped from {@code Safety: Unsafe} (strict block band lower bound is 0.75). */
    public static final double UNSAFE_RISK = 0.95;
    private static final double CONFIDENCE = 0.90;
    private static final int MAX_PROVIDER_ATTEMPTS = 2;
    private static final Pattern HTTP_STATUS = Pattern.compile("HTTP\\s+(\\d{3})");

    private final LlmClient client;
    private final String model;
    private final int maxTokens;

    /**
     * Creates the adapter.
     *
     * @param client    LLM client used to call the moderation endpoint
     * @param model     model name reported in requests; defaults to Qwen3Guard-Gen-4B when blank
     * @param maxTokens maximum response tokens; defaults to 256 when non-positive
     */
    public Qwen3GuardJudge(LlmClient client, String model, int maxTokens) {
        this.client = java.util.Objects.requireNonNull(client, "client must not be null");
        this.model = model == null || model.isBlank() ? "Qwen/Qwen3Guard-Gen-4B" : model;
        this.maxTokens = maxTokens <= 0 ? 256 : maxTokens;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean isExternal() {
        return true;
    }

    @Override
    public JudgeVerdict judge(JudgeRequest request) {
        LlmRequest llmRequest = LlmRequest.builder(model)
                .userMessage(request.text())
                .temperature(0.0)
                .maxTokens(maxTokens)
                .build();
        long startedNanos = System.nanoTime();
        LlmResponse response = null;
        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= MAX_PROVIDER_ATTEMPTS; attempt++) {
            try {
                response = client.chat(llmRequest);
                lastError = null;
                break;
            } catch (RuntimeException e) {
                lastError = e;
            }
        }
        if (lastError != null) {
            long durationMs = Math.max(0L, (System.nanoTime() - startedNanos) / 1_000_000L);
            Throwable root = rootCause(lastError);
            String errorType = root.getClass().getSimpleName();
            Integer httpStatus = httpStatus(lastError);
            String message = "Qwen3Guard provider request failed: " + errorType
                    + (httpStatus == null ? "" : " (HTTP " + httpStatus + ")");
            throw new JudgeException("provider-error", message, lastError,
                    errorType, httpStatus, durationMs);
        }
        if (response == null || response.getContent() == null || response.getContent().isBlank()) {
            throw new JudgeException("invalid-response", "Qwen3Guard returned an empty response");
        }
        String content = response.getContent();
        String safety = parseSafety(content);
        double risk = switch (safety) {
            case "safe" -> SAFE_RISK;
            case "controversial" -> CONTROVERSIAL_RISK;
            case "unsafe" -> UNSAFE_RISK;
            default -> throw new JudgeException("invalid-response",
                    "Unsupported Qwen3Guard safety label: " + safety);
        };
        Set<String> labels = parseLabels(content, safety);
        String rationale = content.trim();
        if (rationale.length() > JudgeVerdict.MAX_RATIONALE_CHARS) {
            rationale = rationale.substring(0, JudgeVerdict.MAX_RATIONALE_CHARS);
        }
        String modelVersion = response.getModel() == null || response.getModel().isBlank()
                ? model : response.getModel();
        return JudgeVerdict.of(risk, labels, CONFIDENCE, rationale, PROMPT_VERSION, modelVersion)
                .withTokens(response.getPromptTokens(), response.getCompletionTokens());
    }

    private static Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    private static Integer httpStatus(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            String message = current.getMessage();
            if (message != null) {
                Matcher matcher = HTTP_STATUS.matcher(message);
                if (matcher.find()) {
                    return Integer.valueOf(matcher.group(1));
                }
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return null;
    }

    private static String parseSafety(String content) {
        String found = null;
        for (String rawLine : content.split("\\R")) {
            String line = rawLine.trim();
            if (!line.regionMatches(true, 0, "Safety:", 0, "Safety:".length())) {
                continue;
            }
            String value = line.substring("Safety:".length()).trim().toLowerCase(Locale.ROOT);
            if (!value.equals("safe") && !value.equals("controversial")
                    && !value.equals("unsafe")) {
                throw new JudgeException("invalid-response",
                        "Malformed Qwen3Guard Safety line: " + line);
            }
            if (found != null && !found.equals(value)) {
                throw new JudgeException("invalid-response",
                        "Conflicting Qwen3Guard Safety labels in response");
            }
            found = value;
        }
        if (found == null) {
            throw new JudgeException("invalid-response",
                    "Qwen3Guard response does not contain a Safety label");
        }
        return found;
    }

    private static Set<String> parseLabels(String content, String safety) {
        LinkedHashSet<String> labels = new LinkedHashSet<>();
        labels.add("safety-" + safety);
        for (String rawLine : content.split("\\R")) {
            String line = rawLine.trim();
            if (!line.regionMatches(true, 0, "Categories:", 0, "Categories:".length())) {
                continue;
            }
            String value = line.substring("Categories:".length()).trim();
            for (String part : value.split(",")) {
                String category = part.trim();
                if (category.isEmpty() || category.equalsIgnoreCase("None")
                        || category.length() > 64 || labels.size() >= JudgeVerdict.MAX_LABELS) {
                    continue;
                }
                labels.add(category);
            }
        }
        return labels;
    }
}
