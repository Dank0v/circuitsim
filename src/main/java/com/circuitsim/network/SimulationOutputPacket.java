package com.circuitsim.network;

import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * The full ngspice output of a run, or a netlist, sent to the player for the
 * output viewer, where it can be scrolled and searched instead of read in
 * chat.
 *
 * <p>Not a packet of its own: long output is easily over Minecraft's 1 MiB
 * packet limit, so {@link #sendTo} sends it in pieces with
 * {@link ChunkedPayloadPacket} and the client reads it back with
 * {@link #read}.
 */
public class SimulationOutputPacket {

    private static final int TITLE_MAX = 256;
    private static final int LINE_MAX  = 32767;

    public final String       title;
    public final List<String> lines;

    public SimulationOutputPacket(String title, List<String> lines) {
        this.title = title;
        this.lines = lines;
    }

    /** Reads what {@link #write} wrote. */
    public static SimulationOutputPacket read(FriendlyByteBuf buf) {
        String title = buf.readUtf(TITLE_MAX);
        int n = buf.readVarInt();
        // Each line takes at least one byte: a count the buffer can't hold is corrupt.
        if (n < 0 || n > buf.readableBytes()) {
            throw new IllegalArgumentException(n + " output lines in " + buf.readableBytes() + " bytes");
        }
        List<String> lines = new ArrayList<>(n);
        for (int i = 0; i < n; i++) lines.add(buf.readUtf(LINE_MAX));
        return new SimulationOutputPacket(title, lines);
    }

    public void write(FriendlyByteBuf buf) {
        NetText.write(buf, title, TITLE_MAX);
        buf.writeVarInt(lines.size());
        for (String l : lines) NetText.write(buf, l, LINE_MAX);
    }

    /**
     * Sends this output to {@code player} in pieces.
     *
     * @return false when it is too big to send; the player has been told why
     */
    public boolean sendTo(ServerPlayer player) {
        int size = ChunkedPayloadPacket.send(player, ChunkedPayloadPacket.Kind.OUTPUT, this::write);
        if (size <= ChunkedPayloadPacket.MAX_TOTAL_BYTES) return true;
        player.displayClientMessage(Component.literal(
                "[CircuitSim] This output is too long to show (" + ChunkedPayloadPacket.megabytes(size)
                        + ", the limit is " + ChunkedPayloadPacket.megabytes(ChunkedPayloadPacket.MAX_TOTAL_BYTES)
                        + ").").withStyle(ChatFormatting.RED), false);
        return false;
    }
}
