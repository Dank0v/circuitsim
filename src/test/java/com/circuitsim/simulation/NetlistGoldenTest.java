package com.circuitsim.simulation;

import com.circuitsim.simulation.NetlistBuilder.CircuitComponent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Every netlist builder, fed the test circuits, must give exactly the text in
 * src/test/resources/golden. A change to what the mod sends ngspice shows up
 * here as a diff to review; after an intended change, rewrite the files with
 * {@code ./gradlew test -PupdateGolden}.
 */
class NetlistGoldenTest {
    private static final Path GOLDEN = Paths.get(
            System.getProperty("circuitsim.goldenDir", "src/test/resources/golden"));
    private static final boolean UPDATE = Boolean.getBoolean("circuitsim.updateGolden");

    /** Every netlist the builders produce for the test circuits, keyed by golden file name. */
    static Map<String, String> generateAll() {
        Map<String, String> out = new LinkedHashMap<>();
        String lib = TestCircuits.vendorLib().toString();
        Map<String, Supplier<List<CircuitComponent>>> circuits = new LinkedHashMap<>();
        circuits.put("mixed", () -> TestCircuits.mixed(1, 8));
        circuits.put("plain", TestCircuits::plain);
        for (Map.Entry<String, Supplier<List<CircuitComponent>>> e : circuits.entrySet()) {
            String name = e.getKey();
            Supplier<List<CircuitComponent>> c = e.getValue();
            for (String mode : List.of("hsa", "psa")) {
                // hsa takes `.lib <path> <section>` lines; psa takes .INCLUDE
                // paths, which also drive the model-kind lookup.
                String libPath = mode.equals("hsa") ? lib + " tt" : "";
                String libPaths = mode.equals("psa") ? lib : "";
                var probes = TestCircuits.probes();
                var cps = TestCircuits.currentProbes();
                var cmds = TestCircuits.commands();
                var plots = TestCircuits.plots();
                out.put(name + "/op-" + mode, NetlistBuilder.buildNetlist(
                        c.get(), probes, cps, "none", libPath, libPaths, mode, cmds, plots));
                out.put(name + "/ac-" + mode, NetlistBuilder.buildAcNetlist(
                        c.get(), probes, cps, 1, 1e6, 10, "none", libPath, libPaths, mode, cmds, plots));
                out.put(name + "/stb-" + mode, NetlistBuilder.buildStbNetlist(
                        c.get(), probes, 2, 9, 1, 1e8, 20, "none", libPath, libPaths, mode, mode.equals("hsa")));
                out.put(name + "/noise-" + mode, NetlistBuilder.buildNoiseNetlist(
                        c.get(), probes, cps, "out", "0", "V1", "dec", 10, 1, 1e6, 5,
                        "none", libPath, libPaths, mode, cmds));
                out.put(name + "/dc-" + mode, NetlistBuilder.buildDcNetlist(
                        c.get(), probes, cps, "V1", 0, 5, 0.5, mode.equals("psa"), "V2", 0, 1, 0.25,
                        "none", libPath, libPaths, mode, cmds, plots));
                out.put(name + "/tran-" + mode, NetlistBuilder.buildTranNetlist(
                        c.get(), probes, cps, 1e-6, 2e-3, "none", libPath, libPaths, mode, cmds, plots));
            }
            out.put(name + "/subckt", NetlistBuilder.buildSubcktDefinition(
                    "MYSUB", List.of("in", "out", "gnd"), c.get(), TestCircuits.probes()));
            StringBuilder devices = new StringBuilder();
            for (var d : NetlistBuilder.describeDevices(c.get())) devices.append(d).append('\n');
            for (var s : NetlistBuilder.describeSubcircuitInstances(c.get())) devices.append(s).append('\n');
            out.put(name + "/devices", devices.toString());
        }
        out.replaceAll((k, v) -> v.replace(lib, "<LIB>").replace("\r\n", "\n"));
        return out;
    }

    @Test
    void netlistsMatchGoldenFiles() throws IOException {
        Locale saved = Locale.getDefault();
        Map<String, String> actual;
        try {
            Locale.setDefault(Locale.ROOT);
            actual = generateAll();
        } finally {
            Locale.setDefault(saved);
        }
        List<String> problems = new ArrayList<>();
        Path actualDir = Paths.get("build", "golden-actual");
        for (Map.Entry<String, String> e : actual.entrySet()) {
            Path file = GOLDEN.resolve(e.getKey() + ".txt");
            if (UPDATE) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, e.getValue(), StandardCharsets.UTF_8);
                continue;
            }
            if (!Files.isRegularFile(file)) {
                problems.add(e.getKey() + ": no golden file (run ./gradlew test -PupdateGolden)");
                continue;
            }
            String expected = Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
            if (!expected.equals(e.getValue())) {
                Path out = actualDir.resolve(e.getKey() + ".txt");
                Files.createDirectories(out.getParent());
                Files.writeString(out, e.getValue(), StandardCharsets.UTF_8);
                problems.add(e.getKey() + ": " + firstDifference(expected, e.getValue()) + " (whole output in " + out + ")");
            }
        }
        try (Stream<Path> files = Files.walk(GOLDEN)) {
            for (Path f : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                String key = GOLDEN.relativize(f).toString().replace('\\', '/').replaceFirst("\\.txt$", "");
                if (actual.containsKey(key)) continue;
                if (UPDATE) Files.delete(f);
                else problems.add(key + ": golden file no test produces (run ./gradlew test -PupdateGolden)");
            }
        }
        if (!problems.isEmpty()) fail(problems.size() + " netlist(s) changed:\n  " + String.join("\n  ", problems));
    }

    /** The netlist text is the same whatever number format the computer uses. */
    @Test
    void netlistsDontDependOnTheLocale() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.ROOT);
            Map<String, String> root = generateAll();
            for (Locale l : List.of(Locale.GERMANY, new Locale("bg", "BG"), Locale.FRANCE, new Locale("tr", "TR"))) {
                Locale.setDefault(l);
                Map<String, String> other = generateAll();
                for (String k : root.keySet()) {
                    if (!root.get(k).equals(other.get(k))) {
                        fail(k + " differs with locale " + l + ": " + firstDifference(root.get(k), other.get(k)));
                    }
                }
            }
        } finally {
            Locale.setDefault(saved);
        }
    }

    private static String firstDifference(String expected, String actual) {
        String[] a = expected.split("\n", -1), b = actual.split("\n", -1);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            String x = i < a.length ? a[i] : "<end>", y = i < b.length ? b[i] : "<end>";
            if (!x.equals(y)) return "line " + (i + 1) + " was \"" + x + "\", now \"" + y + "\"";
        }
        return "same lines, different line endings";
    }
}
