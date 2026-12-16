package com.circuitsim.client;

import com.circuitsim.screen.AmplifierEditScreen;
import com.circuitsim.screen.CommandsEditScreen;
import com.circuitsim.screen.ControlledSourceEditScreen;
import com.circuitsim.screen.DiscreteNmosEditScreen;
import com.circuitsim.screen.DiscreteNpnEditScreen;
import com.circuitsim.screen.DiscretePmosEditScreen;
import com.circuitsim.screen.DiscretePnpEditScreen;
import com.circuitsim.screen.ParametricEditScreen;
import com.circuitsim.screen.SimulateEditScreen;
import com.circuitsim.screen.SubcircuitConverterScreen;
import com.circuitsim.screen.TransformerEditScreen;
import com.circuitsim.screen.TransmissionLineEditScreen;
import com.circuitsim.screen.VSwitchEditScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;

/**
 * Opens the mod's screens for blocks. Only code that already runs on the
 * client calls these, and only with common types (positions, strings), so a
 * dedicated server, which has no screen classes, never loads this class.
 * Opening a screen directly in a block ({@code Minecraft.getInstance()
 * .setScreen(new XScreen(pos))}) makes the server fail to load the block.
 */
public final class ClientHooks {
    private ClientHooks() {}

    private static void open(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }

    public static void openSimulateScreen(BlockPos pos)          { open(new SimulateEditScreen(pos)); }
    public static void openCommandsScreen(BlockPos pos)          { open(new CommandsEditScreen(pos)); }
    public static void openParametricScreen(BlockPos pos)        { open(new ParametricEditScreen(pos)); }
    public static void openAmplifierScreen(BlockPos anchor)      { open(new AmplifierEditScreen(anchor)); }
    public static void openVSwitchScreen(BlockPos pos)           { open(new VSwitchEditScreen(pos)); }
    public static void openTransformerScreen(BlockPos anchor)    { open(new TransformerEditScreen(anchor)); }
    public static void openTransmissionLineScreen(BlockPos anchor) { open(new TransmissionLineEditScreen(anchor)); }
    public static void openDiscreteNpnScreen(BlockPos pos)       { open(new DiscreteNpnEditScreen(pos)); }
    public static void openDiscretePnpScreen(BlockPos pos)       { open(new DiscretePnpEditScreen(pos)); }
    public static void openDiscreteNmosScreen(BlockPos pos)      { open(new DiscreteNmosEditScreen(pos)); }
    public static void openDiscretePmosScreen(BlockPos pos)      { open(new DiscretePmosEditScreen(pos)); }
    public static void openSubcircuitConverterScreen(BlockPos pos) { open(new SubcircuitConverterScreen(pos)); }

    public static void openControlledSourceScreen(BlockPos anchor, String title, String valueLabel) {
        open(new ControlledSourceEditScreen(anchor, title, valueLabel));
    }

    /** Remembers the component block the player last right-clicked (see {@link ClientSetup}). */
    public static void setLastInteractedPos(BlockPos pos) {
        ClientSetup.setLastInteractedPos(pos);
    }
}
