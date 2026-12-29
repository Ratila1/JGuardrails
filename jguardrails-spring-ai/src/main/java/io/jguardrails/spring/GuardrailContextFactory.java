package io.jguardrails.spring;

import io.jguardrails.core.RailContext;
import io.jguardrails.detectors.input.pii.ReversiblePiiMasker;
import io.jguardrails.policy.PolicyFacts;
import org.springframework.ai.chat.client.ChatClientRequest;

import java.util.Objects;
import java.util.function.Function;

/**
 * Application-supplied factory that creates the guardrail {@link RailContext} for a Spring AI
 * request.
 *
 * <p>Register a bean of this type in the application so guards and rails receive trusted
 * identifiers from the application (for example from an authenticated principal or request
 * metadata): {@code sessionId}, {@code userId} and the {@code tenant} policy fact. The
 * {@link ReversiblePiiMasker} rail requires this bean at startup because it scopes its vault by
 * session and user; adapters fail closed when the supplied context lacks a non-blank
 * {@code sessionId}.</p>
 *
 * <pre>{@code
 * @Bean
 * GuardrailContextFactory guardrailContextFactory(AuthContext auth) {
 *     return request -> GuardrailContextFactory.createContext(
 *             auth.sessionId(), auth.userId(), auth.tenant());
 * }
 * }</pre>
 */
@FunctionalInterface
public interface GuardrailContextFactory extends Function<ChatClientRequest, RailContext> {

    /**
     * Creates a guardrail context for the given model request.
     *
     * @param request Spring AI chat request
     * @return non-null rail context with trusted application identifiers
     */
    RailContext createContext(ChatClientRequest request);

    @Override
    default RailContext apply(ChatClientRequest request) {
        return createContext(request);
    }

    /**
     * Builds a context carrying the application-supplied session, user and tenant identifiers.
     *
     * <p>The tenant is attached as a trusted {@link PolicyFacts} value so tenant-scoped policies
     * can select the right bundle. A non-blank session id is required by session-scoped rails
     * such as reversible PII masking.</p>
     *
     * @param sessionId session identifier
     * @param userId    user identifier
     * @param tenant    tenant identifier, may be {@code null}
     * @return rail context with identifiers and policy facts
     */
    static RailContext createContext(String sessionId, String userId, String tenant) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("sessionId must not be blank");
        }
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("userId must not be blank");
        }
        RailContext context = RailContext.builder()
                .sessionId(sessionId)
                .userId(userId)
                .build();
        PolicyFacts.attach(context, PolicyFacts.builder().tenant(tenant).build());
        return context;
    }
}
