package com.portfolio.dq.parse;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Declared number format of a source. The separator table is explicit on purpose: JDK locale data (CLDR)
 * differs between JDK versions (e.g. fr-FR grouping is U+00A0 on some JDKs and U+202F on others), and a
 * data-quality check must not change meaning when the JDK is upgraded.
 */
public final class NumberFormatSpec {

    /** Canonical machine format used by reference feeds: '.' decimal, no grouping. */
    public static final String CANONICAL = "und";

    private static final Map<String, NumberFormatSpec> SUPPORTED = new LinkedHashMap<>();
    private static final Map<String, String> ALIASES = new LinkedHashMap<>();

    static {
        register(new NumberFormatSpec(CANONICAL, '.', "", Locale.ROOT));
        register(new NumberFormatSpec("en-US", '.', ",", Locale.US));
        register(new NumberFormatSpec("en-GB", '.', ",", Locale.UK));
        register(new NumberFormatSpec("de-DE", ',', ".", Locale.GERMANY));
        register(new NumberFormatSpec("fr-FR", ',', " \u00A0\u202F", Locale.FRANCE));
        register(new NumberFormatSpec("de-CH", '.', "'\u2019", Locale.forLanguageTag("de-CH")));
        ALIASES.put("en", "en-US");
        ALIASES.put("de", "de-DE");
        ALIASES.put("fr", "fr-FR");
    }

    private final String tag;
    private final char decimalSeparator;
    private final String groupingSeparators;
    private final Locale locale;

    private NumberFormatSpec(String tag, char decimalSeparator, String groupingSeparators, Locale locale) {
        this.tag = tag;
        this.decimalSeparator = decimalSeparator;
        this.groupingSeparators = groupingSeparators;
        this.locale = locale;
    }

    private static void register(NumberFormatSpec spec) {
        SUPPORTED.put(spec.tag, spec);
    }

    /** Resolves a declared BCP-47 tag; unsupported tags fail loudly instead of silently guessing a format. */
    public static NumberFormatSpec forTag(String tag) {
        Objects.requireNonNull(tag, "locale tag");
        String key = ALIASES.getOrDefault(tag, tag);
        NumberFormatSpec spec = SUPPORTED.get(key);
        if (spec == null) {
            throw new IllegalArgumentException("Unsupported locale tag '" + tag + "'; supported: " + supportedTags());
        }
        return spec;
    }

    public static Set<String> supportedTags() {
        return Collections.unmodifiableSet(SUPPORTED.keySet());
    }

    public String tag() { return tag; }
    public char decimalSeparator() { return decimalSeparator; }
    public boolean isGroupingSeparator(char c) { return groupingSeparators.indexOf(c) >= 0; }
    public boolean isCanonical() { return CANONICAL.equals(tag); }
    public Locale locale() { return locale; }

    @Override
    public String toString() {
        return tag;
    }
}
