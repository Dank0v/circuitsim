package com.circuitsim.network;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Checks every server-bound packet makes before it touches a block. A packet
 * names a block position, and a modified client can name any position: without
 * these checks a player could rewrite (or, with the subcircuit converter,
 * delete) circuits anywhere in a loaded world, inside spawn protection or in
 * adventure mode.
 */
public final class PacketGuard {
    private PacketGuard() {}

    /**
     * How far a player may be from the block, in blocks. The mod's screens
     * stay open while the player walks around, so this is well past normal
     * reach; it stops edits from across the world, not from the next room.
     */
    private static final double MAX_DISTANCE = 16.0;

    /**
     * May {@code player} use the block at {@code pos}: run its simulation, ask
     * for its signals? Its chunk is loaded, the player is near it, not a
     * spectator, and allowed to interact there (spawn protection, world border).
     */
    public static boolean mayUse(ServerPlayer player, BlockPos pos) {
        if (player == null || pos == null) return false;
        Level level = player.level();
        if (!level.isLoaded(pos)) return false;
        if (player.isSpectator()) return false;
        double reach = Math.max(MAX_DISTANCE, player.getBlockReach() + 8.0);
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > reach * reach) return false;
        return level.mayInteract(player, pos);
    }

    /**
     * May {@code player} change the block at {@code pos}? As {@link #mayUse},
     * and the player may build (not in adventure mode), as for editing a sign.
     */
    public static boolean mayEdit(ServerPlayer player, BlockPos pos) {
        return mayUse(player, pos) && player.mayBuild();
    }

    /**
     * Does {@code player} get every ngspice feature and any library file
     * ({@code security.fullAccess})? Everyone else gets {@link
     * com.circuitsim.simulation.DeckPolicy the safe subset}.
     */
    public static boolean hasFullAccess(ServerPlayer player) {
        net.minecraft.server.MinecraftServer server = player.getServer();
        boolean host = server != null && !server.isDedicatedServer()
                && server.isSingleplayerOwner(player.getGameProfile());
        return switch (com.circuitsim.CircuitSimConfig.fullAccess()) {
            case "everyone" -> true;
            case "nobody"   -> false;
            case "ops"      -> host || player.hasPermissions(4);
            default         -> host;
        };
    }
}
