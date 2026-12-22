package com.portfolio.explain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks the facts stated in one text (a claim or the summary) against the evidence their inline markers point to.
 * Added after review: in v1 a stated value only had to equal some citation of the claim, so a correct value could be
 * attributed to the wrong ticker, source or field, and direction words were checked only before the number.
 *
 * <p>For each stated fact the checker requires a marker {@code [ROW.field]} right after it and then checks:
 * <ul>
 *   <li>value: equal to the marked evidence (numbers by value including sign, dates as ISO dates, ISO currency
 *       codes, tickers case-insensitively, quoted text exactly);</li>
 *   <li>field type: tickers mark symbol fields, dates date fields, currencies currency fields, numbers numeric
 *       fields; a "%" value marks a percent field; a value with a "day(s)" unit marks a *_days field; a number next
 *       to a currency marks a money field; "dated"/"as of" marks as_of and "reference date" marks reference_date;</li>
 *   <li>ticker: a value of a quote or watchlist row is stated about that row's ticker (the nearest ticker in the
 *       sentence, preferring the one before the value);</li>
 *   <li>source: when the clause (or a fact-free clause next to it, as in "On the page, ...") names a source ("page",
 *       "feed", "watchlist"), it is the source of the marked row;</li>
 *   <li>sign: a non-zero change value carries an explicit sign; direction words anywhere in the clause agree with
 *       the evidence sign; the words right before the value and right after its marker are neutral or agree.</li>
 * </ul>
 * Not checked (stated limits): negation ("does not show +2.20%"), direction or relation words that are not in the
 * clause of a stated change value ("SYN-X fell" with no number, "the same as the feed"), unlisted direction words that
 * are not right next to the value, and any other meaning that needs real language understanding.
 */
final class TextChecker {

    static final Set<String> SIGNED_FIELDS = Set.of("change", "change_percent", "ui_change", "feed_change",
            "ui_change_percent", "feed_change_percent", "computed_change_percent");
    static final Set<String> MONEY_FIELDS = Set.of("price", "change", "ui_change", "feed_change", "abs_difference",
            "implied_previous_close", "price_tolerance");

    private static final int CI = Pattern.CASE_INSENSITIVE;
    /** What may sit between a fact and its marker. */
    private static final Pattern GAP = Pattern.compile("\\s*(?:%|\\s?percent|\\s?per cent)?\\s*(?:(?:-|\\s)days?)?\\s*", CI);
    private static final Pattern DAY_UNIT_AFTER = Pattern.compile("^\\s*-?\\s*days?\\b", CI);
    private static final Pattern QUOTED_BEFORE = Pattern.compile("(?<![A-Za-z])'([^'\\n]{1,40})'\\s*$");
    private static final Pattern QUOTED = Pattern.compile("(?<![A-Za-z])'[^'\\n]{1,40}'(?![A-Za-z])|\"[^\"\\n]{1,40}\"");
    private static final Pattern CLAUSE_BREAK = Pattern.compile("[;:]|,(?!\\d)|[.!?](?=\\s|$)"
            + "|\\b(?:and|but|while|whereas|versus|vs|although|though|however|yet)\\b", CI);
    private static final Pattern SENTENCE_BREAK = Pattern.compile("[.!?](?=\\s|$)");

