package com.circuitsim.network;

import com.circuitsim.testutil.TestBlocks;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Graphs and output text bigger than Minecraft's 1 MiB packet limit, sent in pieces. */
class ChunkedPayloadTest {

    /** Minecraft refuses a custom payload bigger than this. */
    private static final int PACKET_LIMIT = 1_048_576;

    @BeforeAll
    static void bootstrap() {
        TestBlocks.bootstrap();
    }

    private static GraphDataPacket bigGraph(int points, int probes) {
        List<Double> x = new ArrayList<>(points);
        for (int i = 0; i < points; i++) x.add(i * 1e-9);
        List<String> names = new ArrayList<>();
        List<List<Double>> data = new ArrayList<>();
        List<String> units = new ArrayList<>();
        for (int p = 0; p < probes; p++) {
            names.add("v(node" + p + ")");
            units.add(p % 2 == 0 ? "V" : "A");
            List<Double> y = new ArrayList<>(points);
            for (int i = 0; i < points; i++) y.add(Math.sin(i * 0.001 * (p + 1)));
            data.add(y);
        }
        return new GraphDataPacket("time", "s", false, true, 7, x, names, data, units, 2);
    }

    /** Sends {@code pieces} through encode/decode as the network would, checking each fits a packet. */
    private static List<ChunkedPayloadPacket> overTheWire(List<ChunkedPayloadPacket> pieces) {
        List<ChunkedPayloadPacket> received = new ArrayList<>();
        for (ChunkedPayloadPacket piece : pieces) {
            FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());
            piece.encode(wire);
            assertTrue(wire.readableBytes() < PACKET_LIMIT, wire.readableBytes() + " bytes in one packet");
            received.add(ChunkedPayloadPacket.decode(wire));
            wire.release();
        }
        return received;
    }

    @Test
    void aGraphBiggerThanOnePacketArrivesWhole() {
        GraphDataPacket sent = bigGraph(150_000, 5);        // ~7 MB of doubles
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        sent.write(buf);
        int total = buf.readableBytes();
        assertTrue(total > 6 * PACKET_LIMIT);
        List<ChunkedPayloadPacket> pieces = ChunkedPayloadPacket.pieces(ChunkedPayloadPacket.Kind.GRAPH, buf);
        assertEquals((total + ChunkedPayloadPacket.CHUNK_BYTES - 1) / ChunkedPayloadPacket.CHUNK_BYTES, pieces.size());

        ChunkedPayloadPacket.Assembler assembler = new ChunkedPayloadPacket.Assembler();
        ChunkedPayloadPacket.Assembler.Complete done = null;
        List<ChunkedPayloadPacket> received = overTheWire(pieces);
        for (int i = 0; i < received.size(); i++) {
            done = assembler.add(received.get(i));
            if (i < received.size() - 1) assertNull(done);
        }
        assertNotNull(done);
        assertEquals(ChunkedPayloadPacket.Kind.GRAPH, done.kind());
        GraphDataPacket got = GraphDataPacket.read(done.payload());
        done.payload().release();

        assertEquals(sent.sweepComponentName, got.sweepComponentName);
        assertEquals(sent.sweepUnit, got.sweepUnit);
        assertEquals(sent.isLogFrequency, got.isLogFrequency);
        assertEquals(sent.defaultLogY, got.defaultLogY);
        assertEquals(sent.fftSessionId, got.fftSessionId);
        assertEquals(sent.sweepValues, got.sweepValues);
        assertEquals(sent.probeNames, got.probeNames);
        assertEquals(sent.probeUnits, got.probeUnits);
        assertEquals(sent.probeData, got.probeData);
        assertEquals(sent.initialIndex, got.initialIndex);
        assertEquals(0, assembler.pendingTransfers());
    }

    @Test
    void overlappingTransfersAreKeptApart() {
        SimulationOutputPacket a = new SimulationOutputPacket("A", List.of("first", "x".repeat(700_000)));
        SimulationOutputPacket b = new SimulationOutputPacket("B", List.of("second", "y".repeat(900_000)));
        FriendlyByteBuf ba = new FriendlyByteBuf(Unpooled.buffer());
        FriendlyByteBuf bb = new FriendlyByteBuf(Unpooled.buffer());
        a.write(ba);
        b.write(bb);
        List<ChunkedPayloadPacket> pa = overTheWire(ChunkedPayloadPacket.pieces(ChunkedPayloadPacket.Kind.OUTPUT, ba));
        List<ChunkedPayloadPacket> pb = overTheWire(ChunkedPayloadPacket.pieces(ChunkedPayloadPacket.Kind.OUTPUT, bb));
        ChunkedPayloadPacket.Assembler assembler = new ChunkedPayloadPacket.Assembler();
        List<String> titles = new ArrayList<>();
        for (int i = 0; i < Math.max(pa.size(), pb.size()); i++) {
            for (List<ChunkedPayloadPacket> p : List.of(pa, pb)) {
                if (i >= p.size()) continue;
                ChunkedPayloadPacket.Assembler.Complete done = assembler.add(p.get(i));
                if (done != null) {
                    SimulationOutputPacket out = SimulationOutputPacket.read(done.payload());
                    done.payload().release();
                    titles.add(out.title + ":" + out.lines.get(0) + ":" + out.lines.get(1).length());
                }
            }
        }
        // Lines are cut to 32767 characters, the most a reader accepts.
        assertEquals(List.of("A:first:32767", "B:second:32767"), titles);
    }

    @Test
    void piecesThatDontFitTheirTransferAreDropped() {
        ChunkedPayloadPacket.Assembler assembler = new ChunkedPayloadPacket.Assembler();
        byte[] bytes = {1, 2, 3};
        assertNull(assembler.add(new ChunkedPayloadPacket(ChunkedPayloadPacket.Kind.GRAPH, 1, 0, 2, bytes)));
        // The same piece again: the whole transfer is dropped.
        assertNull(assembler.add(new ChunkedPayloadPacket(ChunkedPayloadPacket.Kind.GRAPH, 1, 0, 2, bytes)));
        assertEquals(0, assembler.pendingTransfers());
        // Too many pieces, or an index outside the count: ignored.
        assertNull(assembler.add(new ChunkedPayloadPacket(ChunkedPayloadPacket.Kind.GRAPH, 2, 0,
                ChunkedPayloadPacket.MAX_CHUNKS + 1, bytes)));
        assertNull(assembler.add(new ChunkedPayloadPacket(ChunkedPayloadPacket.Kind.GRAPH, 3, 5, 2, bytes)));
        assertEquals(0, assembler.pendingTransfers());
        // At most four unfinished transfers are held.
        for (int id = 10; id < 20; id++) {
            assembler.add(new ChunkedPayloadPacket(ChunkedPayloadPacket.Kind.OUTPUT, id, 0, 2, bytes));
        }
        assertEquals(4, assembler.pendingTransfers());
    }

    @Test
    void aCorruptGraphIsRefusedInsteadOfAllocatingWildly() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUtf("x", 256);
        buf.writeUtf("s", 64);
        buf.writeBoolean(false);
        buf.writeBoolean(false);
        buf.writeInt(-1);
        buf.writeVarInt(Integer.MAX_VALUE);     // series length the buffer can't hold
        assertThrows(IllegalArgumentException.class, () -> GraphDataPacket.read(buf));
        buf.release();
    }

    @Test
    void textFromClientsLosesLineBreaks() {
        assertEquals("1k .include /etc/passwd", NetText.line("1k\n.include /etc/passwd"));
        assertEquals("a b c", NetText.line("a\rb\u0000c"));
        assertEquals("line1\nline2\nline3\tx y", NetText.lines("line1\r\nline2\rline3\tx\u0007y"));
        assertEquals("ab", NetText.cut("abc", 2));
        // A surrogate pair is never split.
        assertEquals("a", NetText.cut("a😀", 2));
        assertEquals("", NetText.line(null));
    }
}
