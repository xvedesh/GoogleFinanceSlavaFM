package com.portfolio.explain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Opt-in configuration for a live model lane. It reads only the five AI_EVAL_* variables below, never a
 * credential variable, and this repository bundles no model client: even a complete configuration does not call a
 * model. The default (and CI) status is {@link #NOT_RUN}.
 */
public final class LiveLaneConfig {

    public static final String NOT_RUN = "not run \u2014 awaiting Slava's approval for model spend";
    public static final List<String> VARIABLES = List.of("AI_EVAL_LIVE", "AI_EVAL_PROVIDER", "AI_EVAL_MODEL",
            "AI_EVAL_MAX_CALLS", "AI_EVAL_MAX_TOKENS");

    private final boolean enabled;
    private final String provider;
    private final String model;
    private final Integer maxCalls;
    private final Integer maxTokens;
    private final List<String> problems;

    private LiveLaneConfig(boolean enabled, String provider, String model, Integer maxCalls, Integer maxTokens,
                           List<String> problems) {
        this.enabled = enabled;
        this.provider = provider;
        this.model = model;
        this.maxCalls = maxCalls;
        this.maxTokens = maxTokens;
        this.problems = Collections.unmodifiableList(problems);
    }

    /** Reads the AI_EVAL_* variables from the process environment (and nothing else). */
    public static LiveLaneConfig fromProcessEnvironment() {
        Map<String, String> env = new LinkedHashMap<>();
        for (String name : VARIABLES) {
            env.put(name, System.getenv(name));
        }
        return from(env);
    }

    /** Uses only the AI_EVAL_* entries of the given map; any other entry is ignored. */
    public static LiveLaneConfig from(Map<String, String> env) {
        boolean enabled = "1".equals(env.get("AI_EVAL_LIVE"));
        List<String> problems = new ArrayList<>();
        String provider = blankToNull(env.get("AI_EVAL_PROVIDER"));
        String model = blankToNull(env.get("AI_EVAL_MODEL"));
        Integer maxCalls = bound(env.get("AI_EVAL_MAX_CALLS"), "AI_EVAL_MAX_CALLS", 1, 50, problems);
        Integer maxTokens = bound(env.get("AI_EVAL_MAX_TOKENS"), "AI_EVAL_MAX_TOKENS", 1, 4000, problems);
        if (provider == null) {
            problems.add("AI_EVAL_PROVIDER is not set");
        }
        if (model == null) {
            problems.add("AI_EVAL_MODEL (exact model id) is not set");
        }
        return new LiveLaneConfig(enabled, provider, model, maxCalls, maxTokens, problems);
    }

    private static Integer bound(String raw, String name, int min, int max, List<String> problems) {
        if (raw == null || raw.isBlank()) {
            problems.add(name + " is not set");
            return null;
        }
        try {
            int v = Integer.parseInt(raw.strip());
            if (v < min || v > max) {
                problems.add(name + " must be between " + min + " and " + max + " (was " + v + ")");
                return null;
            }
            return v;
        } catch (NumberFormatException e) {
            problems.add(name + " must be an integer (was '" + raw + "')");
            return null;
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    public boolean enabled() { return enabled; }
    public String provider() { return provider; }
    public String model() { return model; }
    public Integer maxCalls() { return maxCalls; }
    public Integer maxTokens() { return maxTokens; }
    public List<String> problems() { return problems; }

    public String status() {
        if (!enabled) {
            return NOT_RUN;
        }
        if (!problems.isEmpty()) {
            return "blocked: " + String.join("; ", problems);
        }
        return "configured (" + provider + " " + model + ", max " + maxCalls + " calls, " + maxTokens
                + " tokens each) but not executed: no model client is bundled; " + NOT_RUN;
    }
}
