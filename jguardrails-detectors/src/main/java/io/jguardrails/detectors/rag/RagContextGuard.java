package io.jguardrails.detectors.rag;

import io.jguardrails.context.ContextDocument;
import io.jguardrails.context.ConversationContext;
import io.jguardrails.context.TrustLevel;
import io.jguardrails.core.RailContext;
import io.jguardrails.pipeline.GuardrailPipeline;
import io.jguardrails.pipeline.PipelineExecutionResult;
import io.jguardrails.policy.PolicyFacts;
import io.jguardrails.signal.Signal;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * RAG retrieved-context guard (M8).
 *
 * <p>Scans each retrieved document through input guardrails before it is inserted into model
 * context: prompt-injection content is rejected, PII is sanitized by the configured pipeline,
 * and accepted documents are marked {@link TrustLevel#UNTRUSTED} by default. The scanner uses an
 * isolated scan context without the conversation's documents so a document cannot whitelist
 * itself via provenance; trusted application facts (tenant, user role) are preserved.</p>
 */
public final class RagContextGuard {

    private final GuardrailPipeline pipeline;
    private final boolean forceUntrusted;

    /**
     * Creates a guard that forces accepted documents to {@link TrustLevel#UNTRUSTED}.
     *
     * @param pipeline configured guardrail pipeline
     */
    public RagContextGuard(GuardrailPipeline pipeline) {
        this(pipeline, true);
    }

    /**
     * Creates a guard.
     *
     * @param pipeline       configured guardrail pipeline
     * @param forceUntrusted whether accepted documents are always marked untrusted
     */
    public RagContextGuard(GuardrailPipeline pipeline, boolean forceUntrusted) {
        this.pipeline = Objects.requireNonNull(pipeline, "pipeline must not be null");
        this.forceUntrusted = forceUntrusted;
    }

    /**
     * Scans and sanitizes retrieved documents.
     *
     * @param documents retrieved documents in retrieval order
     * @param context   application request context (used for trusted facts and ids)
     * @return accepted/rejected documents and collected signals
     */
    public RagGuardResult guard(List<ContextDocument> documents, RailContext context) {
        Objects.requireNonNull(documents, "documents must not be null");
        Objects.requireNonNull(context, "context must not be null");

        List<ContextDocument> accepted = new ArrayList<>();
        List<RagGuardResult.RagRejection> rejected = new ArrayList<>();
        List<Signal> allSignals = new ArrayList<>();
        for (ContextDocument document : documents) {
            Objects.requireNonNull(document, "documents must not contain null");
            PipelineExecutionResult result = pipeline.processInput(document.content(),
                    isolatedScanContext(context));
            allSignals.addAll(result.getSignals());
            if (result.isStopped()) {
                String reason = result.getDecision()
                        .map(decision -> decision.explanation())
                        .orElse("retrieved document stopped by guardrails");
                rejected.add(new RagGuardResult.RagRejection(document, reason,
                        result.getSignals()));
                continue;
            }
            String content = result.getText();
            TrustLevel trust = forceUntrusted ? TrustLevel.UNTRUSTED : document.trust();
            accepted.add(new ContextDocument(document.id(), document.type(), content, trust,
                    document.source(), document.timestamp()));
        }
        return new RagGuardResult(accepted, rejected, allSignals);
    }

    /**
     * Convenience helper that builds a structured context containing only accepted documents
     * plus optional messages/summaries already supplied by the application.
     *
     * @param result       guard result with accepted documents
     * @param conversation original conversation context, or {@code null}
     * @return conversation context with sanitized retrieved documents appended
     */
    public static ConversationContext withAcceptedDocuments(RagGuardResult result,
                                                            ConversationContext conversation) {
        Objects.requireNonNull(result, "result must not be null");
        ConversationContext.Builder builder = ConversationContext.builder();
        if (conversation != null) {
            builder.messages(conversation.messages())
                    .documents(conversation.documents())
                    .toolCalls(conversation.toolCalls())
                    .toolResults(conversation.toolResults())
                    .summaries(conversation.summaries())
                    .limits(conversation.limits());
        }
        for (ContextDocument document : result.acceptedDocuments()) {
            builder.document(document);
        }
        return builder.build();
    }

    private RailContext isolatedScanContext(RailContext source) {
        RailContext.Builder builder = RailContext.builder();
        source.getSessionId().ifPresent(builder::sessionId);
        source.getUserId().ifPresent(builder::userId);
        source.getCorrelationId().ifPresent(builder::correlationId);
        PolicyFacts facts = PolicyFacts.fromContext(source);
        if (facts != PolicyFacts.empty()) {
            builder.attribute(PolicyFacts.CONTEXT_KEY, facts);
        }
        return builder.build();
    }
}
