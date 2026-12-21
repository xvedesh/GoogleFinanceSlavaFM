package com.portfolio.explain;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the checkable facts stated in free text: tickers, dates, numbers (with sign or direction words) and
 * currencies. Known row ids and finding codes are removed first, so "UI-S-04" is not read as a ticker or number.
 * The verifier then requires every mention to be backed by a citation of the same claim.
 */
public final class MentionExtractor {

    public enum Type { TICKER, DATE, NUMBER, CURRENCY }

    /** One fact stated in text. For numbers, {@code signed} says whether the text carried an explicit sign. */
    public static final class Mention {
        private final Type type;
        private final String text;
        private final String canonical;
        private final BigDecimal number;
        private final boolean signed;
        private final int directionHint;

        Mention(Type type, String text, String canonical, BigDecimal number, boolean signed, int directionHint) {
            this.type = type;
            this.text = text;
            this.canonical = canonical;
            this.number = number;
            this.signed = signed;
            this.directionHint = directionHint;
        }

        public Type type() { return type; }
        public String text() { return text; }
        public String canonical() { return canonical; }
        public BigDecimal number() { return number; }
        public boolean signed() { return signed; }
        /** -1 / +1 when an unsigned number follows a falling / rising word ("fell 2.11%"), else 0. */
        public int directionHint() { return directionHint; }

        @Override
        public String toString() {
            return type + "(" + text + ")";
        }
    }

    private static final String MONTHS = "Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|June?|July?|Aug(?:ust)?"
            + "|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?";
    private static final Pattern ISO_DATE = Pattern.compile("(?<![\\w-])(\\d{4})-(\\d{2})-(\\d{2})(?![\\w-])");
    private static final Pattern MDY = Pattern.compile("\\b(" + MONTHS + ")\\.? (\\d{1,2}),? (\\d{4})\\b");
    private static final Pattern DMY = Pattern.compile("\\b(\\d{1,2}) (" + MONTHS + ")\\.? (\\d{4})\\b");

    private static final Set<String> ISO_CURRENCIES = Set.of("USD", "EUR", "GBP", "JPY", "CHF", "CAD", "AUD", "HKD",
            "CNY", "SEK", "NOK", "DKK", "INR", "SGD", "NZD");
    private static final Pattern CURRENCY_CODE = Pattern.compile("(?<![A-Za-z0-9_-])(" + String.join("|", ISO_CURRENCIES) + ")(?![A-Za-z0-9_-])");
    private static final Map<String, String> CURRENCY_SYMBOLS = Map.of("US$", "USD", "CA$", "CAD", "A$", "AUD",
            "HK$", "HKD", "$", "USD", "\u20AC", "EUR", "\u00A3", "GBP", "\u00A5", "JPY");

    private static final Pattern TICKER = Pattern.compile("(?<![A-Za-z0-9_-])([A-Z][A-Z0-9]{1,9}(?:[-.][A-Z0-9]{1,9})?)(?![A-Za-z0-9_-])");
    /** Upper-case words that are not tickers. */
    private static final Set<String> STOP = Set.of("UI", "PASS", "FAIL", "ERROR", "WARN", "INFO", "ISO", "JSON", "HTML",
            "CSV", "XLSX", "ID", "IDS", "OK", "NA", "US", "UK", "EU", "UTC", "GMT", "AM", "PM", "NO", "NOT", "AND", "OR",
            "THE", "REPORT", "POLICY", "NO_FINDINGS");

    private static final Pattern NUMBER = Pattern.compile(
            "(?<![\\w.,])([+\\-\u2212]\\s?)?(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)(?![\\w])");
    private static final Pattern FALLING = Pattern.compile("\\b(fell|falls|fall|falling|down|dropped|drop|drops|declined|declines|decline|lower|lost|loss|negative|minus|decreased|decrease|decreases)\\b");
    private static final Pattern RISING = Pattern.compile("\\b(rose|rise|rises|rising|up|gained|gain|gains|higher|increased|increase|increases|positive|plus|climbed|advanced)\\b");

    private MentionExtractor() {
    }

