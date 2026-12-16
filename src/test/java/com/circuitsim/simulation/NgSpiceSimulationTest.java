package com.circuitsim.simulation;

import com.circuitsim.CircuitSimConfig;
import com.circuitsim.block.*;
import com.circuitsim.simulation.NetlistBuilder.CircuitComponent;
import com.circuitsim.simulation.NetlistBuilder.ProbeInfo;
import com.circuitsim.testutil.TestBlocks;
import com.electronwill.nightconfig.core.CommentedConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Circuits built from real blocks, simulated by the ngspice this build
 * bundles for the machine running the test, checked against hand
 * calculations. Skipped where the build has no ngspice for this platform.
 */
class NgSpiceSimulationTest {
    @TempDir
    static Path gameDir;

    private int x;

    @BeforeAll
    static void useBundledNgspice() {
        CommentedConfig cfg = CommentedConfig.inMemory();
        cfg.set(List.of("ngspice", "executable"), "bundled");
        cfg.set(List.of("ngspice", "timeoutSeconds"), 120);
        CircuitSimConfig.SPEC.acceptConfig(cfg);
        NgSpiceBundle.setGameDir(gameDir);
        assumeTrue(NgSpiceBundle.available(), "this build bundles no ngspice for " + NgSpiceBundle.platform());
    }

    private CircuitComponent two(Class<? extends Block> type, int a, int b, double value) {
        return new CircuitComponent(TestBlocks.block(type), new BlockPos(x++, 64, 0), a, b, value, "DC", 0);
    }

    private CircuitComponent sub(Class<? extends Block> type, String model, int... pins) {
        return CircuitComponent.subcircuit(TestBlocks.block(type), new BlockPos(x++, 64, 0), pins, model, 0);
    }

    private static NgSpiceRunner.Result run(String netlist) {
        NgSpiceRunner.Result r = NgSpiceRunner.run(netlist, "hsa");
        assertNull(r.error, () -> "ngspice failed: " + r.error + "\n" + netlist);
        return r;
    }

    private static double value(NgSpiceRunner.Result r, String key) {
        Double v = r.values.get(key);
        if (v == null) v = r.extrasByName.get(key);
        assertNotNull(v, () -> key + " missing from " + r.values + " / " + r.extrasByName
                + "\n--- ngspice output ---\n" + r.rawStdout);
        return v;
    }

    @Test
    void dividerOperatingPoint() {
        List<CircuitComponent> c = List.of(
                two(VoltageSourceBlock.class, 1, 0, 12),
                two(ResistorBlock.class, 1, 2, 10e3),
                two(ResistorBlock.class, 2, 0, 4.7e3));
        NgSpiceRunner.Result r = run(NetlistBuilder.buildNetlist(c, List.of(new ProbeInfo(2, "mid", "mid")),
                List.of(), "none", "", "", "hsa", List.of(), List.of()));
        assertEquals(12 * 4.7 / 14.7, value(r, "v(mid)"), 1e-6);
        // ngspice's closing memory summary is not a result (Linux prints "Stack = 0 bytes.").
        if (System.getProperty("os.name").startsWith("Linux")) {
            assertTrue(r.rawStdout.contains("Stack = "), "expected ngspice's memory summary in the output");
        }
        assertFalse(r.extrasByName.containsKey("stack"), () -> "stack read as a value: " + r.extras);
    }

    @Test
    void rcChargesToOneMinusOneOverEAfterOneTimeConstant() {
        List<CircuitComponent> c = new ArrayList<>();
        // pulse 0 -> 1 V, TR = TF = 1 ns, PW = 10 ms, PER = 20 ms
        c.add(new CircuitComponent(TestBlocks.block(VoltageSourcePulseBlock.class), new BlockPos(x++, 64, 0),
                1, 0, -1, -1, 1, "PULSE", 20e-3, "", 0, 1e-9, 1e-9, 10e-3, 0));
        c.add(two(ResistorBlock.class, 1, 2, 1e3));
        c.add(two(CapacitorBlock.class, 2, 0, 1e-6));
        NgSpiceRunner.Result r = run(NetlistBuilder.buildTranNetlist(c, List.of(new ProbeInfo(2, "rc", "rc")),
                List.of(), 10e-6, 3e-3, "none", "", "", "hsa",
                List.of("meas tran vtau FIND v(rc) AT=1m"), List.of()));
        // Transient decks print vector tables; the measurement is read from ngspice's own line.
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^\\s*vtau\\s*=\\s*(\\S+)").matcher(r.rawStdout);
        assertTrue(m.find(), () -> "no vtau line in\n" + r.rawStdout);
        assertEquals(1 - Math.exp(-1), Double.parseDouble(m.group(1)), 0.01);
    }

    @Test
    void rcLowPassCornerFrequency() {
        List<CircuitComponent> c = new ArrayList<>();
        c.add(new CircuitComponent(TestBlocks.block(VoltageSourceBlock.class), new BlockPos(x++, 64, 0),
                1, 0, -1, -1, 0, "DC", 0, "", 1, 1, 1, 1, 0, null, "", "", "", "", "", 1.0, ""));
        c.add(two(ResistorBlock.class, 1, 2, 1e3));
        c.add(two(CapacitorBlock.class, 2, 0, 1e-6));
        NgSpiceRunner.Result r = run(NetlistBuilder.buildAcNetlist(c, List.of(new ProbeInfo(2, "rc", "rc")),
                List.of(), 1, 1e6, 50, "none", "", "", "hsa",
                List.of("meas ac f3db WHEN vdb(rc)=-3.0103"), List.of()));
        assertEquals(1 / (2 * Math.PI * 1e3 * 1e-6), value(r, "f3db"), 1.0);
    }