    static final Pattern FALLING = Pattern.compile("\\b(fell|fall(?:s|ing|en)?|drop(?:s|ped|ping)?|declin(?:e|es|ed|ing)"
            + "|lower(?:ed)?|down(?:ward|wards)?|slid(?:e|es|ing)?|slip(?:s|ped|ping)?|sank|sink(?:s|ing)?|sunk"
            + "|tumbl(?:e|es|ed|ing)|plung(?:e|es|ed|ing)|plummet(?:s|ed|ing)?|lost|los(?:e|es|ing)|loss(?:es)?"
            + "|shed(?:s|ding)?|retreat(?:s|ed|ing)?|slump(?:s|ed|ing)?|dip(?:s|ped|ping)?|negative|minus"
            + "|decreas(?:e|es|ed|ing)|weak(?:er|ened|ening)?|crash(?:es|ed|ing)?|tank(?:s|ed|ing)|sag(?:s|ged|ging)?"
            + "|shrank|shrink(?:s|ing)?|crater(?:s|ed|ing)?|collaps(?:e|es|ed|ing)|downturn|red)\\b", CI);
    static final Pattern RISING = Pattern.compile("\\b(rose|ris(?:e|es|ing|en)|gain(?:s|ed|ing)?|up(?:ward|wards|tick)?"
            + "|higher|climb(?:s|ed|ing)?|jump(?:s|ed|ing)?|rall(?:y|ies|ied|ying)|advanc(?:e|es|ed|ing)"
            + "|increas(?:e|es|ed|ing)|soar(?:s|ed|ing)?|surg(?:e|es|ed|ing)|positive|plus|add(?:s|ed)"
            + "|strong(?:er)?|strengthen(?:s|ed|ing)?|spik(?:e|es|ed|ing)|rebound(?:s|ed|ing)?|recover(?:s|ed|ing|y)?"
            + "|grew|grow(?:s|ing|n)?|upturn|boost(?:s|ed)?|leap(?:s|t|ed)?|green)\\b", CI);
    /** Words allowed right before a change value or right after its marker (besides agreeing direction words). */
    private static final Set<String> NEUTRAL = new HashSet<>(List.of(("of by at is was were are be been being shows show "
            + "showed shown showing displays displayed display lists listed reads read reports reported report gives give "
            + "given has had have a an the its their it this that these those change changes changed move moves moved "
            + "movement percent on in to from and but while whereas with versus vs for as than then which so not also only "
            + "here there value values figure reading says say said states state stated quote quoted price priced page feed "
            + "watchlist reference snapshot same ui screen site imply implies implied computed compute where when or nor "
            + "about around roughly approximately nearly almost exactly just closed close closing ended ends finished stood "
            + "stands sits trades traded marked cue direction against compared difference gap sign opposite recorded row "
            + "rows per each both all actual expected daily day days today's of whose because since after before is shows "
            + "listing lists reads").split(" ")));

    private static final Pattern DATE_DATED = Pattern.compile("\\b(dated|as\\s+of|snapshot\\s+date)\\b", CI);
    private static final Pattern DATE_REFERENCE = Pattern.compile("\\breference\\b", CI);
    private static final Pattern DATE_ADDED = Pattern.compile("\\badded\\b", CI);
    private static final Pattern SOURCE_UI = Pattern.compile("\\b(page|ui|screen|site|displayed|on-screen)\\b", CI);
    private static final Pattern SOURCE_FEED = Pattern.compile("\\bfeed\\b", CI);
    private static final Pattern SOURCE_WATCHLIST = Pattern.compile("\\b(watchlist|expects)\\b", CI);

    /** Collects reasons for one text. */
    interface Sink {
        void add(ReasonCode code, String detail);
    }

    /** Outcome for one text. */
    static final class Result {
        final List<MentionExtractor.Marker> markers;
        final String lexical;
        int mentionsTotal;
        int mentionsSupported;

        Result(List<MentionExtractor.Marker> markers, String lexical) {
            this.markers = markers;
            this.lexical = lexical;
        }
    }

    private final EvidenceIndex index;
    private final Collection<String> knownIds;
    private final Collection<String> knownSymbols;

    TextChecker(EvidenceIndex index, Collection<String> knownIds, Collection<String> knownSymbols) {
        this.index = index;
        this.knownIds = knownIds;
        this.knownSymbols = knownSymbols;
    }

    /** Text with markers, known ids and quoted strings blanked: what lexicon checks read. */
    String lexical(String text) {
        return blankQuotes(MentionExtractor.analyse(text, knownIds, knownSymbols).masked());
    }

