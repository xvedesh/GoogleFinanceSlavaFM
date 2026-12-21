package com.utilities;

/**
 * The @SuggestedStocks scenarios drive third-party sites (DuckDuckGo, Brave, Google Finance). They run only
 * when explicitly requested, so an IDE run or a stray "mvn test" never contacts those sites by accident.
 */
public final class LiveSmokeGuard {

    public static final String PROPERTY = "gf.live.smoke";

    private LiveSmokeGuard() {
    }

    public static void requireOptIn() {
        if (!Boolean.getBoolean(PROPERTY)) {
            throw new IllegalStateException("Live smoke is opt-in: it drives third-party sites (DuckDuckGo, Brave, "
                    + "Google Finance). Run 'mvn test -Plive-smoke' or pass -D" + PROPERTY + "=true. "
                    + "Results are non-deterministic; a CAPTCHA or consent wall is a failed run, never something to bypass.");
        }
    }
}
