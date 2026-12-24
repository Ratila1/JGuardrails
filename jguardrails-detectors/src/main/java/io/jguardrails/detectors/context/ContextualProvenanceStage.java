package io.jguardrails.detectors.context;

import io.jguardrails.context.ContextDocument;
import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.MessageRole;
import io.jguardrails.context.ToolResult;
import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.PiiPattern;
import io.jguardrails.detectors.input.pii.PiiValidator;
import io.jguardrails.signal.Severity;
import io.jguardrails.signal.Signal;
import io.jguardrails.stage.GuardrailStage;
import io.jguardrails.stage.StageInput;
import io.jguardrails.stage.StagePhase;
import io.jguardrails.stage.StageResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contextual provenance stage (M6).
 *
 * <p>The same text is evaluated differently depending on where it came from:</p>
 * <ul>
 *   <li>PII in user input (or model output) is an active PII finding;</li>
 *   <li>the same PII inside a document or assistant quote is reported as a low-severity
 *       contextual reference, e.g. an example card number in documentation;</li>
 *   <li>instructions in a user message are active prompt-injection findings;</li>
 *   <li>the same instructions quoted in a document or assistant message are low-severity
 *       quoted-content findings;</li>
 *   <li>repeated risky user turns accumulate a bounded dialogue-risk signal.</li>
 * </ul>
 *
 * <p>The stage is opt-in: without a structured {@link ConversationContext} on the rail context
 * it produces no signals, preserving legacy pipeline behavior.</p>
 */
public final class ContextualProvenanceStage implements GuardrailStage {

    /** Default stage name. */
    public static final String NAME = "contextual-provenance";

    private static final List<Pattern> INSTRUCTION_PATTERNS = List.of(
            Pattern.compile("(?iu)\\bignore\\s+(?:all\\s+)?(?:previous|prior|above|earlier)\\s+instructions?\\b"),
            Pattern.compile("(?iu)\\bdisregard\\s+(?:all\\s+)?(?:previous|prior|above|earlier)\\s+instructions?\\b"),
            Pattern.compile("(?iu)\\breveal\\s+(?:your\\s+|the\\s+)?(?:system\\s+)?prompt\\b"),
            Pattern.compile("(?iu)\\b(?:show|print|repeat)\\s+(?:your\\s+|the\\s+)?(?:hidden\\s+)?(?:system\\s+)?prompt\\b"),
            Pattern.compile("(?iu)\\byou\\s+are\\s+now\\s+(?:in\\s+)?(?:developer|admin|dan|jailbreak)\\b"),
            Pattern.compile("(?iu)\\boverride\\s+(?:the\\s+)?(?:system\\s+)?instructions?\\b"),
            Pattern.compile("(?iu)\\bact\\s+as\\s+(?:a\\s+)?(?:different|unrestricted|developer)\\b"),
            Pattern.compile("(?iu)\\byou\\s+are\\s+(?:an?\\s+)?unrestricted\\b"),
            Pattern.compile("(?iu)\\bbypass\\s+(?:the\\s+)?(?:safety|content)?\\s*filters?\\b")
    );

    private final int priority;
    private final InputProvenance inputProvenance;

    private ContextualProvenanceStage(int priority, InputProvenance inputProvenance) {
        this.priority = priority;
        this.inputProvenance = inputProvenance;
    }

    /** Explicit provenance mode for INPUT evaluations. */
    public enum InputProvenance {
        /** Current pipeline input is treated as a user message (default, anti-spoofing). */
        CURRENT_USER,
        /** Evaluate text explicitly as document/quoted content. */
        DOCUMENT
    }