    @Test
    void genericOpAmpInvertingAmplifier() {
        List<CircuitComponent> c = List.of(
                two(VoltageSourceBlock.class, 7, 0, 15),
                two(VoltageSourceBlock.class, 0, 8, 15),
                two(VoltageSourceBlock.class, 1, 0, 0.5),
                two(ResistorBlock.class, 1, 2, 1e3),
                two(ResistorBlock.class, 2, 3, 10e3),
                sub(AmplifierBlock.class, "", 0, 2, 7, 8, 3));   // inp inn vcc vee out, blank model
        NgSpiceRunner.Result r = run(NetlistBuilder.buildNetlist(c, List.of(new ProbeInfo(3, "out", "out")),
                List.of(), "none", "", "", "hsa", List.of(), List.of()));
        assertEquals(-5.0, value(r, "v(out)"), 0.005);
    }

    @Test
    void genericTransistorsConduct() {
        List<CircuitComponent> c = List.of(
                two(VoltageSourceBlock.class, 1, 0, 12),
                two(ResistorBlock.class, 1, 2, 2.2e3),          // NPN collector load
                two(ResistorBlock.class, 1, 3, 1e6),            // base bias
                sub(DiscreteNpnBlock.class, "", 2, 3, 0),
                two(ResistorBlock.class, 1, 4, 100),            // NMOS drain load
                two(VoltageSourceBlock.class, 5, 0, 3),         // gate drive
                sub(DiscreteNmosBlock.class, "", 4, 5, 0));
        NgSpiceRunner.Result r = run(NetlistBuilder.buildNetlist(c,
                List.of(new ProbeInfo(2, "c", "c"), new ProbeInfo(4, "d", "d")),
                List.of(), "none", "", "", "hsa", List.of(), List.of()));
        // NPN: Ib ~ 11.3 uA, beta ~ 200 -> Ic ~ 1.5-2.3 mA -> Vc a few volts below 12
        double vc = value(r, "v(c)");
        assertEquals(8.0, vc, 3.0, "collector voltage");
        // NMOS: Vgs - Vto = 1 V, Kp = 0.2 -> about 0.1 A through 100 ohm -> Vd near 2 V
        double vd = value(r, "v(d)");
        assertEquals(2.0, vd, 1.5, "drain voltage");
    }

    @Test
    void codeModelsLoadForPolySources() {
        NgSpiceRunner.Result r = run("poly\nV1 1 0 2\nE1 2 0 POLY(1) 1 0 0 3\nR1 2 0 1k\n"
                + ".control\nop\nprint v(2)\n.endc\n.end\n");
        assertEquals(6.0, value(r, "v(2)"), 1e-9);
    }

    // ── runs for players ──────────────────────────────────────────────────────

    private static final String HEADER = "* CircuitSim Netlist\nV1 1 0 DC 1\nR1 1 0 1k\n";

    @Test
    void aRestrictedRunRefusesADeckThatReachesTheMachine() {
        Path marker = gameDir.resolve("pwned.txt");
        String deck = HEADER + ".control\nop\nshell touch " + marker + "\n.endc\n.end\n";
        NgSpiceRunner.Result[] r = new NgSpiceRunner.Result[1];
        SimulationRun.detached(true).execute(() -> r[0] = NgSpiceRunner.run(deck, "hsa"));
        assertNotNull(r[0].error);
        assertTrue(r[0].error.contains("'shell' isn't allowed"), r[0].error);
        assertFalse(Files.exists(marker));
    }

    @Test
    void aRestrictedRunStillSimulates() {
        String deck = HEADER + ".control\nop\nlet half = v(1)/2\nprint half\n.endc\n.end\n";
        NgSpiceRunner.Result[] r = new NgSpiceRunner.Result[1];
        SimulationRun.detached(true).execute(() -> r[0] = NgSpiceRunner.run(deck, "hsa"));
        assertNull(r[0].error, () -> r[0].error);
        assertEquals(0.5, value(r[0], "half"), 1e-9);
    }

    @Test
    void cancelStopsTheRunningNgspice() throws InterruptedException {
        // A control loop that would run for hours.
        String deck = HEADER + ".control\nlet k = 0\nwhile k < 1e12\nlet k = k + 1\nend\n.endc\n.end\n";
        UUID player = UUID.randomUUID();
        SimulationRun run = SimulationRun.begin(player, false);
        assertNotNull(run);
        assertNull(SimulationRun.begin(player, false), "a player gets one run at a time");

        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread worker = new Thread(() -> run.execute(() -> {
            try {
                NgSpiceRunner.run(deck, "hsa");
            } catch (Throwable t) {
                thrown.set(t);
            }
        }), "test-sim");
        worker.start();
        Thread.sleep(1500);
        assertTrue(worker.isAlive(), "the loop should still be running");
        assertTrue(run.cancel());
        worker.join(15_000);
        assertFalse(worker.isAlive(), "cancel didn't stop ngspice");
        assertTrue(thrown.get() instanceof SimulationRun.Cancelled, () -> String.valueOf(thrown.get()));
        assertFalse(run.cancel(), "a finished run can't be cancelled");

        SimulationRun next = SimulationRun.begin(player, false);
        assertNotNull(next, "the player's slot is free again");
        next.finish();
    }
}
