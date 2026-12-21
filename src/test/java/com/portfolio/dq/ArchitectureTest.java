package com.portfolio.dq;

import com.portfolio.explain.LiveLaneConfig;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keeps the separation honest: the comparison module never touches a browser, the clock or credentials. */
class ArchitectureTest {

    private static List<Path> mainSources() throws IOException {
        try (Stream<Path> s = Files.walk(Paths.get("src/main/java"))) {
            return s.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
        }
    }

    private static List<String> offenders(String needle) throws IOException {
        return mainSources().stream().filter(p -> {
            try {
                return new String(Files.readAllBytes(p), StandardCharsets.UTF_8).contains(needle);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }).map(Path::toString).collect(Collectors.toList());
    }

    @Test
    void pureModuleHasNoSeleniumDependency() throws IOException {
        assertFalse(mainSources().isEmpty());
        assertEquals(List.of(), offenders("org.openqa"));
    }

    @Test
    void pureModuleNeverReadsTheSystemClock() throws IOException {
        // LocalDateTime/ZonedDateTime/OffsetDateTime, Clock and Date added after review (R-11)
        for (String needle : new String[]{"LocalDate.now(", "LocalDateTime.now(", "ZonedDateTime.now(", "OffsetDateTime.now(",
                "Instant.now(", "System.currentTimeMillis(", "java.time.Clock", "Clock.system", "new Date(", "java.util.Date"}) {
            assertEquals(List.of(), offenders(needle), needle);
        }
    }

    @Test
    void pureModuleNeverReadsCredentialVariables() throws IOException {
        assertEquals(List.of(), offenders("API_KEY"));
        // added after review (R-11): the only environment read is the opt-in live-lane switch, and it reads only AI_EVAL_*
        assertEquals(List.of(Paths.get("src/main/java/com/portfolio/explain/LiveLaneConfig.java").toString()),
                offenders("getenv"));
        assertEquals(List.of(), offenders("System.getProperties("));
        assertTrue(LiveLaneConfig.VARIABLES.stream().allMatch(v -> v.startsWith("AI_EVAL_")), LiveLaneConfig.VARIABLES::toString);
    }
}
