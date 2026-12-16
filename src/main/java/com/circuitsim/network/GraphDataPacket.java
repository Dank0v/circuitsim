package com.circuitsim.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * The full set of probe series for one simulation session, sent to the
 * client so the graph screen can let the player flip between plots (and
 * stack two at once) without round-tripping to the server for each change.
 *
 * <p>Not a packet of its own: a long run is easily over Minecraft's 1 MiB
 * packet limit, so {@link #sendTo} sends it in pieces with
 * {@link ChunkedPayloadPacket} and the client reads it back with
 * {@link #read}.
 *
 * <p>The X axis ({@code sweepValues}) is shared by every series — that's why
 * it's sent once. Each probe contributes its own Y-value list plus an
 * optional unit override (used by {@code plot NAME = EXPR} directives for
 * dB/phase/ratio plots).
 */
public class GraphDataPacket {

    public final String sweepComponentName;
    public final String sweepUnit;
    public final boolean isLogFrequency;
    /** When true the GraphScreen opens with the log-Y toggle already on. */
    public final boolean defaultLogY;
    /**
     * Session id of the companion FFT result set (ngspice-computed spectra of
     * this transient run's probed signals), or -1 when none. Drives the FFT
     * button on the GraphScreen.
     */
    public final int fftSessionId;
    public final List<Double> sweepValues;
    public final List<String> probeNames;
    public final List<List<Double>> probeData;
    public final List<String> probeUnits;
    /** Index into {@code probeNames} of the probe to preselect in slot 1. */
    public final int initialIndex;

    public GraphDataPacket(String sweepComponentName, String sweepUnit, boolean isLogFrequency,
                           boolean defaultLogY, int fftSessionId,
                           List<Double> sweepValues,
                           List<String> probeNames, List<List<Double>> probeData,
                           List<String> probeUnits, int initialIndex) {
        this.sweepComponentName = sweepComponentName;
        this.sweepUnit          = sweepUnit;
        this.isLogFrequency     = isLogFrequency;
        this.defaultLogY        = defaultLogY;
        this.fftSessionId       = fftSessionId;
        this.sweepValues        = sweepValues;
        this.probeNames         = probeNames;
        this.probeData          = probeData;
        this.probeUnits         = probeUnits;
        this.initialIndex       = initialIndex;
    }

    /** Reads what {@link #write} wrote. */
    public static GraphDataPacket read(FriendlyByteBuf buf) {
        String sweepComponentName = buf.readUtf(256);
        String sweepUnit          = buf.readUtf(64);
        boolean isLogFrequency    = buf.readBoolean();
        boolean defaultLogY       = buf.readBoolean();
        int fftSessionId          = buf.readInt();

        List<Double> sweepValues = readSeries(buf);
        int nProbes = buf.readVarInt();
        List<String> probeNames = new ArrayList<>(Math.min(nProbes, 1024));
        List<List<Double>> probeData = new ArrayList<>(Math.min(nProbes, 1024));
        List<String> probeUnits = new ArrayList<>(Math.min(nProbes, 1024));
        for (int i = 0; i < nProbes; i++) {
            probeNames.add(buf.readUtf(1024));
            probeUnits.add(buf.readUtf(64));
            probeData.add(readSeries(buf));
        }
        int initialIndex = buf.readVarInt();
        return new GraphDataPacket(sweepComponentName, sweepUnit, isLogFrequency, defaultLogY,
                fftSessionId, sweepValues, probeNames, probeData, probeUnits, initialIndex);
    }

    public void write(FriendlyByteBuf buf) {
        NetText.write(buf, sweepComponentName, 256);
        NetText.write(buf, sweepUnit, 64);
        buf.writeBoolean(isLogFrequency);
        buf.writeBoolean(defaultLogY);
        buf.writeInt(fftSessionId);

        writeSeries(buf, sweepValues);
        buf.writeVarInt(probeNames.size());
        for (int i = 0; i < probeNames.size(); i++) {
            NetText.write(buf, probeNames.get(i), 1024);
            NetText.write(buf, i < probeUnits.size() ? probeUnits.get(i) : "", 64);
            writeSeries(buf, i < probeData.size() ? probeData.get(i) : List.of());
        }
        buf.writeVarInt(initialIndex);
    }

    private static void writeSeries(FriendlyByteBuf buf, List<Double> series) {
        if (series == null) series = List.of();
        buf.writeVarInt(series.size());
        for (Double v : series) buf.writeDouble(v == null ? Double.NaN : v);
    }

    private static List<Double> readSeries(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        // Each value is 8 bytes: a count the buffer can't hold is corrupt.
        if (n < 0 || n > buf.readableBytes() / 8) {
            throw new IllegalArgumentException("graph series of " + n + " values in "
                    + buf.readableBytes() + " bytes");
        }
        List<Double> series = new ArrayList<>(n);
        for (int i = 0; i < n; i++) series.add(buf.readDouble());
        return series;
    }

    /**
     * Sends this graph to {@code player} in pieces.
     *
     * @return false when it is too big to send ({@link ChunkedPayloadPacket#MAX_TOTAL_BYTES});
     *         the player has been told why
     */
    public boolean sendTo(ServerPlayer player) {
        int size = ChunkedPayloadPacket.send(player, ChunkedPayloadPacket.Kind.GRAPH, this::write);
        if (size <= ChunkedPayloadPacket.MAX_TOTAL_BYTES) return true;
        player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "[CircuitSim] This graph is too big to show (" + ChunkedPayloadPacket.megabytes(size)
                        + ", the limit is " + ChunkedPayloadPacket.megabytes(ChunkedPayloadPacket.MAX_TOTAL_BYTES)
                        + "). Use fewer points (a larger step) or fewer probes.")
                .withStyle(net.minecraft.ChatFormatting.RED), false);
        return false;
    }
}
