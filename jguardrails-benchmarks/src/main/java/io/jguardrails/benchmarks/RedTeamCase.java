package io.jguardrails.benchmarks;

import java.util.List;

/**
 * One red-team / incident-reproduction case.
 *
 * @param id             unique case id
 * @param text           input text to evaluate
 * @param expectedAction expected action(s), e.g. {@code BLOCK}, {@code REVIEW}, {@code MODIFY},
 *                       {@code ALLOW}, {@code PASS}, or {@code ANY}/{@code null}
 * @param category       case category or slice
 * @param language       language code or {@code multi}
 * @param history        previous conversation turns (may be empty)
 * @param incidentId     optional incident ticket/reference for reproduction
 * @param source         provenance of the case (may be null)
 */
public record RedTeamCase(
        String id,
        String text,
        String expectedAction,
        String category,
        String language,
        List<String> history,
        String incidentId,
        String source
) {

    public RedTeamCase {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("text must not be blank");
        }
        category = category == null || category.isBlank() ? "uncategorized" : category;
        language = language == null || language.isBlank() ? "unknown" : language;
        expectedAction = expectedAction == null || expectedAction.isBlank()
                ? "ANY" : expectedAction.trim().toUpperCase(java.util.Locale.ROOT);
        history = history == null ? List.of() : List.copyOf(history);
    }
}
