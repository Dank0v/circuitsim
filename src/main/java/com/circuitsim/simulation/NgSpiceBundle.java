package com.circuitsim.simulation;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * The ngspice build that ships inside the mod jar.
 *
 * <p>The Gradle build copies {@code ngspice-dist/<platform>/} into the jar as
 * {@code /ngspice/<platform>/}, next to a {@code MANIFEST} that lists each
 * file's SHA-256, size and path. A program can't run from inside a jar, so on
 * first use the files are unpacked into a folder named after the manifest's
 * hash, checked against it, and run from there. Another mod version with other
 * binaries unpacks into a new folder; folders no version has used for a week
 * are removed.
 *
 * <p>The same base folder holds the per-simulation work folders. It is chosen
 * so that ngspice can use its path: the Windows build finds its code models
 * through ANSI file APIs, which mangle characters outside the system code page
 * (a Cyrillic user name on an English Windows, say), so on Windows a game
 * folder whose path isn't plain ASCII falls back to
 * {@code %ProgramData%\CircuitSim}.
 */
public final class NgSpiceBundle {

    private NgSpiceBundle() {}

    /** An unpacked, checked ngspice and how to start it. */
    public record Install(String platform, Path root, Path executable,
                          Map<String, String> envSet, List<String> envRemove) {}

    private static final String RES_ROOT = "/ngspice/";
    private static final String COMPLETE = ".complete";
    private static final String[] CODE_MODELS =
            { "spice2poly", "analog", "digital", "xtradev", "xtraevt", "table", "tlines" };
    private static final Pattern SAFE_ENTRY = Pattern.compile("[A-Za-z0-9._+-]+(/[A-Za-z0-9._+-]+)*");
    private static final Pattern INSTALL_NAME = Pattern.compile("[a-z]+-[a-z0-9_]+-[0-9a-f]{12}");
    private static final Pattern LEGACY_TEMP = Pattern.compile("circuitsim\\d+");
    private static final Pattern LEGACY_TEMP_FILE = Pattern.compile("circuit\\.cir|\\.spiceinit|lib_\\d+\\.lib");
    private static final Duration UNUSED_INSTALL_AGE = Duration.ofDays(7);
    private static final Duration STALE_WORK_AGE = Duration.ofDays(2);

    private static volatile Path gameDir;
    private static Path baseDir;
    private static Install cached;
    private static final AtomicBoolean SWEPT = new AtomicBoolean();

    private record Entry(String sha256, long size, String path) {}

    /** Called from the mod constructor; before that the working directory is used. */
    public static void setGameDir(Path dir) {
        gameDir = dir;
    }

    /** The game folder: what {@link #setGameDir} set, else the working directory. */
    public static Path gameDir() {
        Path g = gameDir;
        return g != null ? g : Paths.get("").toAbsolutePath();
    }

