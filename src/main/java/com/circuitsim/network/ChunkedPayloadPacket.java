package com.circuitsim.network;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * PLAY_TO_CLIENT: one piece of a payload too big for a single packet.
 *
 * <p>Minecraft refuses a custom packet over 1 MiB, and a long transient with
 * several probes is easily more (100,000 points × 5 probes of doubles is
 * 4 MB). {@link #send} serializes the payload once, cuts it into
 * {@link #CHUNK_BYTES} pieces and sends them in order; the client
 * ({@code ClientPacketHandlers}) joins the pieces of each transfer and opens
 * the screen once the last one arrives.
 */
public final class ChunkedPayloadPacket {

    /** What the joined bytes hold, which decides how the client reads them. */
    public enum Kind { GRAPH, OUTPUT }

    /** Size of one piece: half the 1 MiB packet limit, leaving room for the header. */
    public static final int CHUNK_BYTES = 512 * 1024;
    /** Largest payload sent at all; a bigger one is refused on the server. */
    public static final int MAX_TOTAL_BYTES = 64 * 1024 * 1024;
    public static final int MAX_CHUNKS = MAX_TOTAL_BYTES / CHUNK_BYTES;

    private static final AtomicInteger NEXT_TRANSFER = new AtomicInteger();

    public final Kind   kind;
    public final int    transferId;
    public final int    index;
    public final int    count;
    public final byte[] data;

    public ChunkedPayloadPacket(Kind kind, int transferId, int index, int count, byte[] data) {
        this.kind       = kind;
        this.transferId = transferId;
        this.index      = index;
        this.count      = count;
        this.data       = data;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(kind);
        buf.writeVarInt(transferId);
        buf.writeVarInt(index);
        buf.writeVarInt(count);
        buf.writeByteArray(data);
    }

    public static ChunkedPayloadPacket decode(FriendlyByteBuf buf) {
        Kind kind  = buf.readEnum(Kind.class);
        int id     = buf.readVarInt();
        int index  = buf.readVarInt();
        int count  = buf.readVarInt();
        byte[] data = buf.readByteArray(CHUNK_BYTES);
        return new ChunkedPayloadPacket(kind, id, index, count, data);
    }

    /**
     * Serializes a payload with {@code writer} and sends it to {@code player}
     * in pieces.
     *
     * @return the payload's size in bytes; when it is over
     *         {@link #MAX_TOTAL_BYTES} nothing is sent
     */
    public static int send(ServerPlayer player, Kind kind, Consumer<FriendlyByteBuf> writer) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            writer.accept(buf);
            int total = buf.readableBytes();
            if (total > MAX_TOTAL_BYTES) return total;
            for (ChunkedPayloadPacket piece : pieces(kind, buf)) ModMessages.sendToPlayer(player, piece);
            return total;
        } finally {
            buf.release();
        }
    }

    /** Cuts the readable bytes of {@code payload} into the packets of one transfer. */
    public static List<ChunkedPayloadPacket> pieces(Kind kind, FriendlyByteBuf payload) {
        int total = payload.readableBytes();
        int count = Math.max(1, (total + CHUNK_BYTES - 1) / CHUNK_BYTES);
        int id = NEXT_TRANSFER.incrementAndGet();
        List<ChunkedPayloadPacket> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            byte[] part = new byte[Math.min(CHUNK_BYTES, total - i * CHUNK_BYTES)];
            payload.readBytes(part);
            out.add(new ChunkedPayloadPacket(kind, id, i, count, part));
        }
        return out;
    }

    /**
     * Joins the pieces of transfers on the receiving side. Pieces of one
     * transfer arrive in order on one connection, but transfers may overlap;
     * a few unfinished ones are kept, the oldest dropped first.
     */
    public static final class Assembler {
        private static final int MAX_PENDING = 4;

        private final Map<Integer, Partial> pending = new LinkedHashMap<>();

        private static final class Partial {
            final Kind kind;
            final byte[][] parts;
            int received;
            long bytes;

            Partial(Kind kind, int count) {
                this.kind = kind;
                this.parts = new byte[count][];
            }
        }

        /** A finished transfer: its kind, and a buffer over the joined bytes (release it after reading). */
        public record Complete(Kind kind, FriendlyByteBuf payload) {}

        /**
         * Adds a piece.
         *
         * @return the finished transfer when this was its last piece, else null
         *         (also for a piece that doesn't fit its transfer, which is dropped)
         */
        public Complete add(ChunkedPayloadPacket msg) {
            if (msg.count < 1 || msg.count > MAX_CHUNKS || msg.index < 0 || msg.index >= msg.count) return null;
            Partial p = pending.get(msg.transferId);
            if (p == null) {
                Iterator<Integer> oldest = pending.keySet().iterator();
                while (pending.size() >= MAX_PENDING && oldest.hasNext()) {
                    oldest.next();
                    oldest.remove();
                }
                p = new Partial(msg.kind, msg.count);
                pending.put(msg.transferId, p);
            }
            if (p.kind != msg.kind || p.parts.length != msg.count || p.parts[msg.index] != null) {
                pending.remove(msg.transferId);
                return null;
            }
            p.parts[msg.index] = msg.data;
            p.received++;
            p.bytes += msg.data.length;
            if (p.bytes > MAX_TOTAL_BYTES) {
                pending.remove(msg.transferId);
                return null;
            }
            if (p.received < p.parts.length) return null;
            pending.remove(msg.transferId);
            return new Complete(p.kind, new FriendlyByteBuf(Unpooled.wrappedBuffer(p.parts)));
        }

        public void clear() {
            pending.clear();
        }

        public int pendingTransfers() {
            return pending.size();
        }
    }

    /** Megabytes, one decimal, for messages about a refused payload. */
    public static String megabytes(int bytes) {
        return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
