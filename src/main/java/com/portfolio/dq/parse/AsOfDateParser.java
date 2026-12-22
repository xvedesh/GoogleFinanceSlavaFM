package com.portfolio.dq.parse;

import com.portfolio.dq.model.ParsedValue;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses an as-of date with the patterns declared for the source locale (STRICT resolver). "01/02/2026" means
 * January 2 for en-US and February 1 for en-GB, so a date is never parsed without its declared locale.
 *
 * <p>English month names are read from an explicit table ({@link #ENGLISH_MONTHS}), not from the JDK's locale
 * data. The JDK data changes between versions: on JDK 17+ en-GB formats September as "Sept", so a JDK-driven
 * "d MMM uuuu" pattern rejects "4 Sep 2026" on one JDK and accepts it on another. Both "Sep" and "Sept" are
 * accepted here, with or without a trailing period, on every JDK.
 */
public final class AsOfDateParser {

    /** Lower-case English month names and abbreviations, including both "sep" and "sept". */
    static final Map<String, Integer> ENGLISH_MONTHS = new LinkedHashMap<>();

    private static final Map<String, List<String>> NUMERIC_PATTERNS = new LinkedHashMap<>();
    private static final Map<String, List<String>> DESCRIBED = new LinkedHashMap<>();

    private static final String MONTH_WORD = "([A-Za-z]{3,9})\\.?";
    /** "Dec 4, 2026" / "December 4, 2026" */
    private static final Pattern MONTH_DAY_YEAR = Pattern.compile(MONTH_WORD + " (\\d{1,2}), (\\d{4})");
    /** "4 Dec 2026" / "4 December 2026" */
    private static final Pattern DAY_MONTH_YEAR = Pattern.compile("(\\d{1,2}) " + MONTH_WORD + " (\\d{4})");

    static {
        String[][] months = {
                {"jan", "january"}, {"feb", "february"}, {"mar", "march"}, {"apr", "april"}, {"may"},
                {"jun", "june"}, {"jul", "july"}, {"aug", "august"}, {"sep", "sept", "september"},
                {"oct", "october"}, {"nov", "november"}, {"dec", "december"}};
        for (int i = 0; i < months.length; i++) {
            for (String name : months[i]) {
                ENGLISH_MONTHS.put(name, i + 1);
            }
        }
        NUMERIC_PATTERNS.put(NumberFormatSpec.CANONICAL, List.of("uuuu-MM-dd"));
        NUMERIC_PATTERNS.put("en-US", List.of("uuuu-MM-dd", "MM/dd/uuuu"));
        NUMERIC_PATTERNS.put("en-GB", List.of("uuuu-MM-dd", "dd/MM/uuuu"));
        NUMERIC_PATTERNS.put("de-DE", List.of("uuuu-MM-dd", "dd.MM.uuuu", "d.M.uuuu"));
        NUMERIC_PATTERNS.put("fr-FR", List.of("uuuu-MM-dd", "dd/MM/uuuu"));
        NUMERIC_PATTERNS.put("de-CH", List.of("uuuu-MM-dd", "dd.MM.uuuu"));
        DESCRIBED.put("en-US", List.of("uuuu-MM-dd", "MMM d, uuuu", "MMMM d, uuuu", "MM/dd/uuuu"));
        DESCRIBED.put("en-GB", List.of("uuuu-MM-dd", "d MMM uuuu", "d MMMM uuuu", "dd/MM/uuuu"));
    }

    private AsOfDateParser() {
    }

    /** The accepted forms for a locale, as shown in error messages (month names come from the explicit table). */
    public static List<String> patternsFor(NumberFormatSpec spec) {
        List<String> p = DESCRIBED.containsKey(spec.tag()) ? DESCRIBED.get(spec.tag()) : NUMERIC_PATTERNS.get(spec.tag());
        return p == null ? List.of("uuuu-MM-dd") : Collections.unmodifiableList(new ArrayList<>(p));
    }

    public static ParsedValue<LocalDate> parse(String raw, NumberFormatSpec spec) {
        if (raw == null || raw.isBlank()) {
            return ParsedValue.missing(raw);
        }
        String s = raw.strip();
        List<String> numeric = NUMERIC_PATTERNS.get(spec.tag());
        for (String pattern : numeric == null ? List.of("uuuu-MM-dd") : numeric) {
            try {
                DateTimeFormatter f = DateTimeFormatter.ofPattern(pattern, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
                return ParsedValue.ok(LocalDate.parse(s, f), raw);
            } catch (DateTimeParseException ignored) {
                // try the next declared pattern; failure is reported below with all patterns tried
            }
        }
        if ("en-US".equals(spec.tag()) || "en-GB".equals(spec.tag())) {
            Matcher m = ("en-US".equals(spec.tag()) ? MONTH_DAY_YEAR : DAY_MONTH_YEAR).matcher(s);
            if (m.matches()) {
                boolean us = "en-US".equals(spec.tag());
                String monthWord = (us ? m.group(1) : m.group(2)).toLowerCase(Locale.ROOT);
                Integer month = ENGLISH_MONTHS.get(monthWord);
                if (month == null) {
                    return ParsedValue.invalid(raw, "unknown month name '" + (us ? m.group(1) : m.group(2)) + "' for " + spec.tag());
                }
                int day = Integer.parseInt(us ? m.group(2) : m.group(1));
                try {
                    return ParsedValue.ok(LocalDate.of(Integer.parseInt(m.group(3)), month, day), raw);
                } catch (DateTimeException e) {
                    return ParsedValue.invalid(raw, "no such date for " + spec.tag() + ": " + e.getMessage());
                }
            }
        }
        return ParsedValue.invalid(raw, "not a date in the patterns declared for " + spec.tag() + " " + patternsFor(spec));
    }
}
