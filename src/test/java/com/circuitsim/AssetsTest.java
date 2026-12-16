package com.circuitsim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The resource files point at each other by name, and a wrong name fails
 * only as a purple-black block and a log warning. Checks every reference
 * between blockstates, models and textures of the mod.
 */
class AssetsTest {

    private static final Path ASSETS = Paths.get("src", "main", "resources", "assets", CircuitSimMod.MODID);

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** {@code circuitsim:block/x} → the file it names under {@code folder}, or null for another namespace. */
    private static Path fileOf(String ref, String folder, String ext) {
        String ns = ref.contains(":") ? ref.substring(0, ref.indexOf(':')) : "minecraft";
        if (!ns.equals(CircuitSimMod.MODID)) return null;
        return ASSETS.resolve(folder).resolve(ref.substring(ref.indexOf(':') + 1) + ext);
    }

    private static List<Path> jsonFiles(Path dir) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
    }

    @Test
    void blockstatesNameModelsThatExist() throws IOException {
        List<String> problems = new ArrayList<>();
        List<Path> files = jsonFiles(ASSETS.resolve("blockstates"));
        assertTrue(files.size() > 20, "found " + files.size() + " blockstates");
        for (Path f : files) {
            JsonObject bs = read(f);
            List<JsonElement> applied = new ArrayList<>();
            if (bs.has("variants")) {
                for (Map.Entry<String, JsonElement> e : bs.getAsJsonObject("variants").entrySet()) applied.add(e.getValue());
            }
            if (bs.has("multipart")) {
                Set<String> conditions = new HashSet<>();
                for (JsonElement part : bs.getAsJsonArray("multipart")) {
                    JsonObject p = part.getAsJsonObject();
                    applied.add(p.get("apply"));
                    String when = p.has("when") ? p.get("when").toString() : "<always>";
                    if (!conditions.add(when)) problems.add(f.getFileName() + ": two parts for " + when);
                }
            }
            for (JsonElement a : applied) {
                JsonArray options = a.isJsonArray() ? a.getAsJsonArray() : wrap(a);
                for (JsonElement o : options) {
                    String model = o.getAsJsonObject().get("model").getAsString();
                    Path file = fileOf(model, "models", ".json");
                    if (file != null && !Files.isRegularFile(file)) problems.add(f.getFileName() + " -> " + model);
                }
            }
        }
        if (!problems.isEmpty()) fail(problems.size() + " broken reference(s):\n  " + String.join("\n  ", problems));
    }

    @Test
    void modelsNameParentsAndTexturesThatExist() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Path f : jsonFiles(ASSETS.resolve("models"))) {
            JsonObject model = read(f);
            if (model.has("parent")) {
                String parent = model.get("parent").getAsString();
                Path file = fileOf(parent, "models", ".json");
                if (file != null && !Files.isRegularFile(file)) problems.add(ASSETS.relativize(f) + " parent " + parent);
            }
            if (model.has("textures")) {
                for (Map.Entry<String, JsonElement> t : model.getAsJsonObject("textures").entrySet()) {
                    String tex = t.getValue().getAsString();
                    if (tex.startsWith("#")) continue;      // a variable, filled in by a child model
                    Path file = fileOf(tex, "textures", ".png");
                    if (file != null && !Files.isRegularFile(file)) problems.add(ASSETS.relativize(f) + " texture " + tex);
                }
            }
        }
        if (!problems.isEmpty()) fail(problems.size() + " broken reference(s):\n  " + String.join("\n  ", problems));
    }

    private static JsonArray wrap(JsonElement e) {
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }
}
