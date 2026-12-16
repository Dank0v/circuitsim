package com.circuitsim;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Machine-wide settings, in {@code config/circuitsim-common.toml}. They are
 * read where simulations run: the integrated server in single player, the
 * server on a dedicated server.
 */
public final class CircuitSimConfig {

    private CircuitSimConfig() {}

    public static final String DEFAULT_EXECUTABLE = "bundled";
    public static final int    DEFAULT_TIMEOUT_SECONDS = 300;
    public static final String DEFAULT_FULL_ACCESS = "auto";

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.ConfigValue<String> NGSPICE_EXECUTABLE;
    private static final ForgeConfigSpec.IntValue NGSPICE_TIMEOUT_SECONDS;
    private static final ForgeConfigSpec.ConfigValue<String> FULL_ACCESS;
    private static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> ALLOWED_LIBRARY_DIRS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("ngspice");
        NGSPICE_EXECUTABLE = b.comment(
                        "Which ngspice runs the simulations:",
                        "  \"bundled\"  the copy inside the mod. Where the mod has no build for this",
                        "             platform, an ngspice on PATH is used instead.",
                        "  \"system\"   ngspice_con or ngspice from PATH.",
                        "  or the full path of an ngspice executable, e.g. \"C:/Spice64/bin/ngspice_con.exe\".")
                .define("executable", DEFAULT_EXECUTABLE);
        NGSPICE_TIMEOUT_SECONDS = b.comment(
                        "A simulation still running after this many seconds is stopped.")
                .defineInRange("timeoutSeconds", DEFAULT_TIMEOUT_SECONDS, 5, 86400);
        b.pop();

        b.push("security");
        FULL_ACCESS = b.comment(
                        "Who may use every ngspice command and include any file as a model library.",
                        "ngspice can run programs and write files on the machine that simulates (shell,",
                        "wrdata, > redirection, ...): on a server, that is the server. Everyone else gets",
                        "the simulation and output commands only, and libraries from circuitsim/libs.",
                        "  \"auto\"      the player in single player and the host of a LAN world; on a",
                        "              dedicated server, nobody.",
                        "  \"ops\"       as auto, plus operators of permission level 4.",
                        "  \"everyone\"  every player. Only where you would trust each of them with a",
                        "              shell on this machine.",
                        "  \"nobody\"    nobody, not even in single player.")
                .defineInList("fullAccess", DEFAULT_FULL_ACCESS, java.util.List.of("auto", "ops", "everyone", "nobody"));
        ALLOWED_LIBRARY_DIRS = b.comment(
                        "Folders, besides <game>/circuitsim/libs, whose files players without full access",
                        "may include as model libraries, e.g. [\"/opt/pdk/sky130A/libs.tech\"].")
                .defineListAllowEmpty(java.util.List.of("allowedLibraryDirs"), java.util.List::of,
                        o -> o instanceof String);
        b.pop();
        SPEC = b.build();
    }

    /** The {@code executable} setting; the default before the config is loaded. */
    public static String ngspiceExecutable() {
        if (!SPEC.isLoaded()) return DEFAULT_EXECUTABLE;
        String v = NGSPICE_EXECUTABLE.get();
        return v == null || v.isBlank() ? DEFAULT_EXECUTABLE : v.trim();
    }

    /** The {@code timeoutSeconds} setting; the default before the config is loaded. */
    public static int ngspiceTimeoutSeconds() {
        return SPEC.isLoaded() ? NGSPICE_TIMEOUT_SECONDS.get() : DEFAULT_TIMEOUT_SECONDS;
    }

    /** The {@code security.fullAccess} setting; the default before the config is loaded. */
    public static String fullAccess() {
        return SPEC.isLoaded() ? FULL_ACCESS.get() : DEFAULT_FULL_ACCESS;
    }

    /** The {@code security.allowedLibraryDirs} setting; empty before the config is loaded. */
    public static java.util.List<String> allowedLibraryDirs() {
        if (!SPEC.isLoaded()) return java.util.List.of();
        java.util.List<String> dirs = new java.util.ArrayList<>();
        for (Object o : ALLOWED_LIBRARY_DIRS.get()) dirs.add(String.valueOf(o));
        return dirs;
    }
}