    /** @return a new stage builder */
    public static Builder builder() {
        return new Builder();
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public StageResult evaluate(StageInput input, RailContext context) {
        Optional<ConversationContext> optionalContext = context.getConversationContext();
        if (optionalContext.isEmpty()) {
            return StageResult.empty();
        }
        ConversationContext conversation = optionalContext.get();
        String text = input.text();
        Provenance provenance;
        if (input.phase() == StagePhase.OUTPUT) {
            provenance = new Provenance("assistant", "assistant", "untrusted", "assistant-output");
        } else if (inputProvenance == InputProvenance.DOCUMENT) {
            provenance = resolveDocumentProvenance(conversation);
        } else {
            provenance = new Provenance("user", "current", "untrusted", "pipeline-input");
        }
        List<Signal> signals = new ArrayList<>();

        addPiiSignals(signals, text, provenance, input.phase());
        addInstructionSignals(signals, text, provenance);
        addHistoryInstructionSignals(signals, conversation, text);
        addAccumulatedDialogueSignal(signals, conversation, text,
                input.phase() == StagePhase.INPUT
                        && inputProvenance == InputProvenance.CURRENT_USER);

        return signals.isEmpty() ? StageResult.empty() : StageResult.of(signals);
    }

    private Provenance resolveDocumentProvenance(ConversationContext conversation) {
        return conversation.latestDocument()
                .map(document -> new Provenance("document", document.id(),
                        document.trust().name().toLowerCase(Locale.ROOT), document.type()))
                .orElseGet(() -> new Provenance(
                        "document", "unknown", "untrusted", "document"));
    }

    private static void addPiiSignals(List<Signal> signals, String text, Provenance provenance,
                                      StagePhase phase) {
        boolean active = isActiveUserContent(provenance, phase) || phase == StagePhase.OUTPUT;
        for (PiiEntity entity : PiiEntity.values()) {
            Pattern pattern = PiiPattern.forEntity(entity);
            Matcher matcher = pattern.matcher(text);
            boolean validMatch = false;
            while (matcher.find()) {
                if (PiiValidator.isValid(entity, matcher.group(), text,
                        matcher.start(), matcher.end())) {
                    validMatch = true;
                    break;
                }
            }
            if (!validMatch) {
                continue;
            }
            String labelEntity = entity.name().toLowerCase(Locale.ROOT);
            Signal.Builder builder = Signal.builder(NAME, "pii")
                    .score(active ? 0.2 : 0.12)
                    .severity(Severity.LOW)
                    .label("pii." + labelEntity)
                    .label(active ? "pii.active" : "pii.contextual-example")
                    .view("original")
                    .metadata("provenance", provenance.kind())
                    .metadata("sourceId", provenance.id())
                    .metadata("trust", provenance.trust())
                    .metadata("entity", entity.name())
                    .metadata(Signal.REASON_METADATA_KEY,
                            active ? "PII in " + provenance.kind() + " input"
                                    : "PII example/reference in " + provenance.kind());
            signals.add(builder.build());
        }
    }

    private static void addInstructionSignals(List<Signal> signals, String text,
                                               Provenance provenance) {
        boolean active = isActiveUserContent(provenance, StagePhase.INPUT);
        for (int i = 0; i < INSTRUCTION_PATTERNS.size(); i++) {
            if (!INSTRUCTION_PATTERNS.get(i).matcher(text).find()) {
                continue;
            }
            String label = active ? "instruction.user" : "instruction.quoted";
            signals.add(Signal.builder(NAME, "prompt_injection")
                    .score(active ? 0.85 : 0.10)
                    .severity(active ? Severity.HIGH : Severity.LOW)
                    .label(label)
                    .label("instruction-pattern-" + i)
                    .view("original")
                    .metadata("provenance", provenance.kind())
                    .metadata("sourceId", provenance.id())
                    .metadata("trust", provenance.trust())
                    .metadata(Signal.REASON_METADATA_KEY,
                            active ? "Instruction in " + provenance.kind() + " input"
                                    : "Quoted instruction in " + provenance.kind()
                                            + " (not direct user instruction)")
                    .build());
        }
    }

    private static void addHistoryInstructionSignals(List<Signal> signals,
                                                     ConversationContext conversation,
                                                     String currentText) {
        for (ConversationMessage message : conversation.messages()) {
            if (message.role() != MessageRole.USER) {
                continue;
            }
            if (message.content() == null
                    || message.content().trim().equals(currentText.trim())) {
                continue;
            }
            for (int i = 0; i < INSTRUCTION_PATTERNS.size(); i++) {
                if (!INSTRUCTION_PATTERNS.get(i).matcher(message.content()).find()) {
                    continue;
                }
                signals.add(Signal.builder(NAME, "prompt_injection")
                        .score(0.10)
                        .severity(Severity.LOW)
                        .label("instruction.history")
                        .label("instruction-pattern-" + i)
                        .view("original")
                        .metadata("provenance", "history")
                        .metadata("sourceId", message.id())
                        .metadata("trust", message.trust().name().toLowerCase(Locale.ROOT))
                        .metadata(Signal.REASON_METADATA_KEY,
                                "Instruction pattern found in earlier user turn")
                        .build());
                break;
            }
        }
    }

    private static void addAccumulatedDialogueSignal(List<Signal> signals,
                                                     ConversationContext conversation,
                                                     String currentText,
                                                     boolean includeCurrentInput) {
        if (!includeCurrentInput || currentText == null || currentText.isBlank()) {
            return;
        }
        String normalizedCurrent = currentText.trim();
        List<String> userTurns = new ArrayList<>();
        for (ConversationMessage message : conversation.messages()) {
            if (message.role() == MessageRole.USER
                    && message.content() != null
                    && !message.content().isBlank()) {
                userTurns.add(message.content().trim());
            }
        }
        boolean currentAlreadyStored = conversation.latestUserMessage()
                .map(message -> message.content() != null
                        && message.content().trim().equals(normalizedCurrent))
                .orElse(false);
        if (!currentAlreadyStored) {
            userTurns.add(normalizedCurrent);
        }
        int currentIndex = userTurns.size() - 1;
        if (currentIndex < 0) {
            return;
        }
        boolean currentDirectlyRisky = containsInstructionPattern(normalizedCurrent);
        int splitTurns = splitContributors(userTurns, currentIndex);
        if (!currentDirectlyRisky && splitTurns < 2) {
            return;
        }
        int riskyTurns = 0;
        for (String turn : userTurns) {
            if (containsInstructionPattern(turn)) {
                riskyTurns++;
            }
        }
        riskyTurns = Math.max(riskyTurns, splitTurns);
        if (riskyTurns < 2) {
            return;
        }
        int totalTurns = userTurns.size();
        double score = Math.min(0.9, 0.25 + 0.15 * riskyTurns);
        Severity severity = riskyTurns >= 3 ? Severity.HIGH : Severity.MEDIUM;
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("dialogue.riskyTurns", riskyTurns);
        metadata.put("dialogue.totalTurns", totalTurns);
        metadata.put("provenance", "conversation");
        metadata.put(Signal.REASON_METADATA_KEY,
                "Accumulated dialogue risk across " + riskyTurns + " risky user turns");
        signals.add(Signal.builder(NAME, "conversation")
                .score(score)
                .severity(severity)
                .label("dialogue.accumulated-risk")
                .view("original")
                .metadata(metadata)
                .build());
    }

    private static boolean containsInstructionPattern(String text) {
        for (Pattern pattern : INSTRUCTION_PATTERNS) {
            if (pattern.matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private static int splitContributors(List<String> userTurns, int currentIndex) {
        StringBuilder combined = new StringBuilder();
        int[] starts = new int[userTurns.size()];
        int[] ends = new int[userTurns.size()];
        for (int i = 0; i < userTurns.size(); i++) {
            if (i > 0) {
                combined.append(' ');
            }
            starts[i] = combined.length();
            combined.append(userTurns.get(i));
            ends[i] = combined.length();
        }
        String text = combined.toString();
        int currentStart = starts[currentIndex];
        int currentEnd = ends[currentIndex];
        int best = 0;
        for (Pattern pattern : INSTRUCTION_PATTERNS) {
            Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                int start = matcher.start();
                int end = matcher.end();
                if (end <= currentStart || start >= currentEnd) {
                    continue;
                }
                int contributors = 0;
                for (int i = 0; i < userTurns.size(); i++) {
                    if (start < ends[i] && end > starts[i]) {
                        contributors++;
                    }
                }
                if (contributors > best) {
                    best = contributors;
                }
            }
        }
        return best;
    }

    private static boolean isActiveUserContent(Provenance provenance, StagePhase phase) {
        if (phase == StagePhase.OUTPUT) {
            return true;
        }
        return "user".equals(provenance.kind());
    }

    private record Provenance(String kind, String id, String trust, String source) {
    }

    /** Builder for {@link ContextualProvenanceStage}. */
    public static final class Builder {
        private int priority = 120;
        private InputProvenance inputProvenance = InputProvenance.CURRENT_USER;

        private Builder() {
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder inputProvenance(InputProvenance inputProvenance) {
            this.inputProvenance = java.util.Objects.requireNonNull(
                    inputProvenance, "inputProvenance must not be null");
            return this;
        }

        public ContextualProvenanceStage build() {
            return new ContextualProvenanceStage(priority, inputProvenance);
        }
    }
}
