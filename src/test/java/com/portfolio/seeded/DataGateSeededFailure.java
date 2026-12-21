package com.portfolio.seeded;

import com.portfolio.dq.io.CaseLoader;
import com.portfolio.dq.validate.Finding;
import com.portfolio.dq.validate.ValidationReport;
import com.portfolio.dq.validate.Verdict;
import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * SEEDED FAILURE - intentionally red. Not part of the default suite (Surefire only picks up *Test classes);
 * run it with: mvn test -Pseeded-failure
 *
 * It pretends the stale, currency-mismatched, sign-flipped snapshot should be accepted. The build must fail and
 * name the three findings, which proves the data gate can actually block a bad input.
 */
class DataGateSeededFailure {

    @Test
    void staleAndMismatchedSnapshotIsWronglyExpectedToPass() {
        ValidationReport report = CaseLoader.load(CaseLoader.fixturesRoot(), "stale-mismatch-2026-12-04").validate();
        String findings = report.findings().stream().map(Finding::oneLine).collect(Collectors.joining("\n  "));
        assertEquals(Verdict.PASS, report.verdict(),
                "SEEDED FAILURE: data gate should block this input; findings:\n  " + findings);
    }
}
