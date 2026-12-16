package com.circuitsim.network;

import net.minecraft.network.FriendlyByteBuf;

/**
 * String helpers for packets.
 *
 * <p>Text from a client is untrusted: the game's text boxes can't type a line
 * break, but a modified client can send one, and a value that carries a line
 * break becomes extra lines in the netlist. {@link #line} and {@link #lines}
 * clean such text as it is read.
 *
 * <p>{@link #write} cuts a string to the length the reading side accepts, so
 * an unusually long value is shortened instead of making the encoder throw.
 */
public final class NetText {
    private NetText() {}

    /** A single-line field: every control character (line breaks, tabs, NUL) becomes a space. */
    public static String line(String s) {
        if (s == null || s.isEmpty()) return s == null ? "" : s;
        StringBuilder out = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isISOControl(c)) {
                if (out == null) out = new StringBuilder(s);
                out.setCharAt(i, ' ');
            }
        }
        return out == null ? s : out.toString();
    }

    /**
     * A multi-line field: CRLF and lone CR become LF; every other control
     * character except LF and tab becomes a space.
     */
    public static String lines(String s) {
        if (s == null || s.isEmpty()) return s == null ? "" : s;
        String t = s.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder out = null;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c != '\n' && c != '\t' && Character.isISOControl(c)) {
                if (out == null) out = new StringBuilder(t);
                out.setCharAt(i, ' ');
            }
        }
        return out == null ? t : out.toString();
    }

    /** {@code s} cut to at most {@code max} chars, never splitting a surrogate pair. */
    public static String cut(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        int end = max;
        if (end > 0 && Character.isHighSurrogate(s.charAt(end - 1))) end--;
        return s.substring(0, end);
    }

    /** Writes {@code s}, cut to {@code max} chars; read it back with {@code buf.readUtf(max)}. */
    public static void write(FriendlyByteBuf buf, String s, int max) {
        buf.writeUtf(cut(s, max), max);
    }
}
