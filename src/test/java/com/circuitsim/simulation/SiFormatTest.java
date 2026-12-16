package com.circuitsim.simulation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The SI number parser the server uses (moved out of the edit screen, which a server lacks). */
class SiFormatTest {

    private static void parses(double expected, String text) {
        assertEquals(expected, SiFormat.parse(text), Math.abs(expected) * 1e-12, text);
    }

    @Test
    void parsesNumbersWithSiSuffixesAndUnits() {
        parses(4700, "4.7k");
        parses(4700, "4.7K");
        parses(10e-6, "10uF");
        parses(2.2e-6, "2.2µ");
        parses(1e6, "1Meg");
        parses(1e6, "1MEG");
        parses(1e6, "1M");
        parses(-2e-3, "-2m");
        parses(3e-13, "0.3p");
        parses(300e-15, "300f");          // femto, not Java's float suffix
        parses(5, "5V");
        parses(3, "3Ω");
        parses(4700, "4.7kΩ");            // didn't parse before 2026-12 (stored as 0)
        parses(2.2e-6, "2.2μ");           // Greek mu as well as the micro sign
        parses(1e3, "1e3");
        parses(0.1, " .1 ");
        parses(100e-3, "100 mV");
        // The milli survives a unit (these were 100 V, 10 A, 5 H, 1 Ω before 2026-12).
        parses(100e-3, "100mV");
        parses(10e-3, "10mA");
        parses(5e-3, "5mH");
        parses(1e-3, "1mOhm");
        parses(2.2e6, "2.2MegOhm");
        parses(1e3, "1kOHM");
        parses(100, "100R");
        parses(10e3, "10kHz");
        parses(5e-6, "5us");
        parses(1e9, "1G");
        parses(2e12, "2T");
    }

    @Test
    void refusesWhatIsntANumber() {
        assertThrows(NumberFormatException.class, () -> SiFormat.parse(""));
        assertThrows(NumberFormatException.class, () -> SiFormat.parse(null));
        assertThrows(NumberFormatException.class, () -> SiFormat.parse("abc"));
        assertThrows(NumberFormatException.class, () -> SiFormat.parse("5x"));
        assertThrows(NumberFormatException.class, () -> SiFormat.parse("1k2"));
        assertThrows(NumberFormatException.class, () -> SiFormat.parse("3xV"));
    }

    @Test
    void recognisesVariableNames() {
        assertTrue(SiFormat.isIdentifier("Rload"));
        assertTrue(SiFormat.isIdentifier("_x1"));
        assertFalse(SiFormat.isIdentifier("1x"));
        assertFalse(SiFormat.isIdentifier("a-b"));
        assertFalse(SiFormat.isIdentifier(""));
    }

    @Test
    void formatsAndParsesBack() {
        for (double v : new double[]{1e-15, 4.7e3, 1e6, 0.5, -2.2e-6, 123.456}) {
            parses(v, SiFormat.value(v));
        }
    }
}
