package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Mixin packages may hold only mixin classes: Mixin refuses to load any other class from a registered
 * package (the client crashed with IllegalClassLoadError when the whole client package was registered).
 */
class MixinConfigTest {
    @Test void mainMixinConfigListsExactlyTheClassesInItsPackage() throws IOException {
        check(Path.of("src/main/resources/artificial-sovereignty.mixins.json"), Path.of("src/main/java"));
    }

    @Test void clientMixinConfigListsExactlyTheClassesInItsPackage() throws IOException {
        check(Path.of("src/client/resources/artificial-sovereignty.client.mixins.json"), Path.of("src/client/java"));
    }

    @Test void xaeroMixinConfigListsExactlyTheClassesInItsPackage() throws IOException {
        check(Path.of("src/client/resources/artificial-sovereignty.xaero.mixins.json"), Path.of("src/client/java"));
    }

    @Test void noMixinPackageHoldsAnotherConfigsPackage() throws IOException {
        List<String> packages = new ArrayList<>();
        for (Path config : List.of(Path.of("src/main/resources/artificial-sovereignty.mixins.json"),
                Path.of("src/client/resources/artificial-sovereignty.client.mixins.json"),
                Path.of("src/client/resources/artificial-sovereignty.xaero.mixins.json")))
            packages.add(JsonParser.parseString(Files.readString(config)).getAsJsonObject().get("package").getAsString());
        for (String outer : packages) for (String inner : packages)
            assertTrue(outer.equals(inner) || !inner.startsWith(outer + "."), inner + " sits inside mixin package " + outer);
    }

    private static void check(Path config, Path sources) throws IOException {
        JsonObject json = JsonParser.parseString(Files.readString(config)).getAsJsonObject();
        String mixinPackage = json.get("package").getAsString();
        assertTrue(mixinPackage.endsWith(".mixin"), config + " must register a dedicated *.mixin package, not " + mixinPackage);
        List<String> listed = new ArrayList<>();
        for (String section : List.of("mixins", "client", "server"))
            if (json.has(section)) json.getAsJsonArray(section).forEach(entry -> listed.add(entry.getAsString()));
        assertEquals(new HashSet<>(listed).size(), listed.size(), config + " lists a mixin twice: " + listed);
        Path directory = sources.resolve(mixinPackage.replace('.', '/'));
        if (!Files.exists(directory)) {
            assertTrue(listed.isEmpty(), config + " lists mixins but " + directory + " does not exist");
            return;
        }
        Set<String> present = new HashSet<>();
        try (Stream<Path> files = Files.walk(directory)) {
            files.filter(file -> file.toString().endsWith(".java")).forEach(file ->
                present.add(directory.relativize(file).toString().replace('\\', '.').replace('/', '.').replaceAll("\\.java$", "")));
        }
        assertEquals(Set.copyOf(listed), present, config + " must list exactly the classes in " + directory
            + " (ordinary classes belong outside the mixin package)");
    }
}
