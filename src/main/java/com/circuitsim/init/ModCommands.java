package com.circuitsim.init;

import com.circuitsim.CircuitSimMod;
import com.circuitsim.network.GraphDataPacket;
import com.circuitsim.network.SimulationOutputPacket;
import com.circuitsim.simulation.ParametricResultCache;
import com.circuitsim.simulation.SimulationRun;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = CircuitSimMod.MODID)
public class ModCommands {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("circuitsim")
                .then(Commands.literal("cancel")
                    .executes(ctx -> {
                        ServerPlayer player;
                        try { player = ctx.getSource().getPlayerOrException(); }
                        catch (Exception e) { return 0; }
                        SimulationRun run = SimulationRun.active(player.getUUID());
                        if (run == null || !run.cancel()) {
                            player.displayClientMessage(Component.literal(
                                    "[CircuitSim] No simulation of yours is running.")
                                    .withStyle(net.minecraft.ChatFormatting.GRAY), false);
                            return 0;
                        }
                        player.displayClientMessage(Component.literal("[CircuitSim] Cancelling...")
                                .withStyle(net.minecraft.ChatFormatting.YELLOW), false);
                        return 1;
                    })
                )
                .then(Commands.literal("output")
                    .then(Commands.argument("sessionId", IntegerArgumentType.integer(0))
                        .executes(ctx -> {
                            int sessionId = IntegerArgumentType.getInteger(ctx, "sessionId");
                            ServerPlayer player;
                            try { player = ctx.getSource().getPlayerOrException(); }
                            catch (Exception e) { return 0; }
                            ParametricResultCache.ResultSet rs = session(player, sessionId);
                            if (rs == null) return 0;
                            if (rs.outputLines == null || rs.outputLines.isEmpty()) {
                                player.displayClientMessage(
                                    Component.literal(
                                        "[CircuitSim] No output text stored for this session.")
                                            .withStyle(net.minecraft.ChatFormatting.GRAY),
                                    false);
                                return 0;
                            }
                            boolean sent = new SimulationOutputPacket(
                                    rs.outputTitle == null || rs.outputTitle.isEmpty()
                                            ? "CircuitSim Output"
                                            : rs.outputTitle,
                                    rs.outputLines).sendTo(player);
                            return sent ? 1 : 0;
                        })
                    )
                )
                .then(Commands.literal("graph")
                    .then(Commands.argument("sessionId", IntegerArgumentType.integer(0))
                        .then(Commands.argument("probeIndex", IntegerArgumentType.integer(0))
                            .executes(ctx -> {
                                int sessionId  = IntegerArgumentType.getInteger(ctx, "sessionId");
                                int probeIndex = IntegerArgumentType.getInteger(ctx, "probeIndex");

                                ServerPlayer player;
                                try { player = ctx.getSource().getPlayerOrException(); }
                                catch (Exception e) { return 0; }

                                ParametricResultCache.ResultSet rs = session(player, sessionId);
                                if (rs == null) return 0;

                                List<String> names = rs.getAllProbeNames();
                                if (probeIndex < 0 || probeIndex >= names.size()) {
                                    player.displayClientMessage(
                                        Component.literal("[CircuitSim] Invalid probe index.")
                                                .withStyle(net.minecraft.ChatFormatting.RED),
                                        false);
                                    return 0;
                                }

                                // Pack every probe in the session so the new
                                // GraphScreen can let the player toggle Top /
                                // Bottom plots client-side without another
                                // round trip. probeIndex picks the initial
                                // slot-1 selection so chat-link click still
                                // opens the same plot the player asked for.
                                List<java.util.List<Double>> allData = new java.util.ArrayList<>(names.size());
                                List<String>                  allUnits = new java.util.ArrayList<>(names.size());
                                for (String n : names) {
                                    allData.add(rs.getValues(n));
                                    allUnits.add(rs.getUnit(n));
                                }
                                boolean sent = new GraphDataPacket(
                                        rs.sweepComponentName,
                                        rs.sweepUnit,
                                        rs.isLogFrequency,
                                        rs.defaultLogY,
                                        rs.fftSessionId,
                                        rs.sweepValues,
                                        names,
                                        allData,
                                        allUnits,
                                        probeIndex).sendTo(player);
                                return sent ? 1 : 0;
                            })
                        )
                    )
                )
        );
    }

    /**
     * The stored result {@code sessionId} if {@code player} may open it: it is
     * theirs, it was made outside a player's run, or they are an operator.
     * Otherwise tells the player why and returns null.
     */
    private static ParametricResultCache.ResultSet session(ServerPlayer player, int sessionId) {
        ParametricResultCache.ResultSet rs = ParametricResultCache.get(sessionId);
        String problem = null;
        if (rs == null) {
            problem = "[CircuitSim] Session expired — run the simulation again.";
        } else if (rs.owner != null && !rs.owner.equals(player.getUUID()) && !player.hasPermissions(2)) {
            problem = "[CircuitSim] That result belongs to another player.";
        }
        if (problem == null) return rs;
        player.displayClientMessage(Component.literal(problem)
                .withStyle(net.minecraft.ChatFormatting.RED), false);
        return null;
    }
}
