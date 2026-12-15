package com.escapehub.mission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * US-048: no code branches on a specific mission id. Mission ids exist as configuration; the code asks the
 * {@code MissionCatalog}. The only literal allowed is the default id of the very first run (MissionRun).
 */
class NoHardcodedMissionIdsTest {

    private static final Path MAIN = Path.of("src/main/java");

    private static List<Path> sources() throws IOException {
        try (Stream<Path> files = Files.walk(MAIN)) {
            return files.filter(path -> path.toString().endsWith(".java")).toList();
        }
    }

    private static List<String> occurrences(final String literal) throws IOException {
        final List<String> found = new java.util.ArrayList<>();
        for (final Path file : sources()) {
            if (Files.readString(file, StandardCharsets.UTF_8).contains(literal)) {
                found.add(file.getFileName().toString());
            }
        }
        return found;
    }

    @Test
    void theSecondMissionIsNeverNamedInTheCode() throws IOException {
        assertEquals(List.of(), occurrences("\"sealed-archive\""));
    }

    @Test
    void theFirstMissionIsNamedOnlyAsTheDefaultOfTheFirstRun() throws IOException {
        assertEquals(List.of("MissionRun.java"), occurrences("\"laboratory\""));
    }

    @Test
    void theSelectionCodeComparesMissionsOnlyThroughTheCatalog() throws IOException {
        final String service = Files.readString(
                MAIN.resolve("com/escapehub/gameplay/application/MissionSelectionService.java"),
                StandardCharsets.UTF_8);

        assertTrue(service.contains("missionCatalog.findAll()"));
        assertTrue(service.contains("missionCatalog.findById("));
    }
}
