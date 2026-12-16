package com.circuitsim.simulation;

/**
 * SI-suffixed engineering numbers, both ways: formatting ("0.00001" → "10u",
 * "158777.6" → "158.7776k"), the display format used everywhere in the mod,
 * and parsing ("4.7k", "10uF", "1Meg" → doubles). Lives in the simulation
 * package with no client imports, so the server can use it: a dedicated
 * server has no screen classes, and calling a helper on one (the old
 * {@code ComponentEditScreen.parseSI}) fails there. The screens' helpers
 * delegate here.
 */
public final class SiFormat {

    private SiFormat() {}

    private static final double[][] TIERS = {
        { 1e12,  1e15  },
        { 1e9,   1e12  },
        { 1e6,   1e9   },
        { 1e3,   1e6   },
        { 1e0,   1e3   },
        { 1e-3,  1e0   },
        { 1e-6,  1e-3  },
        { 1e-9,  1e-6  },
        { 1e-12, 1e-9  },
        { 1e-15, 1e-12 },
    };
    private static final String[] NAMES = { "T", "G", "Meg", "k", "", "m", "u", "n", "p", "f" };

    public static String value(double val) {
        if (val == 0.0) return "0";

        double abs = Math.abs(val);
        for (int i = 0; i < TIERS.length; i++) {
            if (abs >= TIERS[i][0] && abs < TIERS[i][1]) {
                double scaled = val / TIERS[i][0];
                // Locale.ROOT: a comma-decimal system locale would otherwise
                // print "10,000000" — and defeat trimTrailingZeros, which
                // looks for '.'.
                return trimTrailingZeros(
                        String.format(java.util.Locale.ROOT, "%.6f", scaled)) + NAMES[i];
            }
        }
        return String.valueOf(val);
    }

    private static final java.util.regex.Pattern SUFFIXED = java.util.regex.Pattern.compile(
            "^([+\\-]?[0-9]*\\.?[0-9]+(?:[eE][+\\-]?[0-9]+)?)(\\s*)([a-zA-Z\u00B5\u03BC\u03A9]+)$");

    /**
     * Parses a number with an optional SI suffix and unit: "4.7k", "10uF",
     * "1Meg", "100 mV", "2.2µ", "4.7kΩ", "10kHz", "5us". A bare unit ("5V",
     * "3Ω") means ×1.
     * Note that "M" is mega here and "m" milli (SPICE reads "M" as milli).
     *
     * @throws NumberFormatException when {@code raw} is not such a number
     */
    public static double parse(String raw) throws NumberFormatException {
        if (raw == null) throw new NumberFormatException("null input");
        String s = raw.trim();
        if (s.isEmpty()) throw new NumberFormatException("empty input");

        // Skip the Double.parseDouble fast path when the string has a trailing
        // letter — Java treats "300f"/"300d"/"300F"/"300D" as valid float /
        // double type-suffixed literals and returns 300.0, swallowing the SI
        // prefix. We want the regex below to claim those cases instead.
        char last = s.charAt(s.length() - 1);
        boolean hasSuffix = Character.isLetter(last) || last == '\u03A9' || last == '\u00B5';
        if (!hasSuffix) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ignored) {}
        }

        java.util.regex.Matcher m = SUFFIXED.matcher(s);
        if (!m.matches()) throw new NumberFormatException("Cannot parse: " + raw);

        double base = Double.parseDouble(m.group(1));
        String suffix = m.group(3);
        Double multiplier = multiplier(suffix);
        if (multiplier == null) {
            String prefix = withoutUnit(suffix);
            if (prefix != null) multiplier = prefix.isEmpty() ? Double.valueOf(1.0) : multiplier(prefix);
            if (multiplier == null) throw new NumberFormatException("Unknown suffix: " + suffix);
        }
        return base * multiplier;
    }

    /** Unit words a value may end in, after its SI prefix. */
    private static final String[] UNITS = {"Ohm", "ohm", "OHM", "\u03A9", "Hz", "F", "H", "V", "A", "R", "s"};

    /**
     * {@code suffix} without the unit word it ends in, or null when it ends in
     * none. Whole words: stripping unit <em>letters</em> took the milli off
     * "mV" and "mA" (the 'm' of "Ohm"), so "100mV" was 100.
     */
    private static String withoutUnit(String suffix) {
        for (String unit : UNITS) {
            if (suffix.endsWith(unit)) return suffix.substring(0, suffix.length() - unit.length());
        }
        return null;
    }

    private static Double multiplier(String suffix) {
        return switch (suffix) {
            case "f" -> 1e-15;
            case "p" -> 1e-12;
            case "n" -> 1e-9;
            case "u", "\u00B5", "\u03BC" -> 1e-6;   // u, micro sign, Greek mu
            case "m" -> 1e-3;
            case "k", "K" -> 1e3;
            case "M", "Meg", "meg", "MEG" -> 1e6;
            case "G" -> 1e9;
            case "T" -> 1e12;
            default -> null;
        };
    }

    /** True if the string looks like a variable name (letter or '_', then [A-Za-z0-9_]*). */
    public static boolean isIdentifier(String s) {
        if (s == null || s.isEmpty()) return false;
        char c0 = s.charAt(0);
        if (!Character.isLetter(c0) && c0 != '_') return false;
        for (int i = 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') return false;
        }
        return true;
    }

    public static String trimTrailingZeros(String s) {
        if (!s.contains(".")) return s;
        s = s.replaceAll("0+$", "");
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
