package com.circuitsim.simulation;

import com.circuitsim.testutil.TestBlocks;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Relative library paths and the libs-folder rule for players without full access. */
class LibraryPathsTest {

    @TempDir
    Path game;
    Path libs;

    @BeforeEach
    void useTempGameDir() throws IOException {
        NgSpiceBundle.setGameDir(game);
        libs = game.resolve("circuitsim").resolve("libs");
        Files.createDirectories(libs.resolve("vendor"));
        Files.writeString(libs.resolve("vendor").resolve("parts.lib"), ".model D1 D\n");
        Files.writeString(game.resolve("secret.txt"), "not a library\n");
    }

    @Test
    void relativePathsMeanTheLibsFolder() {
        assertEquals(libs, LibraryPaths.libsDir());
        assertEquals(libs.resolve("vendor").resolve("parts.lib").toString(), LibraryPaths.forDeck("vendor/parts.lib"));
        assertEquals(libs.resolve("vendor").resolve("parts.lib"), LibraryPaths.resolve("\"vendor/parts.lib\""));
        assertEquals("\"" + libs.resolve("my libs").resolve("x.lib") + "\"", LibraryPaths.forDeck("\"my libs/x.lib\""));
    }

    @Test
    void absolutePathsAreWrittenExactlyAsTyped() {
        String abs = game.resolve("elsewhere").resolve("x.lib").toString();
        assertEquals(abs, LibraryPaths.forDeck(abs));
        assertEquals("\"" + abs + "\"", LibraryPaths.forDeck("  \"" + abs + "\" "));
        assertEquals("~/models/x.lib", LibraryPaths.forDeck("~/models/x.lib"));
    }

    @Test
    void anHsaLineSplitsIntoPathAndSection() {
        assertArrayEquals(new String[]{"x.lib", " tt"}, LibraryPaths.splitLibLine("x.lib tt"));
        assertArrayEquals(new String[]{"\"a b/x.lib\"", "  tt"}, LibraryPaths.splitLibLine("\"a b/x.lib\"  tt"));
        assertArrayEquals(new String[]{"x.lib", ""}, LibraryPaths.splitLibLine("x.lib"));
    }

    @Test
    void theNetlistNamesTheFileInTheLibsFolder() {
        TestBlocks.bootstrap();
        String lib = libs.resolve("vendor").resolve("parts.lib").toString();
        String hsa = NetlistBuilder.buildNetlist(TestCircuits.plain(), TestCircuits.probes(), TestCircuits.currentProbes(),
                "none", "vendor/parts.lib tt", "", "hsa", List.of(), List.of());
        String libInDeck = lib.contains(" ") ? "\"" + lib + "\"" : lib;     // a temp folder with a space
        assertTrue(hsa.contains(".lib " + libInDeck + " tt\n"), hsa);
        String psa = NetlistBuilder.buildNetlist(TestCircuits.plain(), TestCircuits.probes(), TestCircuits.currentProbes(),
                "none", "", "vendor/parts.lib", "psa", List.of(), List.of());
        assertTrue(psa.contains(".INCLUDE \"" + lib + "\"\n"), psa);
    }

    @Test
    void restrictedPlayersMayIncludeOnlyFilesInTheLibsFolder() throws IOException {
        assertNull(LibraryPaths.whyNotAllowed("vendor/parts.lib"));
        assertNull(LibraryPaths.whyNotAllowed(libs.resolve("vendor").resolve("parts.lib").toString()));
        assertNotNull(LibraryPaths.whyNotAllowed("../../secret.txt"));
        assertNotNull(LibraryPaths.whyNotAllowed("vendor/../../../secret.txt"));
        assertNotNull(LibraryPaths.whyNotAllowed(game.resolve("secret.txt").toString()));
        assertNull(LibraryPaths.checkSettings("vendor/parts.lib tt", "", "hsa"));
        assertNotNull(LibraryPaths.checkSettings("vendor/parts.lib tt\n" + game.resolve("secret.txt") + " tt", "", "hsa"));
        assertNotNull(LibraryPaths.checkSettings("", "vendor/parts.lib\n../../secret.txt", "psa"));
        // The hsa list doesn't count in psa mode and the other way round.
        assertNull(LibraryPaths.checkSettings(game.resolve("secret.txt") + " tt", "vendor/parts.lib", "psa"));
    }

    @Test
    void aMissingFileIsReportedOnlyInsideTheLibsFolder() {
        String inside = LibraryPaths.whyNotAllowed("vendor/missing.lib");
        String outside = LibraryPaths.whyNotAllowed(game.resolve("missing.lib").toString());
        assertTrue(inside.contains("not found"), inside);
        assertFalse(outside.contains("not found"), outside);
        assertEquals(LibraryPaths.whyNotAllowed(game.resolve("secret.txt").toString())
                        .replace("secret.txt", "missing.lib"), outside,
                "a missing and an existing file outside must look the same");
    }

    @Test
    void aLinkOutOfTheLibsFolderIsRefused() throws IOException {
        Path link = libs.resolve("escape.lib");
        try {
            Files.createSymbolicLink(link, game.resolve("secret.txt"));
        } catch (UnsupportedOperationException | IOException e) {
            return;     // no symbolic links here (Windows without the privilege)
        }
        assertNotNull(LibraryPaths.whyNotAllowed("escape.lib"));
    }

    @Test
    void theLibsFolderIsCreatedWithANote() throws IOException {
        Path fresh = game.resolve("fresh");
        NgSpiceBundle.setGameDir(fresh);
        LibraryPaths.ensureLibsDir();
        assertTrue(Files.isRegularFile(fresh.resolve("circuitsim").resolve("libs").resolve("README.txt")));
    }
}
