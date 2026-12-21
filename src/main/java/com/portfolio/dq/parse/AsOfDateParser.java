package com.portfolio.dq.parse;

import com.portfolio.dq.model.ParsedValue;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses an as-of date with the patterns declared for the source locale (STRICT resolver). "01/02/2026" means
 * January 2 for en-US and February 1 for en-GB, so a date is never parsed without its declared locale.
 */
public final class AsOfDateParser {

    private static final Map<String, List<String>> PATTERNS = new LinkedHashMap<>();

    static {
        PATTERNS.put(NumberFormatSpec.CANONICAL, List.of("uuuu-MM-dd"));
        PATTERNS.put("en-US", List.of("uuuu-MM-dd", "MMM d, uuuu", "MMMM d, uuuu", "MM/dd/uuuu"));
        PATTERNS.put("en-GB", List.of("uuuu-MM-dd", "d MMM uuuu", "d MMMM uuuu", "dd/MM/uuuu"));
        PATTERNS.put("de-DE", List.of("uuuu-MM-dd", "dd.MM.uuuu", "d.M.uuuu"));
        PATTERNS.put("fr-FR", List.of("uuuu-MM-dd", "dd/MM/uuuu"));
        PATTERNS.put("de-CH", List.of("uuuu-MM-dd", "dd.MM.uuuu"));
    }

    private AsOfDateParser() {
    }

    public static List<String> patternsFor(NumberFormatSpec spec) {
        List<String> p = PATTERNS.get(spec.tag());
        return p == null ? List.of("uuuu-MM-dd") : Collections.unmodifiableList(new ArrayList<>(p));
    }

    public static ParsedValue<LocalDate> parse(String raw, NumberFormatSpec spec) {
        if (raw == null || raw.isBlank()) {
            return ParsedValue.missing(raw);
        }
        String s = raw.strip();
        for (String pattern : patternsFor(spec)) {
            try {
                DateTimeFormatter f = DateTimeFormatter.ofPattern(pattern, spec.locale())
                        .withResolverStyle(ResolverStyle.STRICT);
                return ParsedValue.ok(LocalDate.parse(s, f), raw);
            } catch (DateTimeParseException ignored) {
                // try the next declared pattern; failure is reported below with all patterns tried
            }
        }
        return ParsedValue.invalid(raw, "not a date in the patterns declared for " + spec.tag() + " " + patternsFor(spec));
    }
}
