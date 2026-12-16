package com.circuitsim.simulation;

import com.circuitsim.block.*;
import com.circuitsim.simulation.NetlistBuilder.CircuitComponent;
import com.circuitsim.simulation.NetlistBuilder.CurrentProbeInfo;
import com.circuitsim.simulation.NetlistBuilder.ProbeInfo;
import com.circuitsim.simulation.NetlistBuilder.UserPlot;
import com.circuitsim.testutil.TestBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Circuits for the netlist tests, built fresh on every call. */
final class TestCircuits {
    private TestCircuits() {}

    /** Every block type the netlist builder knows, with the pins it takes. */
    private record Kind(Class<? extends Block> type, int subcktPins) {}

    private static final int TWO_TERMINAL = 0, AMPLIFIER = -2, VARIABLE = -1;

    private static final List<Kind> KINDS = List.of(
            new Kind(ResistorBlock.class, TWO_TERMINAL),
            new Kind(CapacitorBlock.class, TWO_TERMINAL),
            new Kind(InductorBlock.class, TWO_TERMINAL),
            new Kind(VoltageSourceBlock.class, TWO_TERMINAL),
            new Kind(VoltageSourceSinBlock.class, TWO_TERMINAL),
            new Kind(VoltageSourcePulseBlock.class, TWO_TERMINAL),
            new Kind(CurrentSourceBlock.class, TWO_TERMINAL),
            new Kind(DiodeBlock.class, TWO_TERMINAL),
            new Kind(BehavioralVoltageSourceBlock.class, TWO_TERMINAL),
            new Kind(BehavioralCurrentSourceBlock.class, TWO_TERMINAL),
            new Kind(LoopProbeBlock.class, TWO_TERMINAL),
            new Kind(VSwitchBlock.class, TWO_TERMINAL),
            new Kind(VcvsBlock.class, TWO_TERMINAL),
            new Kind(VccsBlock.class, TWO_TERMINAL),
            new Kind(CccsBlock.class, TWO_TERMINAL),
            new Kind(CcvsBlock.class, TWO_TERMINAL),
            new Kind(TransformerBlock.class, TWO_TERMINAL),
            new Kind(TransmissionLineBlock.class, TWO_TERMINAL),
            new Kind(IcResistorBlock.class, TWO_TERMINAL),
            new Kind(IcCapacitorBlock.class, TWO_TERMINAL),
            new Kind(IcNmos4Block.class, TWO_TERMINAL),
            new Kind(IcPmos4Block.class, TWO_TERMINAL),
            new Kind(AmplifierBlock.class, AMPLIFIER),
            new Kind(DiscreteNmosBlock.class, 3),
            new Kind(DiscretePmosBlock.class, 3),
            new Kind(DiscreteNpnBlock.class, 3),
            new Kind(DiscretePnpBlock.class, 3),
            new Kind(SubcircuitBlock.class, VARIABLE));

    private static final double[] VALUES = {0, 1, 2.5, 1e-9, 4.7e3, 1e6, -3.3, 1e-3, 0.25};
    private static final double[] SLOTS = {0, 1, 0.5, 2, 1e-9, 5, 10, 0.15, 3.3};
    private static final double[] FREQS = {0, 1e3, 50, 2e-6};
    private static final String[] SOURCE_TYPES = {"DC", "AC", "SIN", "PULSE", "V", "I", ""};
    private static final String[] MODELS = {"", "", "Q2N3904", "Q2N3906", "1N4148", "IRF540", "IRF9540",
            "LM741", "BAT54", "noiseless", "nfet_01v8_lvt", "pfet_01v8", "res_xhigh_po_0p69", "MYCHIP"};
    private static final String[] EXPRS = {"", "", "", "Rload", "{2*Cval}", "V(1)*2", "I(V1)"};
    private static final String[] PDKS = {"none", "none", "sky130A"};
    private static final Boolean[] KINDS_OF_MODEL = {null, null, Boolean.TRUE, Boolean.FALSE};
    private static final int[] NUMBERS = {0, 0, 0, 1, 2, 5, 12};

