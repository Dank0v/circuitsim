package com.circuitsim.simulation;

import com.circuitsim.CircuitSimConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Where model libraries are, and which of them a restricted player may use.
 *
 * <p>A library path in the Simulate block may be relative: it then means a
 * file under {@code <game>/circuitsim/libs/}, so a world or a server can name
 * its libraries the same way on every machine ({@code
 * sky130A/libs.tech/combined/sky130.lib.spice tt}). Absolute paths work as
 * before. The folder is also inside every launcher's sandbox, so a Flatpak
 * launcher needs no extra permission for it.
 *
 * <p>Players the security setting restricts (see {@link CircuitSimConfig})
 * may include only files in that folder, or in the folders the server lists
 * in {@code security.allowedLibraryDirs}: an {@code .include} of any other
 * file would echo its lines back in ngspice's error messages.
 */
public final class LibraryPaths {
    private LibraryPaths() {}

    /** {@code <game>/circuitsim/libs}. */
    public static Path libsDir() {
        return NgSpiceBundle.gameDir().resolve("circuitsim").resolve("libs");
    }

    /** Creates the libs folder, with a short note on what it is for, if it is missing. */
    public static void ensureLibsDir() {
        Path dir = libsDir();
        try {
            Files.createDirectories(dir);
            Path readme = dir.resolve("README.txt");
            if (!Files.exists(readme)) {
                Files.writeString(readme, String.join("\n",
                        "CircuitSim model libraries",
                        "",
                        "Put SPICE model libraries (.lib, .mod, .spice, ...) in this folder, or in folders",
                        "inside it, and give the Simulate block a path relative to it:",
                        "",
                        "    vendor/opamps.lib",
                        "    sky130A/libs.tech/combined/sky130.lib.spice tt",
                        "",
                        "On a server, players who aren't trusted with every ngspice feature can only",
                        "include libraries from here (and from security.allowedLibraryDirs in",
                        "config/circuitsim-common.toml).",
                        ""), StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException e) {
            // Not fatal: absolute library paths still work.
            com.circuitsim.CircuitSimMod.LOGGER.debug("CircuitSim: couldn't create {}: {}", dir, e.toString());
        }
    }

    /** {@code raw} without one pair of surrounding double quotes, stripped. */
    static String unquote(String raw) {
        String s = raw == null ? "" : raw.strip();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1).strip();
        return s;
    }

    /**
     * True for a path that names a file under the libs folder: not absolute
     * and not starting with {@code ~} (which ngspice expands to the home folder).
     */
    static boolean isRelative(String path) {
        if (path.isEmpty() || path.startsWith("~")) return false;
        try {
            Path p = Paths.get(path);
            // On Windows "\dir\x.lib" has a root but no drive: still not relative.
            return !p.isAbsolute() && p.getRoot() == null;
        } catch (InvalidPathException e) {
            return false;
        }
    }

    /** The file a library path names: relative paths resolve against {@link #libsDir()}. */
    public static Path resolve(String raw) throws InvalidPathException {
        String path = unquote(raw);
        if (path.startsWith("~")) {
            path = System.getProperty("user.home", "") + path.substring(1);
        }
        return isRelative(path) ? libsDir().resolve(path).normalize() : Paths.get(path);
    }

    /**
     * The path to write into the deck for {@code raw}: an absolute path is
     * returned exactly as typed, a relative one becomes the absolute path in
     * the libs folder, quoted when it contains a space.
     */
    public static String forDeck(String raw) {
        String path = unquote(raw);
        if (!isRelative(path)) return raw.strip();
        String abs = libsDir().resolve(path).normalize().toString();
        return abs.contains(" ") ? "\"" + abs + "\"" : abs;
    }

    /**
     * Splits an hsa library line, {@code path [section]}, where the path may be
     * in double quotes. Returns {@code [path, rest]}; rest keeps its own spacing.
     */
    static String[] splitLibLine(String line) {
        String s = line.strip();
        if (s.startsWith("\"")) {
            int close = s.indexOf('"', 1);
            if (close > 0) return new String[]{s.substring(0, close + 1), s.substring(close + 1)};
            return new String[]{s, ""};
        }
        int sp = 0;
        while (sp < s.length() && !Character.isWhitespace(s.charAt(sp))) sp++;
        return new String[]{s.substring(0, sp), s.substring(sp)};
    }

    /**
     * Why a restricted player may not include {@code raw}, or {@code null} when
     * they may: the file is inside the libs folder or an allowed folder, after
     * following links.
     */
    public static String whyNotAllowed(String raw) {
        String shown = unquote(raw);
        Path file;
        try {
            file = resolve(raw);
        } catch (InvalidPathException e) {
            return "'" + shown + "' isn't a valid file path.";
        }
        List<Path> roots = allowedRoots();
        Path real;
        try {
            real = file.toRealPath();
        } catch (IOException | SecurityException e) {
            // Say "not found" only for a file inside an allowed folder, so the
            // message can't be used to probe for files elsewhere.
            for (Path root : roots) {
                if (file.toAbsolutePath().normalize().startsWith(root.toAbsolutePath().normalize())) {
                    return "Library '" + shown + "' not found in " + root + ".";
                }
            }
            return outside(shown);
        }
        for (Path root : roots) {
            try {
                if (real.startsWith(root.toRealPath())) return null;
            } catch (IOException | SecurityException ignored) {
                // A listed folder that doesn't exist allows nothing.
            }
        }
        return outside(shown);
    }

    private static String outside(String shown) {
        return "Library '" + shown + "' isn't in circuitsim/libs. On this server, libraries must be "
                + "there (give the path relative to that folder).";
    }

    /** The libs folder and every {@code security.allowedLibraryDirs} entry. */
    static List<Path> allowedRoots() {
        List<Path> roots = new ArrayList<>();
        roots.add(libsDir());
        for (String dir : CircuitSimConfig.allowedLibraryDirs()) {
            try {
                if (!dir.isBlank()) roots.add(Paths.get(dir.strip()));
            } catch (InvalidPathException ignored) {}
        }
        return roots;
    }

    /**
     * Checks the Simulate block's library settings for a restricted player:
     * the hsa list ({@code path [section]} per line) or, for psa/ki/lt, the
     * include list (a path per line). Returns the first problem, or null.
     */
    public static String checkSettings(String pdkLibPath, String pdkLibPaths, String ngBehavior) {
        boolean includes = "psa".equals(ngBehavior) || "ki".equals(ngBehavior) || "lt".equals(ngBehavior);
        String list = includes ? pdkLibPaths : pdkLibPath;
        if (list == null) return null;
        for (String line : list.split("\\r?\\n")) {
            if (line.isBlank()) continue;
            String path = includes ? line : splitLibLine(line)[0];
            String why = whyNotAllowed(path);
            if (why != null) return why;
        }
        return null;
    }
}
