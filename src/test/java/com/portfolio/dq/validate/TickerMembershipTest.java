package com.portfolio.dq.validate;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TickerMembershipTest {

    @Test
    void comparesExpectedAndObservedWithoutCollapsingDuplicates() {
        TickerMembership m = TickerMembership.compare(
                Arrays.asList("SYN-ALFA", "syn-brvo ", "SYN-CHRL", "SYN-ALFA", null, " "),
                Arrays.asList("SYN-BRVO", "SYN-ZZZZ", "SYN-ZZZZ", "SYN-ALFA"));
        assertEquals(List.of("SYN-ALFA", "SYN-BRVO"), m.present());
        assertEquals(List.of("SYN-CHRL"), m.missing());
        assertEquals(List.of("SYN-ZZZZ"), m.unexpected());
        assertEquals(List.of("SYN-ALFA"), m.duplicateExpected());
        assertEquals(List.of("SYN-ZZZZ"), m.duplicateObserved());
    }

    @Test
    void emptyInputs() {
        TickerMembership m = TickerMembership.compare(List.of(), List.of("SYN-ALFA"));
        assertEquals(List.of(), m.present());
        assertEquals(List.of("SYN-ALFA"), m.unexpected());
        assertNull(TickerMembership.normalize("  "));
        assertEquals("SYN-ALFA", TickerMembership.normalize(" syn-alfa "));
    }
}