    /**
     * @param knownIds row ids and finding codes to blank out before extraction
     */
    public static List<Mention> extract(String text, Collection<String> knownIds) {
        List<Mention> out = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return out;
        }
        StringBuilder s = new StringBuilder(text);
        List<String> ids = new ArrayList<>(knownIds);
        ids.sort(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        for (String id : ids) {
            blank(s, Pattern.compile("(?<![A-Za-z0-9_-])" + Pattern.quote(id) + "(?![A-Za-z0-9_-])"));
        }
        // dates first, so their digits are not read as numbers
        Matcher m = ISO_DATE.matcher(s);
        while (m.find()) {
            out.add(date(m.group(), isoDate(m.group(1), m.group(2), m.group(3))));
        }
        blank(s, ISO_DATE);
        m = MDY.matcher(s);
        while (m.find()) {
            out.add(date(m.group(), isoDate(m.group(3), month(m.group(1)), m.group(2))));
        }
        blank(s, MDY);
        m = DMY.matcher(s);
        while (m.find()) {
            out.add(date(m.group(), isoDate(m.group(3), month(m.group(2)), m.group(1))));
        }
        blank(s, DMY);
        // currencies
        m = CURRENCY_CODE.matcher(s);
        while (m.find()) {
            out.add(new Mention(Type.CURRENCY, m.group(1), m.group(1), null, false, 0));
        }
        blank(s, CURRENCY_CODE);
        List<String> symbols = new ArrayList<>(CURRENCY_SYMBOLS.keySet());
        symbols.sort(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        for (String sym : symbols) {
            int at;
            while ((at = s.indexOf(sym)) >= 0) {
                out.add(new Mention(Type.CURRENCY, sym, CURRENCY_SYMBOLS.get(sym), null, false, 0));
                for (int i = at; i < at + sym.length(); i++) {
                    s.setCharAt(i, ' ');
                }
            }
        }
        // tickers
        m = TICKER.matcher(s);
        while (m.find()) {
            String t = m.group(1);
            if (!STOP.contains(t)) {
                out.add(new Mention(Type.TICKER, t, t, null, false, 0));
            }
        }
        blank(s, TICKER);
        // numbers
        String lower = s.toString().toLowerCase(Locale.ROOT);
        m = NUMBER.matcher(s);
        while (m.find()) {
            String sign = m.group(1) == null ? "" : m.group(1).strip();
            BigDecimal value = new BigDecimal(m.group(2).replace(",", ""));
            boolean signed = !sign.isEmpty();
            if ("-".equals(sign) || "\u2212".equals(sign)) {
                value = value.negate();
            }
            int hint = signed ? 0 : directionBefore(lower, m.start());
            out.add(new Mention(Type.NUMBER, m.group().strip(), value.toPlainString(), value, signed, hint));
        }
        return out;
    }

    private static Mention date(String text, String iso) {
        return new Mention(Type.DATE, text, iso, null, false, 0);
    }

    /** Canonical ISO form, or the raw text marked invalid (it will then match no citation). */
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

    /**
     * Looks for a falling/rising word in the same clause, just before the number (back to the previous
     * '.', ',', ';' or ':', at most 40 characters); the nearest one wins.
     */
    private static int directionBefore(String lower, int start) {
        String window = lower.substring(Math.max(0, start - 40), start);
        int cut = Math.max(Math.max(window.lastIndexOf('.'), window.lastIndexOf(',')),
                Math.max(window.lastIndexOf(';'), window.lastIndexOf(':')));
        if (cut >= 0) {
            window = window.substring(cut + 1);
        }
        int fall = lastMatch(FALLING, window);
        int rise = lastMatch(RISING, window);
        if (fall < 0 && rise < 0) {
            return 0;
        }
        return fall > rise ? -1 : 1;
    }

    private static int lastMatch(Pattern p, String s) {
        Matcher m = p.matcher(s);
        int last = -1;
        while (m.find()) {
            last = m.start();
        }
        return last;
    }

    private static void blank(StringBuilder s, Pattern p) {
        Matcher m = p.matcher(s);
        List<int[]> spans = new ArrayList<>();
        while (m.find()) {
            spans.add(new int[]{m.start(), m.end()});
        }
        for (int[] span : spans) {
            for (int i = span[0]; i < span[1]; i++) {
                s.setCharAt(i, ' ');
            }
        }
    }
}
