package com.circuitsim.simulation;

import com.circuitsim.network.SimulatePacket;
import com.circuitsim.testutil.TestBlocks;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The safe subset of ngspice for players without full access. The refused
 * decks are the attacks found by trying them on ngspice; the allowed ones are
 * what the mod and its documentation use.
 */
class DeckPolicyTest {

    /** Library check for these tests: only the test library may be included. */
    private static final Function<String, String> TEST_LIB_ONLY =
            p -> p.contains("<LIB>") || p.contains("vendor.lib") ? null : "outside the libs folder";

    private static String deck(String... control) {
        return "* CircuitSim Netlist\nV1 1 0 DC 1\nR1 1 0 1k\n.control\n"
                + String.join("\n", control) + "\n.endc\n.end\n";
    }

    private static void allowed(String deck) {
        String why = DeckPolicy.check(deck, TEST_LIB_ONLY);
        assertNull(why, () -> "refused (" + why + "):\n" + deck);
    }

    private static void refused(String deck) {
        assertNotNull(DeckPolicy.check(deck, TEST_LIB_ONLY), () -> "allowed:\n" + deck);
    }

    @Test
    void everyDeckTheModGeneratesIsAllowed() {
        TestBlocks.bootstrap();
        Map<String, String> decks = NetlistGoldenTest.generateAll();
        int checked = 0;
        for (Map.Entry<String, String> e : decks.entrySet()) {
            if (e.getKey().endsWith("/devices")) continue;
            String why = DeckPolicy.check(BuiltinModels.inject(e.getValue()), TEST_LIB_ONLY);
            assertNull(why, () -> e.getKey() + ": " + why);
            checked++;
        }
        assertEquals(26, checked);
    }

    @Test
    void theSweepAndMonteCarloLoopsAreAllowed() throws Exception {
        TestBlocks.bootstrap();
        String base = NetlistGoldenTest.generateAll().get("plain/tran-hsa");
        String swept = (String) packetHelper("wrapControlWithSweep", new Class<?>[]{String.class, String.class, List.class},
                base, "Rload", List.of(1e3, 2e3, 4.7e3));
        String monteCarlo = (String) packetHelper("wrapControlWithMc", new Class<?>[]{String.class, int.class, int.class},
                base, 20, 1234);
        String withParams = (String) packetHelper("injectParams", new Class<?>[]{String.class, List.class},
                base, List.of("Rload=1000", "Cval = agauss(1n, 0.1n, 3)"));
        String decorated = (String) packetHelper("injectTemp", new Class<?>[]{String.class, double.class},
                withParams, 85.0);
        for (String d : List.of(swept, monteCarlo, decorated)) allowed(d);
    }

    /** Calls one of SimulatePacket's private deck helpers. */
    private static Object packetHelper(String name, Class<?>[] types, Object... args) throws Exception {
        Method m = SimulatePacket.class.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(null, args);
    }

    @Test
    void simulationAndOutputCommandsAreAllowed() {
        allowed(deck("op", "print v(1)", "let gain = v(1)/2", "let high = v(1) > 0.5",
                "if v(1) > 0", "echo high", "else", "echo low", "end",
                "foreach val 1k 2k", "alter R1 $val", "op", "echo R=$val v=$&gain", "end",
                "set units = degrees", "let k = 0", "dowhile k <= 3", "let k = k + 1", "end",
                "while k < 10", "let k = k + 1", "end",
                "meas op vout find v(1)", "fourier 1k v(1)", "show r1", "setplot op1",
                "* a comment", "   print v(1) ; trailing comment"));
    }

    @Test
    void commandsThatReachTheMachineAreRefused() {
        for (String cmd : List.of("shell touch x", "wrdata out.txt v(1)", "write out.raw",
                "wrs2p out.s2p", "codemodel /tmp/x.cm", "osdi /tmp/x.osdi", "pre_osdi x",
                "source /etc/passwd", "cd /", "alias print shell", "load x.raw",
                "circbyline .include /etc/passwd", "hardcopy x.ps v(1)", "gnuplot x v(1)",
                "edit", "snsave x", "snload x y", "rspice", "aspice x", "bug", "mdump x",
                "+ continued", "$c", "!!", "^print^shell^")) {
            refused(deck("op", cmd));
        }
    }

    @Test
    void outputRedirectionIsRefused() {
        refused(deck("op", "print v(1) > out.txt"));
        refused(deck("op", "echo x >> out.txt"));
        refused(deck("op", "echo x >& out.txt"));
        refused(deck("op", "print v(1) \\> out.txt"));
        refused(deck("echo < /etc/hostname"));
        refused(deck("foreach r \">\"", "print v(1) $r out.txt", "end"));
    }

    @Test
    void variablesCantSmuggleInARedirection() {
        // ngspice substitutes variables before it looks for '>': each of these
        // wrote out.txt when tried on ngspice 47, without the policy.
        refused(deck("set f = \">\"", "op", "print v(1) $f out.txt"));
        refused(deck("op", "print v(1) $f out.txt"));
        refused("* t\n.options myopt=\">\"\nV1 1 0 1\n.control\nop\nprint v(1) $myopt out.txt\n.endc\n.end\n");
        refused("* t\n.title > out.txt\nV1 1 0 1\n.end\n");
        refused(deck("print v(1) $curplottitle"));
        refused(deck("echo ${home}"));
        refused(deck("echo $<"));
        allowed(deck("set n = 3", "echo $n ${n} $?n $#n $&n cost: $ 5"));
    }

    @Test
    void backquotesAreRefusedEverywhere() {
        refused(deck("echo `shell touch x`"));
        refused("* t\nV1 1 0 DC `x`\n.end\n");
    }

    @Test
    void leavingTheControlSectionDoesntEscapeTheChecks() {
        refused(deck("op", ".endc", ".include /etc/passwd", ".control", "op"));
        refused(deck("op", ".endc", ".control", "shell id"));
        refused(deck("op", ".ENDC", ".Control", "shell id"));
    }

    @Test
    void librariesMustPassTheLibraryCheck() {
        allowed("* t\n.lib <LIB> tt\n.include \"<LIB>\"\n.inc '<LIB>'\n.INCLUDE <LIB>\nV1 1 0 1\n.end\n");
        refused("* t\n.include /etc/passwd\n.end\n");
        refused("* t\n.include \"/etc/passwd\"\n.end\n");
        refused("* t\n.INC /etc/passwd\n.end\n");
        refused("* t\n.lib /etc/passwd tt\n.end\n");
        refused("* t\n.lib \"/etc/passwd\" tt\n.end\n");
        refused("* t\n.include\n+ /etc/passwd\n.end\n");
        refused("* t\n.include\n.end\n");
        refused("* t\n.model src filesource (file=\"/etc/passwd\" amploffset=[0])\n.end\n");
        refused("* t\n.model st d_state (state_file = \"/etc/passwd\")\n.end\n");
        refused(deck("altermod nch file=/etc/passwd"));
    }

    @Test
    void definedVariablesComeFromSetForeachAndStrcmp() {
        Set<String> names = DeckPolicy.definedVariables(deck(
                "set a = 1 b=2", "set noaskquit", "set lst = ( x y z )", "set q = \"two words\"",
                "foreach v 1 2", "end", "strcmp res $a $b", "let notvar = 1"));
        assertEquals(Set.of("a", "b", "noaskquit", "lst", "q", "v", "res"), names);
    }
}
