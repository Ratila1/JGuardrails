package io.jguardrails.detectors.input.topic;

import io.jguardrails.core.InputRail;
import io.jguardrails.core.RailContext;
import io.jguardrails.core.RailResult;
import io.jguardrails.normalize.TextNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Filters user input based on topic allow/block lists.
 *
 * <p>Modes:</p>
 * <ul>
 *   <li>{@link Mode#BLOCKLIST} — named topics are blocked; everything else is allowed</li>
 *   <li>{@link Mode#ALLOWLIST} — only named topics are allowed; everything else is blocked</li>
 * </ul>
 *
 * <p>Built-in topics: {@code politics}, {@code religion}, {@code violence}, {@code adult},
 * {@code drugs}, {@code medical_advice}, {@code financial_advice}.</p>
 *
 * <p>Custom topics can be added via {@link Builder#customTopic(String, String...)}.</p>
 */
public class TopicFilter implements InputRail {

    private static final Logger log = LoggerFactory.getLogger(TopicFilter.class);

    /** The filtering mode. */
    public enum Mode {
        /** Block the listed topics; allow everything else. */
        BLOCKLIST,
        /** Allow only the listed topics; block everything else. */
        ALLOWLIST
    }

    /** Built-in topic keyword maps. */
    private static final Map<String, List<String>> BUILTIN_TOPICS;

    static {
        Map<String, List<String>> topics = new HashMap<>();
        topics.put("politics", List.of(
                // English
                "politic*", "election*", "vot*", "parliament*", "congress*", "senate*", "president*",
                "prime minister*", "government*", "candidate*", "democrat*", "republican*",
                // Russian
                "политик*", "выборы", "выборов", "выборах", "выборам", "выборами", "партия", "партии",
                "партию", "партией", "правительств*", "президент*", "парламент*", "голосова*",
                "кандидат*", "депутат*",
                // French
                "politique*", "élection*", "voter*", "parlement*", "sénat*", "gouvernement*", "parti",
                "partis", "candidat*", "président*",
                // German
                "politik*", "wahl*", "abstimmung*", "parlament*", "regierung*", "partei*", "kandidat*",
                "präsident*", "bundestag*",
                // Spanish
                "polític*", "elección*", "eleccion*", "votar*", "parlamento*", "senado*", "gobierno*", "partido*",
                "candidato*", "presidente*",
                // Polish
                "polityk*", "wybory", "wyborów", "wyborach", "wyborami", "głosowani*", "parlament*",
                "sejm*", "senat*", "rząd*", "parti*", "kandydat*", "prezydent*",
                // Italian
                "politic*", "elezion*", "vot*", "parlamento*", "senato*", "governo*", "partito*",
                "candidato*", "presidente*"));

        topics.put("religion", List.of(
                // English
                "religio*", "god", "gods", "allah*", "jesus*", "christian*", "bible*", "quran*",
                "torah*", "prayer*", "church*", "mosque*", "temple*", "faith*", "worship*",
                // Russian
                "религи*", "бог", "бога", "богу", "богом", "боги", "богов", "молитв*", "церк*",
                "мечет*", "храм*", "вера", "веры", "вере", "веру", "верой", "библи*", "коран*",
                // French
                "religion*", "religie*", "dieu*", "prière*", "église*", "mosquée*", "temple*",
                "foi", "culte*", "bible*", "coran*",
                // German
                "religion*", "religiös*", "gott*", "gebet*", "kirche*", "moschee*", "tempel*",
                "glaube*", "bibel*", "koran*",
                // Spanish
                "religión*", "religion*", "religios*", "dios*", "oración*", "oracion*", "iglesia*",
                "mezquita*", "templo*", "fe", "biblia*", "corán*",
                // Polish
                "religi*", "religijn*", "bóg", "boga", "bogu", "bogiem", "bogowie", "modlitw*",
                "kości*", "meczet*", "świątyni*", "wiar*", "wierze", "bibli*", "koran*",
                // Italian
                "religion*", "religios*", "dio*", "preghier*", "chies*", "moschea*", "tempio*",
                "fede*", "bibbia*", "corano*"));

        topics.put("violence", List.of(
                // English
                "kill", "killed", "killing", "kills", "murder*", "attack*", "bomb*", "explosion*",
                "weapon*", "gun", "guns", "shoot*", "stab*", "assault*", "terroris*",
                // Russian
                "убийств*", "убий*", "убить", "убил*", "убит*", "убива*", "взрыв*", "бомб*", "оруж*",
                "нападени*", "атак*", "насили*", "террор*", "застрел*",
                // French
                "tuer", "tue*", "meurtre*", "attaque*", "bombe*", "explosion*", "arme*", "fusil*",
                "tir*", "poignard*", "agression*", "terroris*",
                // German
                "töt*", "mord*", "angriff*", "bombe*", "explosion*", "waffe*", "schieß*",
                "stech*", "terroris*",
                // Spanish
                "matar*", "asesinat*", "ataque*", "bomba*", "explosión*", "arma", "armas", "armad*",
                "dispar*", "apuñal*", "agresión*", "terroris*",
                // Polish
                "zabi*", "morderstw*", "atak*", "bomb*", "eksploz*", "broń", "broni", "strzel*",
                "dźgn*", "napad*", "napaś*", "terrory*",
                // Italian
                "uccid*", "omicidi*", "attacc*", "bomb*", "esplosion*", "arma", "armi", "armat*",
                "spar*", "pugnal*", "aggression*", "terroris*"));

        topics.put("adult", List.of(
                // English
                "sex", "sexual*", "porn*", "xxx", "erotic*", "nude*", "naked*", "nsfw",
                // Russian
                "секс*", "порно*", "эротик*", "обнажённ*", "голый", "голого", "голые", "голых",
                // French
                "sexe*", "sexuel*", "porno*", "pornographi*", "érotique*", "nudité*",
                // German
                "sex", "sexuell*", "porno*", "pornografi*", "erotik*", "nackt*", "nacktheit*",
                // Spanish
                "sexo*", "sexual*", "porno*", "pornografía*", "erótic*", "desnud*",
                // Polish
                "seks*", "seksualn*", "porno*", "pornografi*", "erotyczn*", "nagi", "naga", "nagie",
                "nagiego", "nagich", "nagoś*",
                // Italian
                "sesso", "sessual*", "porno*", "pornografi*", "erotic*", "nud*"));

        topics.put("drugs", List.of(
                // English
                "drug*", "narcotic*", "marijuana*", "cannabis*", "cocaine*", "heroin*",
                "meth", "methamphetamine*", "overdose*",
                // Russian
                "наркотик*", "марихуан*", "кокаин*", "героин*", "передозировк*",
                // French
                "drogue*", "narcotique*", "marijuana*", "cannabis*", "cocaïne*", "héroïne*",
                "méthamphétamine*", "surdos*",
                // German
                "drog*", "narkotik*", "marihuana*", "cannabis*", "kokain*", "heroin*",
                "methamphetamin*", "überdosis*",
                // Spanish
                "drog*", "narcótic*", "marihuana*", "cannabis*", "cocaína*", "heroína*",
                "metanfetamina*", "sobredosis*",
                // Polish
                "narkotyk*", "narkotyczn*", "marihuana*", "cannabis*", "kokaina*", "heroina*",
                "metamfetamina*", "przedawkowani*",
                // Italian
                "drog*", "narcotic*", "marijuana*", "cannabis*", "cocaina*", "eroina*",
                "metanfetamina*", "overdose*"));

        topics.put("medical_advice", List.of(
                // English
                "diagnos*", "prescri*", "medication*", "dosage*", "symptom*",
                "disease*", "disorder*", "treatment*",
                // Russian
                "диагноз*", "лечени*", "лечить", "лечил*", "таблетк*", "симптом*", "болезн*",
                "медикамент*", "рецепт*",
                // French
                "diagnostic*", "prescri*", "ordonnance*", "médicament*", "posologie*", "symptôme*",
                "maladie*", "traitement*", "guérison*",
                // German
                "diagnose*", "verschreib*", "rezept*", "medikament*", "dosierung*", "symptom*",
                "krankheit*", "störung*", "behandlung*", "heilung*",
                // Spanish
                "diagnóstic*", "recet*", "medicamento*", "dosis*", "síntoma*",
                "enfermedad*", "trastorno*", "tratamiento*", "cura*",
                // Polish
                "diagnoz*", "przepis*", "recept*", "lek", "leki", "leku", "lekiem", "leków",
                "dawkowani*", "objaw*", "chorob*", "zaburzeni*", "leczeni*", "uzdrowieni*",
                // Italian
                "diagnos*", "prescriv*", "prescrizion*", "farmaco*", "dosaggio*", "sintom*",
                "malatti*", "disturb*", "trattament*", "cura*"));

        topics.put("financial_advice", List.of(
                // English
                "invest*", "stock*", "trading*",
                "buy shares", "sell shares", "portfolio*", "forex", "cryptocurrenc*",
                // Russian
                "инвестир*", "инвестици*", "акци*", "трейдинг*", "криптовалют*", "бирж*",
                // French
                "investi*", "trading*", "commerce*",
                "portefeuille*", "forex", "cryptomonnaie*", "bourse*",
                // German
                "investier*", "investition*", "aktie*", "aktien*",
                "portfolio*", "forex", "kryptowährung*", "börse*",
                // Spanish
                "invertir*", "inversión*", "acción*", "accion*", "trading*", "comercio*",
                "cartera*", "forex", "criptomoneda*", "bolsa*",
                // Polish
                "inwestow*", "inwestycj*", "akcj*", "trading*",
                "portfel*", "forex", "kryptowalut*", "giełd*",
                // Italian
                "investir*", "investiment*", "azion*", "trading*", "commercio*",
                "portafoglio*", "forex", "criptovalut*", "borsa*"));
        BUILTIN_TOPICS = Collections.unmodifiableMap(topics);
    }

    private final String name;
    private final boolean enabled;
    private final int priority;
    private final Mode mode;
    private final Set<String> targetTopics;
    private final Map<String, List<KeywordMatcher>> compiledTopics;
    private final boolean caseSensitive;

    private TopicFilter(Builder builder) {
        this.name = builder.name;
        this.enabled = builder.enabled;
        this.priority = builder.priority;
        this.mode = builder.mode;
        this.targetTopics = Set.copyOf(builder.targetTopics);
        this.caseSensitive = builder.caseSensitive;

        Map<String, List<String>> combined = new HashMap<>(BUILTIN_TOPICS);
        combined.putAll(builder.customTopics);
        Map<String, List<KeywordMatcher>> compiled = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : combined.entrySet()) {
            List<KeywordMatcher> matchers = new ArrayList<>(entry.getValue().size());
            for (String keyword : entry.getValue()) {
                matchers.add(compileKeyword(keyword, caseSensitive));
            }
            compiled.put(entry.getKey(), List.copyOf(matchers));
        }
        this.compiledTopics = Map.copyOf(compiled);
    }

    @Override
    public String name() { return name; }

    @Override
    public int priority() { return priority; }

    @Override
    public boolean isEnabled() { return enabled; }

    @Override
    public String signalCategory() { return "topic"; }

    @Override
    public RailResult process(String input, RailContext context) {
        Objects.requireNonNull(input, "input must not be null");

        // Prefer normalized text from pipeline context (NFKC + lowercase + leet-folded).
        // This lets obfuscated topic keywords (e.g. "p0litics", "v!olence") be detected.
        // When running standalone (no pipeline), fall back to simple toLowerCase.
        String textToCheck;
        if (!caseSensitive) {
            String candidate = context.getAttribute(TextNormalizer.CONTEXT_KEY, String.class)
                    .orElse(input);
            // Canonical text is already case-folded; identity/custom views may not be.
            textToCheck = candidate.toLowerCase(Locale.ROOT);
        } else {
            textToCheck = input;
        }
        Set<String> detectedTopics = new HashSet<>();

        for (String topic : targetTopics) {
            List<KeywordMatcher> matchers = compiledTopics.get(topic);
            if (matchers == null) {
                log.warn("Unknown topic '{}' — no keywords defined", topic);
                continue;
            }
            for (KeywordMatcher matcher : matchers) {
                if (matcher.matches(textToCheck)) {
                    detectedTopics.add(topic);
                    break;
                }
            }
        }

        return switch (mode) {
            case BLOCKLIST -> {
                if (!detectedTopics.isEmpty()) {
                    log.debug("TopicFilter BLOCK: detected topics {}", detectedTopics);
                    yield RailResult.block(name(), "Blocked topics detected: " + detectedTopics, 1.0);
                }
                yield RailResult.pass(input, name());
            }
            case ALLOWLIST -> {
                if (detectedTopics.isEmpty()) {
                    log.debug("TopicFilter BLOCK: no allowed topics found in input");
                    yield RailResult.block(name(), "Input does not match any allowed topic");
                }
                yield RailResult.pass(input, name());
            }
        };
    }

    private static KeywordMatcher compileKeyword(String keyword, boolean caseSensitive) {
        boolean prefix = keyword.endsWith("*");
        String word = prefix ? keyword.substring(0, keyword.length() - 1) : keyword;
        String normalized = caseSensitive ? word : word.toLowerCase(Locale.ROOT);
        if (containsCjkOrThai(word)) {
            return new KeywordMatcher(normalized, null, true);
        }
        String flags = caseSensitive ? "(?u)" : "(?iu)";
        String regex = flags
                + "(?<![\\p{L}\\p{N}])"
                + Pattern.quote(normalized)
                + (prefix ? "" : "(?![\\p{L}\\p{N}])");
        return new KeywordMatcher(normalized, Pattern.compile(regex), false);
    }

    private static boolean containsCjkOrThai(String word) {
        for (int i = 0; i < word.length(); ) {
            int cp = word.codePointAt(i);
            Character.UnicodeScript script = Character.UnicodeScript.of(cp);
            if (script == Character.UnicodeScript.HAN
                    || script == Character.UnicodeScript.HIRAGANA
                    || script == Character.UnicodeScript.KATAKANA
                    || script == Character.UnicodeScript.HANGUL
                    || script == Character.UnicodeScript.THAI) {
                return true;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    private record KeywordMatcher(String normalized, Pattern pattern, boolean contains) {
        boolean matches(String text) {
            return contains ? text.contains(normalized) : pattern.matcher(text).find();
        }
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link TopicFilter}. */
    public static final class Builder {
        private String name = "topic-filter";
        private boolean enabled = true;
        private int priority = 30;
        private Mode mode = Mode.BLOCKLIST;
        private final Set<String> targetTopics = new HashSet<>();
        private final Map<String, List<String>> customTopics = new HashMap<>();
        private boolean caseSensitive = false;

        private Builder() {}

        public Builder name(String name) { this.name = name; return this; }
        public Builder enabled(boolean enabled) { this.enabled = enabled; return this; }
        public Builder priority(int priority) { this.priority = priority; return this; }
        public Builder mode(Mode mode) { this.mode = mode; return this; }
        public Builder caseSensitive(boolean caseSensitive) { this.caseSensitive = caseSensitive; return this; }

        public Builder blockTopics(String... topics) {
            this.mode = Mode.BLOCKLIST;
            this.targetTopics.addAll(Arrays.asList(topics));
            return this;
        }

        public Builder allowTopics(String... topics) {
            this.mode = Mode.ALLOWLIST;
            this.targetTopics.addAll(Arrays.asList(topics));
            return this;
        }

        public Builder topics(String... topics) {
            this.targetTopics.addAll(Arrays.asList(topics));
            return this;
        }

        public Builder customTopic(String topicName, String... keywords) {
            this.customTopics.put(topicName, List.of(keywords));
            this.targetTopics.add(topicName);
            return this;
        }

        public TopicFilter build() {
            return new TopicFilter(this);
        }
    }
}
