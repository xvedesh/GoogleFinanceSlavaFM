package com.portfolio.dq;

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
        assertEquals(List.of(), offenders("LocalDate.now("));
        assertEquals(List.of(), offenders("Instant.now("));
        assertEquals(List.of(), offenders("System.currentTimeMillis("));
    }

    @Test
    void pureModuleNeverReadsCredentialVariables() throws IOException {
        assertEquals(List.of(), offenders("API_KEY"));
    }
}
