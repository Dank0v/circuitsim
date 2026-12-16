package com.circuitsim.client;

import com.circuitsim.CircuitSimMod;
import com.circuitsim.network.ChunkedPayloadPacket;
import com.circuitsim.network.GraphDataPacket;
import com.circuitsim.network.MeasSignalsPacket;
import com.circuitsim.network.MeasTestResultPacket;
import com.circuitsim.network.OperatingPointPacket;
import com.circuitsim.network.SimulationOutputPacket;
import com.circuitsim.screen.GraphScreen;
import com.circuitsim.screen.MeasBuilderScreen;
import com.circuitsim.screen.SimulateEditScreen;
import com.circuitsim.screen.SimulationOutputScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * What the client does with the mod's client-bound packets. The packets
 * themselves are plain data, loaded on both sides; everything that touches
 * screens or the game client lives here, so a dedicated server never loads
 * it. {@code ModMessages} calls in only from client-bound handlers, which a
 * server never runs.
 */
@Mod.EventBusSubscriber(modid = CircuitSimMod.MODID, value = Dist.CLIENT)
public final class ClientPacketHandlers {
    private ClientPacketHandlers() {}

    /** Joins the pieces of graphs and output text; used on the client thread only. */
    private static final ChunkedPayloadPacket.Assembler ASSEMBLER = new ChunkedPayloadPacket.Assembler();

    /** One piece of a chunked payload. Runs on the client thread. */
    public static void chunk(ChunkedPayloadPacket msg) {
        ChunkedPayloadPacket.Assembler.Complete done = ASSEMBLER.add(msg);
        if (done == null) return;
        try {
            switch (done.kind()) {
                case GRAPH  -> openGraph(GraphDataPacket.read(done.payload()));
                case OUTPUT -> openOutput(SimulationOutputPacket.read(done.payload()));
            }
        } catch (RuntimeException e) {
            CircuitSimMod.LOGGER.error("CircuitSim: couldn't read the {} sent by the server", done.kind(), e);
        } finally {
            done.payload().release();
        }
    }

    private static void openGraph(GraphDataPacket g) {
        Minecraft.getInstance().setScreen(new GraphScreen(g.sweepComponentName, g.sweepUnit,
                g.isLogFrequency, g.defaultLogY, g.fftSessionId,
                g.sweepValues, g.probeNames, g.probeData, g.probeUnits, g.initialIndex));
    }

    private static void openOutput(SimulationOutputPacket out) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        // The netlist view opens on top of the still-open simulate dialog;
        // hand it over as the parent so closing the viewer returns there.
        Screen parent = mc.screen instanceof SimulateEditScreen ? mc.screen : null;
        mc.setScreen(new SimulationOutputScreen(out.title, out.lines, parent));
    }

    public static void operatingPoint(OperatingPointPacket msg) {
        ClientOpData.setData(msg.frames());
    }

    public static void measSignals(MeasSignalsPacket msg) {
        MeasBuilderScreen.onSignals(msg);
    }

    public static void measTestResult(MeasTestResultPacket msg) {
        MeasBuilderScreen.onTestResult(msg.lines);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ASSEMBLER.clear();
    }
}