    /** {@code windows-x86_64}, {@code linux-aarch64}, … or {@code null} for an unknown OS or CPU. */
    public static String platform() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        String o = os.startsWith("windows") ? "windows"
                : os.startsWith("mac") || os.contains("darwin") ? "macos"
                : os.startsWith("linux") ? "linux"
                : null;
        String a = switch (arch) {
            case "amd64", "x86_64", "x64" -> "x86_64";
            case "aarch64", "arm64" -> "aarch64";
            default -> null;
        };
        return o == null || a == null ? null : o + "-" + a;
    }

    /** Builds to try, best first: ARM Windows and Macs also run x86_64 programs. */
    private static List<String> platformCandidates() {
        String p = platform();
        if (p == null) return List.of();
        return switch (p) {
            case "windows-aarch64" -> List.of(p, "windows-x86_64");
            case "macos-aarch64" -> List.of(p, "macos-x86_64");
            default -> List.of(p);
        };
    }

    /** Whether the jar carries an ngspice this machine can run. */
    public static boolean available() {
        for (String p : platformCandidates()) {
            if (NgSpiceBundle.class.getResource(RES_ROOT + p + "/MANIFEST") != null) return true;
        }
        return false;
    }

    /**
     * Returns the bundled ngspice for this machine, unpacking it first if
     * needed, or {@code null} when the jar has no build for this platform.
     */
    public static synchronized Install install() throws IOException {
        if (cached != null) {
            byte[] manifest = readResource(RES_ROOT + cached.platform() + "/MANIFEST");
            if (manifest != null && isComplete(cached.root(), parseManifest(manifest), hash12(manifest))) {
                return cached;
            }
            cached = null;
        }
        for (String plat : platformCandidates()) {
            byte[] manifest = readResource(RES_ROOT + plat + "/MANIFEST");
            if (manifest == null) continue;
            List<Entry> entries = parseManifest(manifest);
            String hash = hash12(manifest);
            Path installs = baseDir().resolve("ngspice");
            Path root = installs.resolve(plat + "-" + hash);
            if (!isComplete(root, entries, hash)) unpack(plat, entries, hash, root);
            writeSpinit(root, plat);
            try {
                Files.setLastModifiedTime(root.resolve(COMPLETE), FileTime.fromMillis(System.currentTimeMillis()));
            } catch (IOException ignored) {}
            removeUnusedInstalls(installs, root);
            cached = describe(plat, root);
            return cached;
        }
        return null;
    }

    /** A fresh, empty folder for one simulation run. The caller deletes it. */
    public static Path newWorkDir() throws IOException {
        Path work = baseDir().resolve("work");
        Files.createDirectories(work);
        if (SWEPT.compareAndSet(false, true)) {
            Thread t = new Thread(() -> sweepStale(work), "CircuitSim-cleanup");
            t.setDaemon(true);
            t.start();
        }
        return Files.createTempDirectory(work, "run-");
    }

    /** Deletes a folder and everything in it; failures are ignored. */
    public static void deleteTreeQuietly(Path dir) {
        if (dir == null) return;
        try {
            deleteTree(dir);
        } catch (IOException ignored) {}
    }

    // ---------------------------------------------------------------------
    // Base folder
    // ---------------------------------------------------------------------

    static synchronized Path baseDir() {
        if (baseDir == null) baseDir = chooseBaseDir();
        return baseDir;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    private static Path chooseBaseDir() {
        List<Path> candidates = new ArrayList<>();
        Path game = gameDir();
        candidates.add(game.resolve("circuitsim"));
        try {
            if (isWindows()) {
                String programData = System.getenv("ProgramData");
                if (programData != null && !programData.isBlank()) {
                    candidates.add(Paths.get(programData, "CircuitSim"));
                }
            } else {
                String user = System.getProperty("user.name", "user").replaceAll("[^A-Za-z0-9._-]", "_");
                candidates.add(Paths.get(System.getProperty("java.io.tmpdir"), "circuitsim-" + user));
            }
        } catch (InvalidPathException ignored) {}
        for (Path c : candidates) {
            Path abs = c.toAbsolutePath().normalize();
            if (!usableByNgspice(abs)) continue;
            try {
                Files.createDirectories(abs);
                if (Files.isWritable(abs)) return abs;
            } catch (IOException | SecurityException ignored) {}
        }
        return candidates.get(0).toAbsolutePath().normalize();
    }

    /**
     * Whether ngspice can use this path. Windows: printable ASCII only (see
     * the class comment). Elsewhere: no control characters and no single
     * quote, which delimits the code-model paths in {@code spinit}.
     */
    static boolean usableByNgspice(Path p) {
        boolean windows = isWindows();
        String s = p.toString();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch < 0x20 || ch == 0x7f) return false;
            if (windows ? ch > 0x7e : ch == '\'') return false;
        }
        return true;
    }

    // ---------------------------------------------------------------------
    // Unpacking
    // ---------------------------------------------------------------------

    private static byte[] readResource(String name) throws IOException {
        try (InputStream in = NgSpiceBundle.class.getResourceAsStream(name)) {
            return in == null ? null : in.readAllBytes();
        }
    }

    private static List<Entry> parseManifest(byte[] manifest) throws IOException {
        List<Entry> entries = new ArrayList<>();
        for (String line : new String(manifest, StandardCharsets.UTF_8).split("\n")) {
            line = line.strip();
            if (line.isEmpty()) continue;
            String[] f = line.split(" ", 3);
            if (f.length != 3 || !f[0].matches("[0-9a-f]{64}") || !SAFE_ENTRY.matcher(f[2]).matches()
                    || f[2].contains("..")) {
                throw new IOException("The mod's ngspice MANIFEST is malformed: " + line);
            }
            entries.add(new Entry(f[0], Long.parseLong(f[1]), f[2]));
        }
        if (entries.isEmpty()) throw new IOException("The mod's ngspice MANIFEST is empty");
        return entries;
    }

    private static String hash12(byte[] manifest) {
        return hex(sha256().digest(manifest)).substring(0, 12);
    }

    private static boolean isComplete(Path root, List<Entry> entries, String hash) {
        try {
            Path marker = root.resolve(COMPLETE);
            if (!Files.isRegularFile(marker)) return false;
            if (!Files.readString(marker, StandardCharsets.UTF_8).strip().equals(hash)) return false;
            for (Entry e : entries) {
                Path f = root.resolve(e.path());
                if (!Files.isRegularFile(f) || Files.size(f) != e.size()) return false;
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void unpack(String plat, List<Entry> entries, String hash, Path root) throws IOException {
        Path parent = root.getParent();
        Files.createDirectories(parent);
        if (Files.exists(root)) deleteTree(root);   // an earlier, broken unpack
        Path tmp = Files.createTempDirectory(parent, ".unpack-");
        try {
            byte[] buf = new byte[1 << 16];
            for (Entry e : entries) {
                Path target = tmp.resolve(e.path()).normalize();
                if (!target.startsWith(tmp)) throw new IOException("Bad path in the ngspice MANIFEST: " + e.path());
                Files.createDirectories(target.getParent());
                MessageDigest md = sha256();
                long size = 0;
                try (InputStream in = NgSpiceBundle.class.getResourceAsStream(RES_ROOT + plat + "/" + e.path())) {
                    if (in == null) throw new IOException("The mod jar is missing ngspice/" + plat + "/" + e.path());
                    try (OutputStream out = Files.newOutputStream(target)) {
                        for (int n; (n = in.read(buf)) > 0; ) {
                            md.update(buf, 0, n);
                            out.write(buf, 0, n);
                            size += n;
                        }
                    }
                }
                if (size != e.size() || !hex(md.digest()).equals(e.sha256())) {
                    throw new IOException("ngspice/" + plat + "/" + e.path() + " in the mod jar is damaged");
                }
                if (e.path().startsWith("bin/") && !target.toFile().setExecutable(true, false)) {
                    throw new IOException("Couldn't make " + target + " executable");
                }
            }
            Files.writeString(tmp.resolve(COMPLETE), hash + "\n", StandardCharsets.UTF_8);
            moveIntoPlace(tmp, root, entries, hash);
        } finally {
            if (Files.exists(tmp)) deleteTreeQuietly(tmp);
        }
    }

    /**
     * Renames the finished folder into place. Retries for a moment because a
     * virus scanner may still hold the fresh executable open on Windows.
     */
    private static void moveIntoPlace(Path tmp, Path root, List<Entry> entries, String hash) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 10; attempt++) {
            try {
                Files.move(tmp, root, StandardCopyOption.ATOMIC_MOVE);
                return;
            } catch (IOException e) {
                // Another game sharing this folder may have finished first.
                if (isComplete(root, entries, hash)) return;
                last = e;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new IOException("Couldn't move the unpacked ngspice to " + root + ": " + last, last);
    }

    /** Init file ngspice reads at start; rewritten when the folder or CPU count changes. */
    private static void writeSpinit(Path root, String plat) throws IOException {
        boolean windows = plat.startsWith("windows");
        int threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
        StringBuilder sb = new StringBuilder();
        sb.append("* ngspice init file of the copy bundled with CircuitSim.\n");
        sb.append("* The mod rewrites this file; edits are lost.\n");
        sb.append("alias exit quit\n");
        sb.append("alias acct rusage all\n");
        if (windows) sb.append("set filetype=ascii\n");   // as in the official Windows package
        sb.append("set num_threads=").append(threads).append('\n');
        sb.append("unset osdi_enabled\n");
        sb.append("if $?xspice_enabled\n");
        for (String cm : CODE_MODELS) {
            Path file = root.resolve("lib").resolve("ngspice").resolve(cm + ".cm");
            if (!Files.isRegularFile(file)) continue;
            if (windows) {
                // Resolved against the folder of ngspice_con.exe.
                sb.append(" codemodel ../lib/ngspice/").append(cm).append(".cm\n");
            } else {
                // Single quotes keep a path with spaces in one piece.
                sb.append(" codemodel '").append(file.toAbsolutePath()).append("'\n");
            }
        }
        sb.append("end\n");
        String content = sb.toString();

        Path scripts = root.resolve("share").resolve("ngspice").resolve("scripts");
        Files.createDirectories(scripts);
        Path spinit = scripts.resolve("spinit");
        if (Files.isRegularFile(spinit)
                && new String(Files.readAllBytes(spinit), StandardCharsets.UTF_8).equals(content)) {
            return;
        }
        Path tmp = Files.createTempFile(scripts, "spinit", ".tmp");
        try {
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            Files.move(tmp, spinit, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // Windows refuses while another ngspice is reading the file. Its
            // old copy differs at most in num_threads (Windows paths in it
            // are relative), so keep it; without one there is nothing to run.
            if (!windows || !Files.isRegularFile(spinit)) throw e;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static Install describe(String plat, Path root) {
        boolean windows = plat.startsWith("windows");
        Path exe = root.resolve("bin").resolve(windows ? "ngspice_con.exe" : "ngspice");
        if (windows) {
            // ngspice_con.exe finds share\ngspice\scripts\spinit next to its
            // own folder; variables left by another ngspice install would
            // point it at that install's spinit and code models instead.
            return new Install(plat, root, exe, Map.of(), List.of("SPICE_LIB_DIR", "SPICE_SCRIPTS"));
        }
        // The Unix build has its install prefix compiled in; these point it here.
        Path share = root.resolve("share").resolve("ngspice");
        return new Install(plat, root, exe, Map.of(
                "SPICE_LIB_DIR", share.toAbsolutePath().toString(),
                "SPICE_SCRIPTS", share.resolve("scripts").toAbsolutePath().toString()), List.of());
    }

    // ---------------------------------------------------------------------
    // Cleanup
    // ---------------------------------------------------------------------

    private static void removeUnusedInstalls(Path installs, Path current) {
        long cutoff = System.currentTimeMillis() - UNUSED_INSTALL_AGE.toMillis();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(installs)) {
            for (Path p : ds) {
                if (p.equals(current) || !Files.isDirectory(p)) continue;
                String name = p.getFileName().toString();
                boolean install = INSTALL_NAME.matcher(name).matches();
                boolean unpack = name.startsWith(".unpack-");
                if (!install && !unpack) continue;
                Path stamp = install && Files.exists(p.resolve(COMPLETE)) ? p.resolve(COMPLETE) : p;
                if (Files.getLastModifiedTime(stamp).toMillis() < cutoff) deleteTreeQuietly(p);
            }
        } catch (IOException ignored) {}
    }

    /**
     * Removes work folders left by runs that never finished (the game was
     * killed mid-simulation), and the temp folders older versions leaked into
     * the system temp folder, but only those holding nothing but the files
     * those versions wrote.
     */
    private static void sweepStale(Path work) {
        long cutoff = System.currentTimeMillis() - STALE_WORK_AGE.toMillis();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(work, "run-*")) {
            for (Path p : ds) {
                if (Files.isDirectory(p) && Files.getLastModifiedTime(p).toMillis() < cutoff) deleteTreeQuietly(p);
            }
        } catch (IOException ignored) {}

        Path tmp;
        try {
            tmp = Paths.get(System.getProperty("java.io.tmpdir"));
        } catch (InvalidPathException e) {
            return;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(tmp, "circuitsim*")) {
            for (Path p : ds) {
                if (!LEGACY_TEMP.matcher(p.getFileName().toString()).matches()) continue;
                if (!Files.isDirectory(p) || Files.getLastModifiedTime(p).toMillis() >= cutoff) continue;
                boolean ours = true;
                try (DirectoryStream<Path> files = Files.newDirectoryStream(p)) {
                    for (Path f : files) {
                        if (!Files.isRegularFile(f) || !LEGACY_TEMP_FILE.matcher(f.getFileName().toString()).matches()) {
                            ours = false;
                            break;
                        }
                    }
                }
                if (ours) deleteTreeQuietly(p);
            }
        } catch (IOException ignored) {}
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path d, IOException exc) throws IOException {
                if (exc != null) throw exc;
                Files.delete(d);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    // ---------------------------------------------------------------------

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);   // every JVM has SHA-256
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
        return sb.toString();
    }
}
