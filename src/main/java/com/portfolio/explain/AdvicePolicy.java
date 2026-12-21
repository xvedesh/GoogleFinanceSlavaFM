package com.portfolio.explain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Explanations describe data-quality findings only. Investment recommendations, forecasts and inferred trading
 * decisions are rejected. This is a conservative deny-list: a false positive rejects a harmless sentence, which is
 * the safe direction. The word "hold" is deliberately not listed on its own (it is common in neutral text).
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
                "\\btrading (idea|signal|decision|strategy)s?\\b"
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
