package com.voxelia.mmo;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Data-file checks that would otherwise only show up in game: every advancement
 * parses, its parent exists, and its title and description have an English string
 * (a missing one shows the raw key, like "advancements.voxelia_mmo.x.title").
 */
class ResourceIntegrityTest {
    private static final Path RESOURCES = findResources();
    private static final Path ADVANCEMENTS = RESOURCES.resolve("data/voxelia_mmo/advancement");
    private static final Path LANG = RESOURCES.resolve("assets/voxelia_mmo/lang/en_us.json");

    @Test
    void everyAdvancementIsTranslatedAndLinked() throws IOException {
        JsonObject lang = read(LANG);
        List<Path> files;
        try (Stream<Path> s = Files.list(ADVANCEMENTS)) {
            files = s.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        assertFalse(files.isEmpty(), "no advancements found under " + ADVANCEMENTS.toAbsolutePath());

        List<String> problems = new ArrayList<>();
        for (Path file : files) {
            String id = file.getFileName().toString().replace(".json", "");
            JsonObject adv = read(file);
            JsonObject display = adv.getAsJsonObject("display");
            for (String part : List.of("title", "description")) {
                String key = display.getAsJsonObject(part).get("translate").getAsString();
                if (!lang.has(key)) problems.add(id + ": no English text for " + key);
            }
            if (adv.has("parent")) {
                String parent = adv.get("parent").getAsString().replace("voxelia_mmo:", "");
                if (!Files.exists(ADVANCEMENTS.resolve(parent + ".json"))) {
                    problems.add(id + ": parent " + parent + " doesn't exist");
                }
            } else if (!id.equals("root")) {
                problems.add(id + ": only the root may have no parent");
            }
            if (!adv.has("criteria") || adv.getAsJsonObject("criteria").isEmpty()) {
                problems.add(id + ": no criteria");
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    /** The test runs from ModDevGradle's own run directory, so walk up to the project. */
    private static Path findResources() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve("src/main/resources");
            if (Files.isDirectory(candidate.resolve("data/voxelia_mmo"))) return candidate;
        }
        throw new IllegalStateException("can't find src/main/resources above " + Path.of("").toAbsolutePath());
    }

    private static JsonObject read(Path path) throws IOException {
        try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }
}
