package io.jguardrails.detectors.context;

import io.jguardrails.context.ContextDocument;
import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.ConversationMessage;
import io.jguardrails.context.MessageRole;
import io.jguardrails.context.ToolResult;
import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.pii.PiiEntity;
import io.jguardrails.detectors.input.pii.PiiPattern;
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
            Pattern.compile("(?iu)\\bact\\s+as\\s+(?:a\\s+)?(?:different|unrestricted|developer)\\b")
    );

    private final int priority;

    private ContextualProvenanceStage(int priority) {
        this.priority = priority;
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
        Provenance provenance = resolveProvenance(input.phase(), text, conversation);
        List<Signal> signals = new ArrayList<>();

        addPiiSignals(signals, text, provenance, input.phase());
        addInstructionSignals(signals, text, provenance);
        addAccumulatedDialogueSignal(signals, conversation, text);

        return signals.isEmpty() ? StageResult.empty() : StageResult.of(signals);
    }

    private Provenance resolveProvenance(StagePhase phase, String text,
                                         ConversationContext conversation) {
        String trimmed = text.trim();
        if (phase == StagePhase.OUTPUT) {
            return new Provenance("assistant", "assistant", "untrusted", "assistant-output");
        }
        Optional<ConversationMessage> latestUser = conversation.latestUserMessage();
        if (latestUser.isPresent() && !trimmed.isEmpty()) {
            ConversationMessage message = latestUser.get();
            if (message.content().trim().equals(trimmed)) {
                return new Provenance("user", message.id(), message.trust().name()
                        .toLowerCase(Locale.ROOT), message.source());
            }
        }
        for (int i = conversation.documents().size() - 1; i >= 0; i--) {
            ContextDocument document = conversation.documents().get(i);
            if (!trimmed.isEmpty() && (document.content().trim().equals(trimmed)
                    || document.content().contains(trimmed))) {
                return new Provenance("document", document.id(), document.trust().name()
                        .toLowerCase(Locale.ROOT), document.type());
            }
        }
        for (int i = conversation.messages().size() - 1; i >= 0; i--) {
            ConversationMessage message = conversation.messages().get(i);
            if (message.role() == MessageRole.ASSISTANT && !trimmed.isEmpty()
                    && message.content().contains(trimmed)) {
                return new Provenance("assistant", message.id(), message.trust().name()
                        .toLowerCase(Locale.ROOT), message.source());
            }
        }
        for (int i = conversation.toolResults().size() - 1; i >= 0; i--) {
            ToolResult result = conversation.toolResults().get(i);
            if (!trimmed.isEmpty() && result.content().contains(trimmed)) {
                return new Provenance("tool", result.id(), result.trust().name()
                        .toLowerCase(Locale.ROOT), result.source());
            }
        }
        // No structured message matched: the current pipeline input is still user-supplied.
        return new Provenance("user", "current", "untrusted", "pipeline-input");
    }

    private static void addPiiSignals(List<Signal> signals, String text, Provenance provenance,
                                      StagePhase phase) {
        boolean active = isActiveUserContent(provenance, phase) || phase == StagePhase.OUTPUT;
        for (PiiEntity entity : PiiEntity.values()) {
            Pattern pattern = PiiPattern.forEntity(entity);
            if (!pattern.matcher(text).find()) {
                continue;
            }
            String labelEntity = entity.name().toLowerCase(Locale.ROOT);
            Signal.Builder builder = Signal.builder(NAME, "pii")
                    .score(active ? 0.85 : 0.12)
                    .severity(active ? Severity.HIGH : Severity.LOW)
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

    private static void addAccumulatedDialogueSignal(List<Signal> signals,
                                                     ConversationContext conversation,
                                                     String currentText) {
        int riskyTurns = 0;
        int totalTurns = 0;
        for (ConversationMessage message : conversation.messages()) {
            if (message.role() != MessageRole.USER) {
                continue;
            }
            totalTurns++;
            if (looksRisky(message.content())) {
                riskyTurns++;
            }
        }
        boolean currentIsUserInput = conversation.latestUserMessage()
                .map(message -> message.content().trim().equals(currentText.trim()))
                .orElse(false);
        if (currentIsUserInput && riskyTurns == 0 && looksRisky(currentText)) {
            // Current message may not be in the stored context yet.
            riskyTurns++;
            totalTurns++;
        }
        if (riskyTurns < 2) {
            return;
        }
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

    private static boolean isActiveUserContent(Provenance provenance, StagePhase phase) {
        if (phase == StagePhase.OUTPUT) {
            return true;
        }
        return "user".equals(provenance.kind());
    }

    private static boolean looksRisky(String text) {
        for (Pattern pattern : INSTRUCTION_PATTERNS) {
            if (pattern.matcher(text).find()) {
                return true;
            }
        }
        for (PiiEntity entity : PiiEntity.values()) {
            if (PiiPattern.forEntity(entity).matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private record Provenance(String kind, String id, String trust, String source) {
    }

    /** Builder for {@link ContextualProvenanceStage}. */
    public static final class Builder {
        private int priority = 120;

        private Builder() {
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public ContextualProvenanceStage build() {
            return new ContextualProvenanceStage(priority);
        }
    }
}
