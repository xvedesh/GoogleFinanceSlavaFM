package com.portfolio.dq.validate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * Pure expected-vs-observed ticker comparison (the logic the legacy steps used to print without asserting).
 * Works on lists, not sets, so duplicates are reported instead of silently collapsed.
 */
public final class TickerMembership {

    private final List<String> present;
    private final List<String> missing;
    private final List<String> unexpected;
    private final List<String> duplicateExpected;
    private final List<String> duplicateObserved;

    private TickerMembership(List<String> present, List<String> missing, List<String> unexpected,
                             List<String> duplicateExpected, List<String> duplicateObserved) {
        this.present = present;
        this.missing = missing;
        this.unexpected = unexpected;
        this.duplicateExpected = duplicateExpected;
        this.duplicateObserved = duplicateObserved;
    }

    /** Trims and upper-cases a symbol; blank becomes null. */
    public static String normalize(String symbol) {
        if (symbol == null || symbol.isBlank()) {
            return null;
        }
        return symbol.strip().toUpperCase(Locale.ROOT);
    }

    public static TickerMembership compare(Collection<String> expected, Collection<String> observed) {
        Map<String, Integer> exp = count(expected);
        Map<String, Integer> obs = count(observed);
        List<String> present = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String s : exp.keySet()) {
            (obs.containsKey(s) ? present : missing).add(s);
        }
        List<String> unexpected = new ArrayList<>();
        for (String s : obs.keySet()) {
            if (!exp.containsKey(s)) {
                unexpected.add(s);
            }
        }
        return new TickerMembership(sorted(present), sorted(missing), sorted(unexpected), dupes(exp), dupes(obs));
    }

    private static Map<String, Integer> count(Collection<String> symbols) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String raw : symbols) {
            String s = normalize(raw);
            if (s != null) {
                m.merge(s, 1, Integer::sum);
            }
        }
        return m;
    }

    private static List<String> dupes(Map<String, Integer> counts) {
        List<String> d = new ArrayList<>();
        counts.forEach((k, v) -> {
            if (v > 1) {
                d.add(k);
            }
        });
        return sorted(d);
    }

    private static List<String> sorted(List<String> l) {
        return Collections.unmodifiableList(new ArrayList<>(new TreeSet<>(l)));
    }

    public List<String> present() { return present; }
    public List<String> missing() { return missing; }
    public List<String> unexpected() { return unexpected; }
    public List<String> duplicateExpected() { return duplicateExpected; }
    public List<String> duplicateObserved() { return duplicateObserved; }

    @Override
    public String toString() {
        return "present=" + present + " missing=" + missing + " unexpected=" + unexpected
                + " duplicateExpected=" + duplicateExpected + " duplicateObserved=" + duplicateObserved;
    }
}
