package com.portfolio.seeded;

import com.portfolio.dq.io.CaseLoader;
import com.portfolio.explain.ExplanationJson;
import com.portfolio.explain.ExplanationVerifier;
import com.portfolio.explain.VerificationResult;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * SEEDED FAILURE - intentionally red; run with: mvn test -Pseeded-failure
 *
 * Pretends the fluent sentinel explanation (feed change % cited as +2.11 instead of -2.11) should be accepted.
 * The build must fail with the evidence mismatch, which proves a fluent but wrong explanation cannot pass.
 */
class ExplanationGateSeededFailure {

    @Test
    void sentinelSignFlipIsWronglyExpectedToBeAccepted() {
        Path root = CaseLoader.fixturesRoot();
        VerificationResult result = new ExplanationVerifier().verify(
                CaseLoader.load(root, "stale-mismatch-2026-12-04").validate(),
                ExplanationJson.read(root.resolve("explanations/stale-mismatch-2026-12-04/sentinel-sign-flip.json")));
        assertEquals(VerificationResult.Decision.ACCEPTED, result.decision(),
                "SEEDED FAILURE: the sentinel explanation should be rejected; reasons: " + result.reasons());
    }
}