    /**
     * @param citedKeys "ROW.field" keys of the claim's citations, or null for the summary (markers then point straight
     *                  at the evidence)
     */
    Result check(String text, Set<String> citedKeys, Sink sink) {
        MentionExtractor.Extraction x = MentionExtractor.analyse(text, knownIds, knownSymbols);
        String safe = text == null ? "" : text;
        String lexical = blankQuotes(x.masked());
        Result result = new Result(x.markers(), lexical);
        List<MentionExtractor.Mention> mentions = x.mentions();
        String adjacency = adjacencyText(x.masked(), mentions);
        int[] clauseStarts = breaks(lexical, CLAUSE_BREAK);
        int[] sentenceStarts = breaks(lexical, SENTENCE_BREAK);

        // bind each marker to the fact right before it
        MentionExtractor.Mention[] boundTo = new MentionExtractor.Mention[x.markers().size()];
        String[] quoted = new String[x.markers().size()];
        Set<MentionExtractor.Mention> used = new HashSet<>();
        for (int i = 0; i < x.markers().size(); i++) {
            MentionExtractor.Marker mk = x.markers().get(i);
            int previousMarkerEnd = i == 0 ? 0 : x.markers().get(i - 1).end();
            MentionExtractor.Mention prev = null;
            for (MentionExtractor.Mention m : mentions) {
                if (m.end() <= mk.start() && m.start() >= previousMarkerEnd && (prev == null || m.end() > prev.end())) {
                    prev = m;
                }
            }
            if (prev != null && !used.contains(prev) && GAP.matcher(safe.substring(prev.end(), mk.start())).matches()) {
                boundTo[i] = prev;
                used.add(prev);
                continue;
            }
            Matcher q = QUOTED_BEFORE.matcher(safe.substring(Math.max(previousMarkerEnd, mk.start() - 60), mk.start()));
            if (q.find()) {
                quoted[i] = q.group(1);
                continue;
            }
            sink.add(ReasonCode.MARKER_INVALID, mk + " does not follow a stated value (put it right after the value)");
        }

        for (MentionExtractor.Mention m : mentions) {
            result.mentionsTotal++;
            if (m.type() == MentionExtractor.Type.UNCHECKABLE) {
                sink.add(ReasonCode.UNSUPPORTED_MENTION, "'" + m.text() + "': " + m.problem());
            } else if (!used.contains(m)) {
                sink.add(ReasonCode.UNSUPPORTED_MENTION, describe(m) + " is stated without an evidence marker");
            }
        }

        Set<String> markerKeys = new HashSet<>();
        for (int i = 0; i < x.markers().size(); i++) {
            MentionExtractor.Marker mk = x.markers().get(i);
            String key = mk.rowId() + "." + mk.field();
            markerKeys.add(key);
            EvidenceIndex.Row row = index.row(mk.rowId());
            if (row == null) {
                sink.add(ReasonCode.UNKNOWN_ROW, mk + ": " + mk.rowId() + " is not a row of case " + index.caseId());
                continue;
            }
            EvidenceValue ev = row.field(mk.field());
            if (ev == null) {
                sink.add(ReasonCode.UNKNOWN_FIELD, mk + ": " + mk.rowId() + " has no field '" + mk.field() + "'");
                continue;
            }
            if (citedKeys != null && !citedKeys.contains(key)) {
                sink.add(ReasonCode.MARKER_INVALID, mk + " is not in the claim's citations");
            }
            if (quoted[i] != null) {
                if (ev.kind() != EvidenceValue.Kind.TEXT) {
                    sink.add(ReasonCode.MISBOUND_MENTION, "quoted text '" + quoted[i] + "' marks " + mk + ", a " + ev.kind() + " field");
                } else if (!quoted[i].equals(ev.canonical())) {
                    sink.add(ReasonCode.EVIDENCE_VALUE_MISMATCH, "text quotes '" + quoted[i] + "' for " + mk + ", evidence "
                            + ev + " [" + row.source() + "]");
                }
                continue;
            }
            MentionExtractor.Mention m = boundTo[i];
            if (m == null || m.type() == MentionExtractor.Type.UNCHECKABLE) {
                continue;
            }
            List<String[]> problems = new ArrayList<>();
            checkBound(safe, lexical, adjacency, clauseStarts, sentenceStarts, mentions, m, mk, row, ev, problems);
            for (String[] p : problems) {
                sink.add(ReasonCode.valueOf(p[0]), p[1]);
            }
            if (problems.isEmpty()) {
                result.mentionsSupported++;
            }
        }
        if (citedKeys != null) {
            for (String key : citedKeys) {
                if (!markerKeys.contains(key)) {
                    sink.add(ReasonCode.MARKER_INVALID, "citation " + key + " is not marked in the text");
                }
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ one marked fact

    private void checkBound(String text, String lexical, String adjacency, int[] clauseStarts, int[] sentenceStarts,
                            List<MentionExtractor.Mention> mentions, MentionExtractor.Mention m, MentionExtractor.Marker mk,
                            EvidenceIndex.Row row, EvidenceValue ev, List<String[]> out) {
        String field = mk.field();
        String where = " [" + row.source() + "]";
        // field type
        EvidenceValue.Kind kind = ev.kind();
        boolean fits;
        switch (m.type()) {
            case TICKER:
                fits = kind == EvidenceValue.Kind.SYMBOL;
                break;
            case DATE:
                fits = kind == EvidenceValue.Kind.DATE;
                break;
            case CURRENCY:
                fits = kind == EvidenceValue.Kind.CURRENCY;
                break;
            default:
                fits = kind == EvidenceValue.Kind.DECIMAL || kind == EvidenceValue.Kind.INTEGER;
                break;
        }
        if (!fits) {
            out.add(new String[]{"MISBOUND_MENTION", describe(m) + " marks " + mk + ", a " + kind + " field"});
            return;
        }
        if (m.type() == MentionExtractor.Type.NUMBER) {
            boolean percentField = field.contains("percent");
            if (m.percent() != percentField) {
                out.add(new String[]{"MISBOUND_MENTION", describe(m) + (m.percent() ? " is a percentage but " + mk
                        + " is not a percent field" : " has no % sign but " + mk + " is a percent field")});
            }
            boolean dayUnit = GAP.matcher(text.substring(m.end(), mk.start())).matches()
                    && (text.substring(m.end(), mk.start()).toLowerCase(Locale.ROOT).contains("day")
                    || DAY_UNIT_AFTER.matcher(text.substring(mk.end())).find());
            boolean daysField = field.endsWith("_days");
            if (dayUnit != daysField) {
                out.add(new String[]{"MISBOUND_MENTION", describe(m) + (dayUnit ? " is a number of days but " + mk
                        + " is not a day count" : " has no 'days' unit but " + mk + " is a day count")});
            }
            if (nextToCurrency(mentions, m, mk, text) && !MONEY_FIELDS.contains(field)) {
                out.add(new String[]{"MISBOUND_MENTION", describe(m) + " is written as a money amount but " + mk
                        + " is not a price or change field"});
            }
        }
        if (m.type() == MentionExtractor.Type.DATE) {
            String expected = dateFieldFor(lexical, clauseStart(clauseStarts, m.start()), m.start());
            if (expected != null && !expected.equals(field)) {
                out.add(new String[]{"MISBOUND_MENTION", describe(m) + " is worded as the " + expected + " but marks " + mk});
            }
        }
        // value
        if (ev.isMissing()) {
            out.add(new String[]{"EVIDENCE_VALUE_MISMATCH", "text states " + m.text() + " for " + mk
                    + ", but the evidence has no value" + where});
            return;
        }
        BigDecimal evNumber = ev.number();
        switch (m.type()) {
            case TICKER:
                if (!m.canonical().equalsIgnoreCase(ev.canonical())) {
                    out.add(new String[]{"EVIDENCE_VALUE_MISMATCH", "text states " + m.text() + " for " + mk + ", evidence " + ev + where});
                }
                break;
            case DATE:
            case CURRENCY:
                if (!m.canonical().equals(ev.canonical())) {
                    out.add(new String[]{"EVIDENCE_VALUE_MISMATCH", "text states " + m.text()
                            + (m.text().equals(m.canonical()) ? "" : " (" + m.canonical() + ")") + " for " + mk + ", evidence " + ev + where});
                }
                break;
            default:
                if (SIGNED_FIELDS.contains(field) && evNumber.signum() != 0 && !m.signed()) {
                    out.add(new String[]{"TEXT_SIGN_CONFLICT", "change value " + m.text() + " for " + mk
                            + " has no explicit sign (the evidence is " + signed(evNumber) + ")"});
                } else if (m.number().compareTo(evNumber) != 0) {
                    out.add(m.number().abs().compareTo(evNumber.abs()) == 0
                            ? new String[]{"TEXT_SIGN_CONFLICT", "text states " + m.text() + " for " + mk + ", evidence " + ev + where}
                            : new String[]{"EVIDENCE_VALUE_MISMATCH", "text states " + m.text() + " for " + mk + ", evidence " + ev + where});
                }
                break;
        }
        // ticker and source binding
        EvidenceIndex.RowKind rk = row.kind();
        boolean quoteRow = rk == EvidenceIndex.RowKind.UI_ROW || rk == EvidenceIndex.RowKind.FEED_ROW
                || rk == EvidenceIndex.RowKind.WATCHLIST;
        if (m.type() != MentionExtractor.Type.TICKER && quoteRow && row.symbol() != null) {
            MentionExtractor.Mention ticker = nearestTicker(mentions, m, sentenceStarts);
            if (ticker == null) {
                out.add(new String[]{"MISBOUND_MENTION", describe(m) + " is a value of " + row.symbol() + " (" + mk.rowId()
                        + ") but the text names no ticker"});
            } else if (!ticker.canonical().equalsIgnoreCase(row.symbol())) {
                out.add(new String[]{"MISBOUND_MENTION", describe(m) + " is stated about " + ticker.canonical() + " but "
                        + mk + " belongs to " + row.symbol()});
            }
        }
        if (m.type() != MentionExtractor.Type.TICKER) {
            String source = sourceOf(rk);
            String said = sourceSaid(lexical, clauseStarts, sentenceStarts, mentions, m);
            if (source != null && said != null && !said.equals(source)) {
                out.add(new String[]{"MISBOUND_MENTION", describe(m) + " is attributed to the " + said + " but " + mk
                        + " comes from the " + source + where});
            }
        }
        // sign words
        if (m.type() == MentionExtractor.Type.NUMBER && SIGNED_FIELDS.contains(field) && evNumber.signum() != 0) {
            int cs = clauseStart(clauseStarts, m.start());
            int ce = clauseEnd(clauseStarts, m.start(), lexical.length());
            String clause = lexical.substring(cs, ce);
            Matcher wrong = (evNumber.signum() > 0 ? FALLING : RISING).matcher(clause);
            if (wrong.find()) {
                out.add(new String[]{"TEXT_SIGN_CONFLICT", "'" + wrong.group() + "' next to " + m.text() + " for " + mk
                        + ", but the evidence is " + signed(evNumber)});
            }
            for (String w : new String[]{wordBefore(adjacency, m.start()), wordAfter(adjacency, mk.end())}) {
                if (w == null || NEUTRAL.contains(w.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                boolean falling = FALLING.matcher(w).matches();
                boolean rising = RISING.matcher(w).matches();
                if (!falling && !rising) {
                    out.add(new String[]{"TEXT_SIGN_CONFLICT", "unrecognised word '" + w + "' next to the change value "
                            + m.text() + "; use a neutral verb or the sign alone"});
                }
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    static String describe(MentionExtractor.Mention m) {
        return m.type().name().toLowerCase(Locale.ROOT) + " '" + m.text() + "'";
    }

    private static String signed(BigDecimal v) {
        return v.signum() > 0 ? "+" + v.toPlainString() : v.toPlainString();
    }

    private static String sourceOf(EvidenceIndex.RowKind kind) {
        switch (kind) {
            case UI_ROW:
            case UI_META:
                return "page";
            case FEED_ROW:
            case FEED_META:
                return "feed";
            case WATCHLIST:
                return "watchlist";
            default:
                return null;
        }
    }

    /**
     * The source named for a value: the nearest source word in its clause; if the clause names none, the nearest one
     * in the neighbouring clauses of the same sentence that state no fact themselves ("On the page, SYN-X shows ...").
     */
    private static String sourceSaid(String lexical, int[] clauseStarts, int[] sentenceStarts,
                                     List<MentionExtractor.Mention> mentions, MentionExtractor.Mention m) {
        int cs = clauseStart(clauseStarts, m.start());
        int ce = clauseEnd(clauseStarts, m.start(), lexical.length());
        String said = nearestSource(lexical, cs, ce, m.start());
        if (said != null) {
            return said;
        }
        int ss = clauseStart(sentenceStarts, m.start());
        int se = clauseEnd(sentenceStarts, m.start(), lexical.length());
        int from = cs;
        while (from > ss) {
            int prevStart = clauseStart(clauseStarts, from - 1);
            if (prevStart < ss || hasFact(mentions, prevStart, from)) {
                break;
            }
            said = nearestSource(lexical, prevStart, from, m.start());
            if (said != null) {
                return said;
            }
            from = prevStart;
        }
        int to = ce;
        while (to < se) {
            int nextEnd = clauseEnd(clauseStarts, to, lexical.length());
            if (nextEnd > se || hasFact(mentions, to, nextEnd)) {
                break;
            }
            said = nearestSource(lexical, to, nextEnd, m.start());
            if (said != null) {
                return said;
            }
            to = nextEnd;
        }
        return null;
    }

    private static boolean hasFact(List<MentionExtractor.Mention> mentions, int from, int to) {
        for (MentionExtractor.Mention x : mentions) {
            if (x.start() >= from && x.start() < to) {
                return true;
            }
        }
        return false;
    }

    /** The source the clause names nearest to the value, or null. */
    private static String nearestSource(String lexical, int from, int to, int at) {
        String best = null;
        int bestDistance = Integer.MAX_VALUE;
        String clause = lexical.substring(from, to);
        Pattern[] patterns = {SOURCE_UI, SOURCE_FEED, SOURCE_WATCHLIST};
        String[] names = {"page", "feed", "watchlist"};
        for (int i = 0; i < patterns.length; i++) {
            Matcher m = patterns[i].matcher(clause);
            while (m.find()) {
                int d = Math.abs(from + m.start() - at);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = names[i];
                }
            }
        }
        return best;
    }

    /** The field the wording before a date asks for (nearest keyword in the clause), or null. */
    private static String dateFieldFor(String lexical, int from, int at) {
        String before = lexical.substring(from, at);
        int best = -1;
        String field = null;
        Pattern[] patterns = {DATE_DATED, DATE_REFERENCE, DATE_ADDED};
        String[] fields = {"as_of", "reference_date", "added_on"};
        for (int i = 0; i < patterns.length; i++) {
            Matcher m = patterns[i].matcher(before);
            while (m.find()) {
                if (m.start() > best) {
                    best = m.start();
                    field = fields[i];
                }
            }
        }
        return field;
    }

    private static MentionExtractor.Mention nearestTicker(List<MentionExtractor.Mention> mentions, MentionExtractor.Mention m,
                                                          int[] sentenceStarts) {
        int s = clauseStart(sentenceStarts, m.start());
        int e = clauseEnd(sentenceStarts, m.start(), Integer.MAX_VALUE);
        MentionExtractor.Mention before = null;
        MentionExtractor.Mention after = null;
        MentionExtractor.Mention anywhereBefore = null;
        for (MentionExtractor.Mention t : mentions) {
            if (t.type() != MentionExtractor.Type.TICKER) {
                continue;
            }
            if (t.end() <= m.start()) {
                anywhereBefore = t;
                if (t.start() >= s) {
                    before = t;
                }
            } else if (after == null && t.start() >= m.end() && t.start() < e) {
                after = t;
            }
        }
        return before != null ? before : after != null ? after : anywhereBefore;
    }

    private static boolean nextToCurrency(List<MentionExtractor.Mention> mentions, MentionExtractor.Mention m,
                                          MentionExtractor.Marker mk, String text) {
        for (MentionExtractor.Mention c : mentions) {
            if (c.type() != MentionExtractor.Type.CURRENCY) {
                continue;
            }
            if (c.end() <= m.start() && text.substring(c.end(), m.start()).isBlank()) {
                return true;
            }
            if (c.start() >= mk.end() && text.substring(mk.end(), c.start()).isBlank()) {
                return true;
            }
        }
        return false;
    }

    private static int[] breaks(String s, Pattern p) {
        List<Integer> out = new ArrayList<>();
        out.add(0);
        Matcher m = p.matcher(s);
        while (m.find()) {
            out.add(m.end());
        }
        int[] a = new int[out.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = out.get(i);
        }
        return a;
    }

    private static int clauseStart(int[] starts, int at) {
        int best = 0;
        for (int s : starts) {
            if (s <= at) {
                best = s;
            }
        }
        return best;
    }

    private static int clauseEnd(int[] starts, int at, int length) {
        for (int s : starts) {
            if (s > at) {
                return Math.min(s, length);
            }
        }
        return length;
    }

    /** Masked text with every fact replaced by \u0001, so adjacency can tell a fact from a word. */
    private static String adjacencyText(String masked, List<MentionExtractor.Mention> mentions) {
        StringBuilder b = new StringBuilder(masked);
        for (MentionExtractor.Mention m : mentions) {
            for (int i = m.start(); i < m.end() && i < b.length(); i++) {
                b.setCharAt(i, '\u0001');
            }
        }
        return b.toString();
    }

    private static boolean skippable(char c) {
        return Character.isWhitespace(c) || c == ',' || c == ';' || c == ':' || c == '(' || c == ')' || c == '\'' || c == '"';
    }

    private static String wordBefore(String s, int at) {
        int i = at - 1;
        while (i >= 0 && skippable(s.charAt(i))) {
            i--;
        }
        if (i < 0 || !Character.isLetter(s.charAt(i))) {
            return null;
        }
        int end = i + 1;
        while (i >= 0 && (Character.isLetter(s.charAt(i)) || s.charAt(i) == '\'')) {
            i--;
        }
        return s.substring(i + 1, end);
    }

    private static String wordAfter(String s, int at) {
        int i = at;
        while (i < s.length() && skippable(s.charAt(i))) {
            i++;
        }
        if (i >= s.length() || !Character.isLetter(s.charAt(i))) {
            return null;
        }
        int start = i;
        while (i < s.length() && (Character.isLetter(s.charAt(i)) || s.charAt(i) == '\'')) {
            i++;
        }
        return s.substring(start, i);
    }

    static String blankQuotes(String s) {
        StringBuilder b = new StringBuilder(s);
        Matcher m = QUOTED.matcher(s);
        while (m.find()) {
            for (int i = m.start(); i < m.end(); i++) {
                b.setCharAt(i, ' ');
            }
        }
        return b.toString();
    }
}
