package com.circuitsim.simulation;

import com.circuitsim.block.AmplifierBlock;
import com.circuitsim.block.DiscreteNmosBlock;
import com.circuitsim.block.DiscreteNpnBlock;
import com.circuitsim.block.DiscretePmosBlock;
import com.circuitsim.block.DiscretePnpBlock;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Generic device models built into the mod, so transistors and amplifiers
 * simulate without any model library. A discrete NPN / PNP / NMOS / PMOS or an
 * Amplifier whose model name is left blank is emitted with one of these names,
 * and {@link #inject} adds the definitions a netlist references.
 *
 * <p>They are round-number textbook parts, not copies of a vendor model:
 * <ul>
 *   <li>BJTs: Gummel-Poon, β ≈ 195 (NPN) / 157 (PNP) at about 2 mA,
 *       V<sub>BE</sub> ≈ 0.67 V there, Early voltage 100 V / 60 V,
 *       small-signal capacitances.</li>
 *   <li>MOSFETs: ngspice VDMOS (three pins, body diode built in), threshold
 *       ±2 V, K<sub>P</sub> = 0.2 A/V², 60 V. The pair is symmetric, so a CMOS
 *       inverter built from them switches at exactly V<sub>DD</sub>/2.</li>
 *   <li>Op-amp: one pole, 100 dB open-loop gain, 1 MHz gain-bandwidth,
 *       1 V/µs slew rate, 10 MΩ input, 50 Ω output. The output range follows
 *       the supply pins (split or single supply) and reaches to within a few
 *       percent of them. The supply pins draw a quiescent current only (supply
 *       span / 100 kΩ); load current is not taken from them.</li>
 * </ul>
 * The values were checked in ngspice 47: gain-of-10 stage 4.9995 V for 0.5 V
 * in, unity gain at 1.000 MHz on ±15 V and on a single 5 V supply, slew
 * 0.97 V/µs, clipping at ±14.6 V on ±15 V.
 */
public final class BuiltinModels {

    private BuiltinModels() {}

    public static final String NPN    = "CS_GENERIC_NPN";
    public static final String PNP    = "CS_GENERIC_PNP";
    public static final String NMOS   = "CS_GENERIC_NMOS";
    public static final String PMOS   = "CS_GENERIC_PMOS";
    /** Pins: inp inn vcc vee out (the Amplifier's order). */
    public static final String OPAMP  = "CS_GENERIC_OPAMP";
    /** Pins: inp inn vcc vee out off1 off2 (Amplifier with offset pins). */
    public static final String OPAMP7 = "CS_GENERIC_OPAMP7";

    /** One definition; {@code requires} names another built-in it instantiates. */
    private record Def(String name, String text, String requires) {
        Pattern use() {
            return Pattern.compile("(?<![A-Z0-9_])" + name + "(?![A-Z0-9_])");
        }
        Pattern defined() {
            return Pattern.compile("(?m)^[ \\t]*\\.(?:MODEL|SUBCKT)[ \\t]+" + name + "(?![A-Z0-9_])");
        }
    }

    // OPAMP comes before OPAMP7, which instantiates it. ngspice would accept
    // either order; this one reads better in View Netlist.
    private static final List<Def> DEFS = List.of(
        new Def(NPN,
            ".model CS_GENERIC_NPN NPN(IS=1e-14 BF=200 VAF=100 IKF=0.1 ISE=1e-14 NE=1.5"
            + " BR=3 VAR=20 RB=10 RE=0.2 RC=1 CJE=8p VJE=0.75 MJE=0.33 CJC=4p VJC=0.75"
            + " MJC=0.33 TF=0.4n TR=50n XTB=1.5)\n", null),
        new Def(PNP,
            ".model CS_GENERIC_PNP PNP(IS=1e-14 BF=150 VAF=60 IKF=0.1 ISE=1e-14 NE=1.5"
            + " BR=3 VAR=20 RB=10 RE=0.2 RC=1 CJE=10p VJE=0.75 MJE=0.33 CJC=6p VJC=0.75"
            + " MJC=0.33 TF=0.6n TR=50n XTB=1.5)\n", null),
        new Def(NMOS,
            ".model CS_GENERIC_NMOS VDMOS(VTO=2 KP=0.2 LAMBDA=0.01 RD=0.5 RS=0.5 RG=10"
            + " CGS=40p CGDMAX=20p CGDMIN=2p A=1 IS=1e-14 CJO=20p RB=0.5 TT=20n BV=60)\n", null),
        new Def(PMOS,
            ".model CS_GENERIC_PMOS VDMOS(pchan VTO=-2 KP=0.2 LAMBDA=0.01 RD=0.5 RS=0.5 RG=10"
            + " CGS=40p CGDMAX=20p CGDMIN=2p A=1 IS=1e-14 CJO=20p RB=0.5 TT=20n BV=60)\n", null),
        // Input stage: a transconductor into Rx || Cx (A0 = 1e5, pole 10 Hz).
        // Its current is scaled by the half supply span hs, and the output is
        // mid + hs*tanh(v(x)), so gain and bandwidth don't depend on the
        // supplies. tanh() on the input caps the current: slew = 1 V/us for any
        // supply. The diodes clamp x near +-2.3 so the stage leaves
        // saturation within microseconds instead of discharging Cx from
        // hundreds of volts.
        new Def(OPAMP,
            ".subckt CS_GENERIC_OPAMP inp inn vcc vee out\n"
            + "Rin inp inn 10Meg\n"
            + "Rq vcc vee 100k\n"
            + "Bgm 0 x I=(1.5915e-4/max(0.5*(v(vcc)-v(vee)),0.05))*tanh(6.2832*(v(inp)-v(inn)))\n"
            + "Rx x 0 100Meg\n"
            + "Cx x 0 159.15p\n"
            + "Dhi x hi cs_dclamp\n"
            + "Vhi hi 0 1.7\n"
            + "Dlo lo x cs_dclamp\n"
            + "Vlo lo 0 -1.7\n"
            + "Bout o 0 V=0.5*(v(vcc)+v(vee))+max(0.5*(v(vcc)-v(vee)),0.05)*tanh(v(x))\n"
            + "Rout o out 50\n"
            + ".model cs_dclamp D(IS=1e-15)\n"
            + ".ends CS_GENERIC_OPAMP\n", null),
        // Offset-null pins do nothing in the generic part; the 1G resistors
        // only keep them from floating when nothing is wired to them.
        new Def(OPAMP7,
            ".subckt CS_GENERIC_OPAMP7 inp inn vcc vee out off1 off2\n"
            + "X1 inp inn vcc vee out CS_GENERIC_OPAMP\n"
            + "Roff1 off1 vcc 1G\n"
            + "Roff2 off2 vcc 1G\n"
            + ".ends CS_GENERIC_OPAMP7\n", OPAMP)
    );

    private static final Pattern CONTROL_LINE = Pattern.compile("(?im)^[ \\t]*\\.control\\b");
    private static final Pattern END_LINE     = Pattern.compile("(?im)^[ \\t]*\\.end[ \\t]*$");

    /**
     * The generic model for a component whose model name is blank, or
     * {@code null} when its block has none (diodes use their own built-in
     * {@code DMOD}; IC devices need their PDK).
     */
    public static String genericFor(NetlistBuilder.CircuitComponent comp) {
        if (comp.block instanceof DiscreteNpnBlock)  return NPN;
        if (comp.block instanceof DiscretePnpBlock)  return PNP;
        if (comp.block instanceof DiscreteNmosBlock) return NMOS;
        if (comp.block instanceof DiscretePmosBlock) return PMOS;
        if (comp.block instanceof AmplifierBlock && comp.subcircuitNodes != null) {
            if (comp.subcircuitNodes.length == 5) return OPAMP;
            if (comp.subcircuitNodes.length == 7) return OPAMP7;
        }
        return null;
    }

    /**
     * The model name a subcircuit-style component is emitted with: the one the
     * player typed, else its generic model, else {@code UNDEFINED_MODEL} (which
     * makes ngspice report the missing model by name).
     */
    public static String modelNameFor(NetlistBuilder.CircuitComponent comp) {
        if (comp.modelName != null && !comp.modelName.isBlank()) return comp.modelName;
        String generic = genericFor(comp);
        return generic != null ? generic : "UNDEFINED_MODEL";
    }

    /**
     * {@link NetlistBuilder.CircuitComponent#modelIsSubckt} as emission must
     * read it: the generic transistors are {@code .model} cards, so they are
     * native devices ({@code Q}/{@code M}) whatever the library scan said.
     */
    public static Boolean effectiveModelKind(NetlistBuilder.CircuitComponent comp) {
        String name = modelNameFor(comp).trim().toUpperCase(Locale.ROOT);
        if (name.equals(NPN) || name.equals(PNP) || name.equals(NMOS) || name.equals(PMOS)) {
            return Boolean.FALSE;
        }
        return comp.modelIsSubckt;
    }

    /**
     * Adds the definition of every built-in model the netlist uses and doesn't
     * define yet, just before its {@code .control} block (or its {@code .end}
     * line). Idempotent: running it again changes nothing.
     */
    public static String inject(String netlist) {
        if (netlist == null) return null;
        String upper = netlist.toUpperCase(Locale.ROOT);
        if (!upper.contains("CS_GENERIC_")) return netlist;

        boolean[] need = new boolean[DEFS.size()];
        for (int i = 0; i < DEFS.size(); i++) {
            need[i] = DEFS.get(i).use().matcher(upper).find();
        }
        for (int i = 0; i < DEFS.size(); i++) {
            String req = DEFS.get(i).requires();
            if (need[i] && req != null) {
                for (int j = 0; j < DEFS.size(); j++) {
                    if (DEFS.get(j).name().equals(req)) need[j] = true;
                }
            }
        }
        StringBuilder block = new StringBuilder();
        for (int i = 0; i < DEFS.size(); i++) {
            Def d = DEFS.get(i);
            if (need[i] && !d.defined().matcher(upper).find()) block.append(d.text());
        }
        if (block.length() == 0) return netlist;
        block.insert(0, "* CircuitSim built-in generic models (model name left blank)\n");

        int at = -1;
        var control = CONTROL_LINE.matcher(netlist);
        if (control.find()) {
            at = control.start();
        } else {
            var end = END_LINE.matcher(netlist);
            while (end.find()) at = end.start();
        }
        if (at < 0) {
            String sep = netlist.isEmpty() || netlist.endsWith("\n") ? "" : "\n";
            return netlist + sep + block;
        }
        return netlist.substring(0, at) + block + netlist.substring(at);
    }
}
