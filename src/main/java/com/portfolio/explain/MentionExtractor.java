package com.portfolio.explain;

import com.portfolio.dq.parse.LocaleNumberParser;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the facts stated in explanation text, with their positions, and the inline evidence markers
 * ({@code [ROW-ID.field]}) that bind each fact to one evidence value.
 *
 * <p>Checkable facts are tickers, ISO or full month-name dates, numbers in ASCII digits (with an explicit sign
 * when the text gives one: '+', a minus variant, accounting parentheses, or the words "minus"/"plus") and
 * currencies (ISO codes in any case, unambiguous symbols and names). Facts in a form the verifier cannot check
 * exactly are returned as {@link Type#UNCHECKABLE}, so they are rejected rather than silently skipped: number
 * words ("nine percent"), non-ASCII digits, dates without a year or in a locale-dependent numeric form, relative
 * dates ("today"), ambiguous currencies ("$", "dollars", "¥") and any other leftover digits.
 */
public final class MentionExtractor {

    public enum Type { TICKER, DATE, NUMBER, CURRENCY, UNCHECKABLE }

    /** One fact stated in text, with its span in the original text. */
    public static final class Mention {
        private final Type type;
        private final String text;
        private final String canonical;
        private final BigDecimal number;
        private final boolean signed;
        private final boolean percent;
        private final int start;
        private final int end;
        private final String problem;

        Mention(Type type, String text, String canonical, BigDecimal number, boolean signed, boolean percent,
                int start, int end, String problem) {
            this.type = type;
            this.text = text;
            this.canonical = canonical;
            this.number = number;
            this.signed = signed;
            this.percent = percent;
            this.start = start;
            this.end = end;
            this.problem = problem;
        }

        public Type type() { return type; }
        public String text() { return text; }
        /** ISO date, upper-case ticker or currency code, or plain number; null for UNCHECKABLE. */
        public String canonical() { return canonical; }
        public BigDecimal number() { return number; }
        /** True when the text gave an explicit sign (+, minus variant, parentheses, "minus"/"plus"). */
        public boolean signed() { return signed; }
        /** True when the number is followed by '%' or "percent". */
        public boolean percent() { return percent; }
        public int start() { return start; }
        public int end() { return end; }
        /** Why an UNCHECKABLE mention cannot be checked; null otherwise. */
        public String problem() { return problem; }

        @Override
        public String toString() {
            return type + "(" + text + ")";
        }
    }

    /** An inline evidence marker {@code [ROW-ID.field]}. */
    public static final class Marker {
        private final String rowId;
        private final String field;
        private final int start;
        private final int end;

        Marker(String rowId, String field, int start, int end) {
            this.rowId = rowId;
            this.field = field;
            this.start = start;
            this.end = end;
        }

        public String rowId() { return rowId; }
        public String field() { return field; }
        public int start() { return start; }
        public int end() { return end; }

        @Override
        public String toString() {
            return "[" + rowId + "." + field + "]";
        }
    }

    /** Mentions and markers in text order, plus the text with markers and known ids blanked (same length). */
    public static final class Extraction {
        private final List<Mention> mentions;
        private final List<Marker> markers;
        private final String masked;

        Extraction(List<Mention> mentions, List<Marker> markers, String masked) {
            this.mentions = mentions;
            this.markers = markers;
            this.masked = masked;
        }

        public List<Mention> mentions() { return mentions; }
        public List<Marker> markers() { return markers; }
        /** Original text with markers and known ids replaced by spaces; offsets are unchanged. */
        public String masked() { return masked; }
    }

    public static final Pattern MARKER = Pattern.compile("\\[([A-Za-z0-9_-]+)\\.([A-Za-z_]+)\\]");

    private static final String MONTHS = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?"
            + "|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?";
    private static final int CI = Pattern.CASE_INSENSITIVE;
    private static final Pattern ISO_DATE = Pattern.compile("(?<![\\w-])(\\d{4})-(\\d{2})-(\\d{2})(?![\\w-])");
    private static final Pattern MDY = Pattern.compile("\\b(" + MONTHS + ")\\.? (\\d{1,2})(?:st|nd|rd|th)?,? (\\d{4})\\b", CI);
    private static final Pattern DMY = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)? (?:of )?(" + MONTHS + ")\\.?,? (\\d{4})\\b", CI);
    private static final Pattern PARTIAL_DATE = Pattern.compile("\\b(?:(?:" + MONTHS + ")\\.? \\d{1,2}(?:st|nd|rd|th)?"
            + "|\\d{1,2}(?:st|nd|rd|th)? (?:of )?(?:" + MONTHS + ")\\b\\.?|(?:" + MONTHS + ")\\.? \\d{4})(?![\\w])", CI);
    private static final Pattern NUMERIC_DATE = Pattern.compile("(?<![\\w.])\\d{1,4}[/.]\\d{1,2}[/.]\\d{1,4}(?![\\w])");
    private static final Pattern RELATIVE_DATE = Pattern.compile("\\b(today|yesterday|tomorrow|tonight|"
            + "(?:this|last|next) (?:week|month|quarter|year|session))\\b", CI);

    private static final Set<String> ISO_CURRENCIES = Set.of("USD", "EUR", "GBP", "JPY", "CHF", "CAD", "AUD", "HKD",
            "CNY", "SEK", "NOK", "DKK", "INR", "SGD", "NZD");
    private static final Pattern CURRENCY_CODE = Pattern.compile("(?<![A-Za-z0-9_-])(" + String.join("|", ISO_CURRENCIES)
            + ")(?![A-Za-z0-9_-])", CI);
    /** Unambiguous currency symbols; longest are matched first. */
    private static final Map<String, String> CURRENCY_SYMBOLS = new LinkedHashMap<>();
    /** Symbols that name several currencies. */
    private static final List<String> AMBIGUOUS_SYMBOLS = List.of("$", "\u00A5", "\uFFE5", "kr");
    private static final Map<Pattern, String> CURRENCY_WORDS = new LinkedHashMap<>();
    private static final Pattern AMBIGUOUS_CURRENCY_WORD = Pattern.compile(
            "\\b(dollars?|bucks|pounds?|francs?|rupees?|kron(?:a|or|e|er)|cents?)\\b", CI);

    private static final Pattern UPPER_TICKER = Pattern.compile(
            "(?<![A-Za-z0-9_-])([A-Z][A-Z0-9]{1,9}(?:[-.][A-Z0-9]{1,9})?)(?![A-Za-z0-9_-])");
    /** Upper-case words that are not tickers. */
    private static final Set<String> STOP = Set.of("UI", "PASS", "FAIL", "ERROR", "WARN", "INFO", "ISO", "JSON", "HTML",
            "CSV", "XLSX", "ID", "IDS", "OK", "NA", "US", "UK", "EU", "UTC", "GMT", "AM", "PM", "NO", "NOT", "AND", "OR",
            "THE", "REPORT", "POLICY", "NO_FINDINGS", "ALL", "ONLY", "NEW", "NONE", "NULL", "ABSTAIN", "EXPLAINED",
            "ACCEPTED", "REJECTED");

    private static final Pattern NUMBER_WORD = Pattern.compile("\\b(zero|one|two|three|four|five|six|seven|eight|nine|ten|"
            + "eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|"
            + "sixty|seventy|eighty|ninety|hundred|thousand|million|billion|trillion|dozens?|half|twice|double[ds]?|"
            + "triple[ds]?|halved)\\b", CI);
    private static final String MINUS = "-" + LocaleNumberParser.MINUS_VARIANTS;
    private static final Pattern NUMBER = Pattern.compile("(?<![\\w.])"
            + "(?:(minus|plus|negative|positive)\\s+)?"
            + "(\\()?"
            + "([+\\-" + LocaleNumberParser.MINUS_VARIANTS + "]\\s?)?"
            + "(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)"
            + "(\\))?"
            + "(\\s?(?:%|percent\\b|per cent\\b))?"
            + "(\\))?", CI);

    static {
        String[][] symbols = {{"US$", "USD"}, {"USD$", "USD"}, {"CA$", "CAD"}, {"C$", "CAD"}, {"AU$", "AUD"},
                {"A$", "AUD"}, {"HK$", "HKD"}, {"SG$", "SGD"}, {"S$", "SGD"}, {"NZ$", "NZD"}, {"\u20AC", "EUR"},
                {"\u00A3", "GBP"}, {"\u20B9", "INR"}};
        for (String[] s : symbols) {
            CURRENCY_SYMBOLS.put(s[0], s[1]);
        }
        String[][] words = {{"u\\.?s\\.? dollars?", "USD"}, {"american dollars?", "USD"}, {"canadian dollars?", "CAD"},
                {"australian dollars?", "AUD"}, {"hong kong dollars?", "HKD"}, {"singapore dollars?", "SGD"},
                {"new zealand dollars?", "NZD"}, {"euros?", "EUR"}, {"pounds? sterling", "GBP"}, {"british pounds?", "GBP"},
                {"sterling", "GBP"}, {"japanese yen", "JPY"}, {"yen", "JPY"}, {"swiss francs?", "CHF"},
                {"chinese yuan", "CNY"}, {"yuan", "CNY"}, {"renminbi", "CNY"}, {"indian rupees?", "INR"},
                {"swedish kron(?:a|or)", "SEK"}, {"norwegian kron(?:e|er)", "NOK"}, {"danish kron(?:e|er)", "DKK"}};
        for (String[] w : words) {
            CURRENCY_WORDS.put(Pattern.compile("\\b" + w[0] + "\\b", CI), w[1]);
        }
    }

    private MentionExtractor() {
    }

    /** Convenience form without known symbols (lower-case tickers are then only found by their upper-case form). */
    public static List<Mention> extract(String text, Collection<String> knownIds) {
        return analyse(text, knownIds, List.of()).mentions();
    }

    /**
     * @param knownIds     row ids, finding codes and the case id: blanked before extraction (they are references)
     * @param knownSymbols tickers of the case; also found in lower or mixed case ("syn-dlta")
     */
    public static Extraction analyse(String text, Collection<String> knownIds, Collection<String> knownSymbols) {
        List<Mention> out = new ArrayList<>();
        List<Marker> markers = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return new Extraction(out, markers, text == null ? "" : text);
        }
        StringBuilder s = new StringBuilder(text);
        Matcher mk = MARKER.matcher(text);
        while (mk.find()) {
            markers.add(new Marker(mk.group(1), mk.group(2), mk.start(), mk.end()));
        }
        blank(s, MARKER);
        List<String> ids = new ArrayList<>(knownIds);
        ids.sort(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        for (String id : ids) {
            blank(s, Pattern.compile("(?<![A-Za-z0-9_-])" + Pattern.quote(id) + "(?![A-Za-z0-9_-])"));
        }
        String masked = s.toString();

        nonAsciiNumerals(s, out);
        uncheckable(s, out, RELATIVE_DATE, "relative date; state the ISO date with its evidence marker");
        Matcher m = ISO_DATE.matcher(s);
        while (m.find()) {
            out.add(date(m, isoDate(m.group(1), m.group(2), m.group(3))));
        }
        blank(s, ISO_DATE);
        m = MDY.matcher(s);
        while (m.find()) {
            out.add(date(m, isoDate(m.group(3), month(m.group(1)), m.group(2))));
        }
        blank(s, MDY);
        m = DMY.matcher(s);
        while (m.find()) {
            out.add(date(m, isoDate(m.group(3), month(m.group(2)), m.group(1))));
        }
        blank(s, DMY);
        uncheckable(s, out, PARTIAL_DATE, "date without a day or a year cannot be checked");
        uncheckable(s, out, NUMERIC_DATE, "numeric date in a locale-dependent form; use ISO yyyy-MM-dd");

        currencies(s, out);
        tickers(s, out, knownSymbols);
        uncheckable(s, out, NUMBER_WORD, "number written in words; write it in digits with its evidence marker");
        numbers(s, out);
        Matcher left = Pattern.compile("\\d+").matcher(s);
        while (left.find()) {
            out.add(new Mention(Type.UNCHECKABLE, wordAround(text, left.start(), left.end()), null, null, false, false,
                    left.start(), left.end(), "digits that are not a recognised number, date or ticker"));
        }
        out.sort(Comparator.comparingInt(Mention::start));
        return new Extraction(out, markers, masked);
    }

    // ------------------------------------------------------------------ parts

    private static void nonAsciiNumerals(StringBuilder s, List<Mention> out) {
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (isNonAsciiNumeral(c)) {
                int j = i;
                while (j < s.length() && (isNonAsciiNumeral(s.charAt(j)) || Character.isDigit(s.charAt(j))
                        || s.charAt(j) == '.' || s.charAt(j) == ',')) {
                    j++;
                }
                out.add(new Mention(Type.UNCHECKABLE, s.substring(i, j), null, null, false, false, i, j,
                        "non-ASCII digits cannot be checked; use 0-9"));
                for (int k = i; k < j; k++) {
                    s.setCharAt(k, ' ');
                }
                i = j;
            } else {
                i++;
            }
        }
    }

    private static boolean isNonAsciiNumeral(char c) {
        int t = Character.getType(c);
        return (t == Character.DECIMAL_DIGIT_NUMBER && (c < '0' || c > '9')) || t == Character.OTHER_NUMBER
                || t == Character.LETTER_NUMBER;
    }

    private static void currencies(StringBuilder s, List<Mention> out) {
        for (Map.Entry<Pattern, String> w : CURRENCY_WORDS.entrySet()) {
            Matcher m = w.getKey().matcher(s);
            while (m.find()) {
                out.add(new Mention(Type.CURRENCY, m.group(), w.getValue(), null, false, false, m.start(), m.end(), null));
            }
            blank(s, w.getKey());
        }
        uncheckable(s, out, AMBIGUOUS_CURRENCY_WORD, "currency word names several currencies; use the ISO code");
        List<String> symbols = new ArrayList<>(CURRENCY_SYMBOLS.keySet());
        symbols.sort(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        for (String sym : symbols) {
            int at;
            while ((at = s.indexOf(sym)) >= 0) {
                out.add(new Mention(Type.CURRENCY, sym, CURRENCY_SYMBOLS.get(sym), null, false, false, at, at + sym.length(), null));
                blankRange(s, at, at + sym.length());
            }
        }
        for (String sym : AMBIGUOUS_SYMBOLS) {
            Pattern p = Pattern.compile(Character.isLetter(sym.charAt(0)) ? "\\b" + Pattern.quote(sym) + "\\b" : Pattern.quote(sym));
            uncheckable(s, out, p, "currency symbol '" + sym + "' names several currencies; use the ISO code");
        }
        Matcher m = CURRENCY_CODE.matcher(s);
        while (m.find()) {
            out.add(new Mention(Type.CURRENCY, m.group(1), m.group(1).toUpperCase(Locale.ROOT), null, false, false,
                    m.start(), m.end(), null));
        }
        blank(s, CURRENCY_CODE);
    }

    private static void tickers(StringBuilder s, List<Mention> out, Collection<String> knownSymbols) {
        Matcher m = UPPER_TICKER.matcher(s);
        List<int[]> spans = new ArrayList<>();
        while (m.find()) {
            String t = m.group(1);
            if (!STOP.contains(t)) {
                out.add(new Mention(Type.TICKER, t, t, null, false, false, m.start(), m.end(), null));
                spans.add(new int[]{m.start(), m.end()});
            }
        }
        for (int[] span : spans) {
            blankRange(s, span[0], span[1]);
        }
        // the case's own symbols in any letter case, and anything sharing their prefix ("syn-zulu")
        Set<String> prefixes = new TreeSet<>();
        List<String> symbols = new ArrayList<>();
        for (String sym : knownSymbols) {
            if (sym == null) {
                continue;
            }
            symbols.add(Pattern.quote(sym));
            int dash = sym.indexOf('-');
            if (dash > 0) {
                prefixes.add(Pattern.quote(sym.substring(0, dash + 1)) + "[A-Za-z0-9]{1,9}");
            }
        }
        symbols.addAll(prefixes);
        if (!symbols.isEmpty()) {
            Pattern p = Pattern.compile("(?<![A-Za-z0-9_-])(" + String.join("|", symbols) + ")(?![A-Za-z0-9_-])", CI);
            Matcher lm = p.matcher(s);
            while (lm.find()) {
                out.add(new Mention(Type.TICKER, lm.group(1), lm.group(1).toUpperCase(Locale.ROOT), null, false, false,
                        lm.start(), lm.end(), null));
            }
            blank(s, p);
        }
    }

    private static void numbers(StringBuilder s, List<Mention> out) {
        Matcher m = NUMBER.matcher(s);
        List<int[]> spans = new ArrayList<>();
        while (m.find()) {
            String word = m.group(1) == null ? null : m.group(1).toLowerCase(Locale.ROOT);
            boolean open = m.group(2) != null;
            String signChar = m.group(3) == null ? "" : m.group(3).strip();
            boolean closeInner = m.group(5) != null;
            boolean percent = m.group(6) != null;
            boolean closeOuter = m.group(7) != null;
            int start = m.start();
            int end = m.end();
            BigDecimal value = new BigDecimal(m.group(4).replace(",", ""));
            String problem = null;
            boolean wrapped = open && (closeInner || closeOuter);
            // "(2.20)" or "(2.20)%" with no other sign is accounting notation for a negative value
            boolean accounting = wrapped && signChar.isEmpty() && word == null;
            if (open && !accounting) {
                start = m.start(2) + 1; // an aside such as "(17 days)" or "(+2.20%)"
            }
            if (!accounting && (closeInner || closeOuter)) {
                end = closeOuter ? m.start(7) : m.start(5); // closing parenthesis of an aside, e.g. "(up 2.2%)"
                if (closeInner && percent) {
                    percent = false; // "2.20)%" outside accounting notation is not a percent value
                    end = m.start(5);
                }
            }
            boolean signed = !signChar.isEmpty() || accounting || word != null;
            boolean negative = (!signChar.isEmpty() && MINUS.indexOf(signChar.charAt(0)) >= 0) || accounting
                    || "minus".equals(word) || "negative".equals(word);
            if (word != null && !signChar.isEmpty()) {
                problem = "sign given twice ('" + word + "' and '" + signChar + "')";
            }
            if (end < s.length() && Character.isLetter(s.charAt(end)) && !percent) {
                problem = "number with a letter suffix ('" + wordAround(s.toString(), start, end) + "')";
            }
            if (negative) {
                value = value.negate();
            }
            String shown = s.substring(start, end).strip();
            out.add(problem == null
                    ? new Mention(Type.NUMBER, shown, value.toPlainString(), value, signed, percent, start, end, null)
                    : new Mention(Type.UNCHECKABLE, shown, null, null, false, false, start, end, problem));
            spans.add(new int[]{start, end});
        }
        for (int[] span : spans) {
            blankRange(s, span[0], span[1]);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static Mention date(Matcher m, String iso) {
        return iso.startsWith("invalid:")
                ? new Mention(Type.UNCHECKABLE, m.group(), null, null, false, false, m.start(), m.end(), "not a real date")
                : new Mention(Type.DATE, m.group(), iso, null, false, false, m.start(), m.end(), null);
    }

    private static void uncheckable(StringBuilder s, List<Mention> out, Pattern p, String problem) {
        Matcher m = p.matcher(s);
        List<int[]> spans = new ArrayList<>();
        while (m.find()) {
            out.add(new Mention(Type.UNCHECKABLE, m.group(), null, null, false, false, m.start(), m.end(), problem));
            spans.add(new int[]{m.start(), m.end()});
        }
        for (int[] span : spans) {
            blankRange(s, span[0], span[1]);
        }
    }

    /** Canonical ISO form, or "invalid:..." for an impossible date. */
    private static String isoDate(String y, String mo, String d) {
        try {
            return LocalDate.of(Integer.parseInt(y), Integer.parseInt(mo), Integer.parseInt(d)).toString();
        } catch (DateTimeException | NumberFormatException e) {
            return "invalid:" + y + "-" + mo + "-" + d;
        }
    }

    private static String month(String name) {
        String n = name.toLowerCase(Locale.ROOT).substring(0, 3);
        int i = List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec").indexOf(n);
        return Integer.toString(i + 1);
    }

    private static String wordAround(String text, int start, int end) {
        int a = start;
        int b = end;
        while (a > 0 && !Character.isWhitespace(text.charAt(a - 1))) {
            a--;
        }
        while (b < text.length() && !Character.isWhitespace(text.charAt(b))) {
            b++;
        }
        return text.substring(a, b);
    }

    private static void blank(StringBuilder s, Pattern p) {
        Matcher m = p.matcher(s);
        List<int[]> spans = new ArrayList<>();
        while (m.find()) {
            spans.add(new int[]{m.start(), m.end()});
        }
        for (int[] span : spans) {
            blankRange(s, span[0], span[1]);
        }
    }

    private static void blankRange(StringBuilder s, int from, int to) {
        for (int i = from; i < to; i++) {
            s.setCharAt(i, ' ');
        }
    }
}