    static Path vendorLib() {
        try {
            return Paths.get(TestCircuits.class.getResource("/libs/vendor.lib").toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Each block type in {@code variants} versions with values drawn from
     * fixed pools: numbers and expressions in every slot, blank and typed
     * model names, both model kinds, manual instance numbers and both PDKs.
     * The same seed always gives the same circuit.
     */
    static List<CircuitComponent> mixed(long seed, int variants) {
        Random r = new Random(seed);
        List<CircuitComponent> out = new ArrayList<>();
        int x = 0;
        for (int v = 0; v < variants; v++) {
            for (Kind k : KINDS) {
                Block block = TestBlocks.block(k.type());
                int[] pins = null;
                if (k.subcktPins() != TWO_TERMINAL) {
                    int n = k.subcktPins() == AMPLIFIER ? (r.nextBoolean() ? 5 : 7)
                            : k.subcktPins() == VARIABLE ? 2 + r.nextInt(5)
                            : k.subcktPins();
                    pins = new int[n];
                    for (int i = 0; i < n; i++) pins[i] = r.nextInt(9);
                }
                boolean threePin = r.nextInt(4) == 0;
                CircuitComponent c = new CircuitComponent(block, new BlockPos(x++, 64, v),
                        r.nextInt(9), r.nextInt(9),
                        threePin ? -1 : r.nextInt(9), threePin ? -1 : r.nextInt(9),
                        pick(r, VALUES), pick(r, SOURCE_TYPES), pick(r, FREQS),
                        k.type() == SubcircuitBlock.class ? "CHIP" + r.nextInt(3) : pick(r, MODELS),
                        pick(r, SLOTS), pick(r, SLOTS), pick(r, SLOTS), pick(r, SLOTS),
                        NUMBERS[r.nextInt(NUMBERS.length)], pins,
                        pick(r, EXPRS), pick(r, EXPRS), pick(r, EXPRS), pick(r, EXPRS), pick(r, EXPRS),
                        pick(r, SLOTS), pick(r, EXPRS));
                c.withPdkName(pick(r, PDKS)).withModelKind(KINDS_OF_MODEL[r.nextInt(KINDS_OF_MODEL.length)]);
                out.add(c);
            }
        }
        return out;
    }

    /**
     * A circuit someone would build: a supply and divider, an RC and an RL
     * branch, a diode, the generic BJT and op-amp (blank model names), a
     * library BJT, a pulse and a sine source, a switch and a VCVS.
     */
    static List<CircuitComponent> plain() {
        List<CircuitComponent> c = new ArrayList<>();
        int[] x = {0};
        java.util.function.Supplier<BlockPos> p = () -> new BlockPos(x[0]++, 64, 100);
        c.add(new CircuitComponent(TestBlocks.block(VoltageSourceBlock.class), p.get(), 1, 0, 12, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(ResistorBlock.class), p.get(), 1, 2, 10e3, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(ResistorBlock.class), p.get(), 2, 0, 4.7e3, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(CapacitorBlock.class), p.get(), 2, 0, 100e-9, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(InductorBlock.class), p.get(), 1, 3, 1e-3, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(ResistorBlock.class), p.get(), 3, 0, 50, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(DiodeBlock.class), p.get(), 2, 4, 0, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(ResistorBlock.class), p.get(), 4, 0, 1e3, "DC", 0));
        c.add(CircuitComponent.subcircuit(TestBlocks.block(DiscreteNpnBlock.class), p.get(), new int[]{5, 2, 0}, "", 0));
        c.add(new CircuitComponent(TestBlocks.block(ResistorBlock.class), p.get(), 1, 5, 2.2e3, "DC", 0));
        c.add(CircuitComponent.subcircuit(TestBlocks.block(DiscreteNpnBlock.class), p.get(), new int[]{6, 2, 0}, "Q2N3904", 0));
        c.add(new CircuitComponent(TestBlocks.block(ResistorBlock.class), p.get(), 1, 6, 3.3e3, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(VoltageSourceBlock.class), p.get(), 7, 0, 15, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(VoltageSourceBlock.class), p.get(), 0, 8, 15, "DC", 0));
        c.add(CircuitComponent.subcircuit(TestBlocks.block(AmplifierBlock.class), p.get(), new int[]{2, 9, 7, 8, 9}, "", 0));
        // pulse: value = V2, frequency = PER, w = V1, l = TR, mult = TF, nf = PW
        c.add(new CircuitComponent(TestBlocks.block(VoltageSourcePulseBlock.class), p.get(), 10, 0, -1, -1,
                5, "PULSE", 1e-3, "", 0, 1e-6, 2e-6, 5e-4, 0));
        c.add(new CircuitComponent(TestBlocks.block(ResistorBlock.class), p.get(), 10, 11, 1e3, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(CapacitorBlock.class), p.get(), 11, 0, 1e-6, "DC", 0));
        c.add(new CircuitComponent(TestBlocks.block(VoltageSourceSinBlock.class), p.get(), 12, 0, 1, "SIN", 1e3));
        c.add(new CircuitComponent(TestBlocks.block(VcvsBlock.class), p.get(), 13, 0, 12, 0, 2, "DC", 0,
                "", 1, 1, 1, 1));
        return c;
    }

    static List<ProbeInfo> probes() {
        return List.of(new ProbeInfo(2, "mid", "mid"), new ProbeInfo(9, "out", "out"),
                new ProbeInfo(11, "rc", "11"), new ProbeInfo(13, "e", "13", true));
    }

    static List<CurrentProbeInfo> currentProbes() {
        return List.of(new CurrentProbeInfo(3, 0, "Iload"));
    }

    static List<String> commands() {
        return List.of("save @q1[ic]", "let gain = v(out)/v(mid)", "meas tran vmax MAX v(rc)", "print gain");
    }

    static List<UserPlot> plots() {
        return List.of(new UserPlot("pgain", "v(out)/v(mid)", "Gain", "V/V"));
    }

    private static double pick(Random r, double[] pool) {
        return pool[r.nextInt(pool.length)];
    }

    private static String pick(Random r, String[] pool) {
        return pool[r.nextInt(pool.length)];
    }
}
