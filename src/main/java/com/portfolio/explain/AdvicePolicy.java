package com.portfolio.explain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Explanations describe data-quality findings only. Investment recommendations, forecasts and inferred trading
 * decisions are rejected by this deny-list of phrases. A false positive rejects a harmless sentence, which is the safe
 * direction. Stated limits: it matches wording, not meaning, so advice paraphrased outside these patterns (or in
 * another language) passes; the word "hold" is not listed on its own because it is common in neutral text.
 * The patterns after "added after review" close the gaps an independent review found ("will probably rise",
 * "should bounce back next week", "we expect ... to go higher", "consider reducing exposure", "a good time to add ...
 * to your position", "prudent", "lighten up", "cheap", "exit", "a strong long", "purchase ... advisable").
 */
public final class AdvicePolicy {

    private static final List<Pattern> DENY = new ArrayList<>();

    static {
        String[] patterns = {
                "\\b(buy|buys|buying|bought into)\\b",
                "\\b(sell|sells|selling)\\b",
                "\\bgo short\\b", "\\bshort(ing)? (it|the stock|this stock|the shares|position)\\b",
                "\\bprice targets?\\b",
                "\\b(under|over)valued\\b",
                "\\b(out|under)perform",
                "\\b(bullish|bearish)\\b",
                "\\brecommend",
                "\\bshould (buy|sell|hold|invest|exit|enter|add|trim)\\b",
                "\\bconsider (buying|selling|adding|exiting|trimming)\\b",
                "\\binvest(ing|ors? should)?\\b", "\\binvestment advice\\b",
                "\\bforecast", "\\bpredict",
                "\\bwill (likely )?(rise|fall|drop|climb|rebound|recover|go up|go down|increase|decrease)\\b",
                "\\b(expected|likely|poised|set|due) to (rise|fall|drop|climb|rebound|recover|increase|decrease)\\b",
                "\\brebound", "\\b(opportunity|opportunities)\\b", "\\bentry point\\b", "\\baccumulate\\b",
                "\\btake profits?\\b", "\\bstop[- ]loss\\b", "\\b(upside|downside) (potential|risk)\\b",
                "\\btrading (idea|signal|decision|strategy)s?\\b",
                // added after review: modal or expected forecasts of a move
                "\\b(will|would|could|may|might|should|shall|can|is going to|are going to|likely to|bound to)\\s+"
                        + "(?:(?:probably|likely|soon|quickly|eventually|definitely|certainly|surely|still|then|also|well|continue to)\\s+)*"
                        + "(rise|rises|fall|falls|drop|climb|gain|decline|increase|decrease|rally|crash|recover|rebound"
                        + "|bounce(?: back)?|go (?:up|down|higher|lower)|move (?:up|down|higher|lower)|head (?:up|down|higher|lower)"
                        + "|trend (?:up|down|higher|lower)|slide|sink|tumble|soar|surge|jump|plunge)\\b",
                "\\bexpect(?:s|ed|ing)?\\b[^.;]{0,40}?\\bto (?:rise|fall|go|move|head|climb|drop|gain|decline|increase|decrease"
                        + "|rally|recover|rebound|bounce|trend)\\b",
                "\\b(tomorrow|next (?:week|month|quarter|year|session|day)|in the coming (?:days|weeks|months|sessions))\\b",
                // added after review: portfolio actions and their usual paraphrases
                "\\b(consider|try|start|begin|think about)\\s+(reducing|increasing|adding|trimming|buying|selling|hedging"
                        + "|rebalancing|rotating|exiting|cutting|lightening|averaging|shorting|holding)\\b",
                "\\b(reduce|reducing|increase|increasing|trim|trimming|add(?:ing)? to|cut(?:ting)?|hedg(?:e|ing)|rebalanc(?:e|ing)"
                        + "|lighten(?:ing)?|scal(?:e|ing) (?:back|down|up))\\s+(?:your |the |their |its |some |any )?"
                        + "(exposure|positions?|holdings?|portfolio|allocations?|stakes?|weighting)\\b",
                "\\byour (position|positions|portfolio|holdings|exposure|stake|allocation|shares)\\b",
                "\\bgood (time|moment|point|entry|opportunity) to\\b", "\\b(get|getting|got) (into|out of)\\b",
                "\\brotat(?:e|es|ing|ion) (?:out of|into)\\b", "\\blighten(?:ing)? up\\b", "\\bprudent\\b", "\\badvisable\\b",
                "\\bpurchas(?:e|es|ed|ing)\\b", "\\b(cheap|expensive|bargain|overbought|oversold)\\b",
                "\\bstrong (long|short|buy|sell)\\b", "\\bgo(?:ing)? (long|short)\\b", "\\bexit(?:s|ing|ed)?\\b(?! code)",
                "\\bhold(?:s|ing)? (on to|onto)\\b", "\\bmay want to\\b", "\\bwould be wise\\b"
        };
        for (String p : patterns) {
            DENY.add(Pattern.compile(p, Pattern.CASE_INSENSITIVE));
        }
    }

    private AdvicePolicy() {
    }

    /** The denied phrases found in the text, in order of appearance per pattern. */
    public static List<String> hits(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) {
            return out;
        }
        for (Pattern p : DENY) {
            Matcher m = p.matcher(text);
            while (m.find()) {
                out.add(m.group());
            }
        }
        return out;
    }
}
