package com.portfolio.dq.model;

import java.math.BigDecimal;
import java.util.Locale;

/** Direction of a daily move, either as displayed (a cue such as an arrow) or derived from a parsed number. */
public enum Direction {
    UP, DOWN, FLAT;

    public static Direction ofSign(BigDecimal value) {
        int s = value.signum();
        return s > 0 ? UP : s < 0 ? DOWN : FLAT;
    }

    /** Parses a displayed cue; null/blank means "no cue shown". Unknown cues are rejected loudly. */
    public static Direction ofCue(String cue) {
        if (cue == null || cue.isBlank()) {
            return null;
        }
        switch (cue.strip().toLowerCase(Locale.ROOT)) {
            case "up":
                return UP;
            case "down":
                return DOWN;
            case "flat":
            case "unchanged":
                return FLAT;
            default:
                throw new IllegalArgumentException("Unknown direction cue: " + cue);
        }
    }

    public String wire() {
        return name().toLowerCase(Locale.ROOT);
    }
}
