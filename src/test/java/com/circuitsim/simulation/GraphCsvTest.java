package com.circuitsim.simulation;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The graph screen's CSV export. */
class GraphCsvTest {

    @Test
    void writesAHeaderAndOneRowPerPoint() {
        String csv = GraphCsv.build("time", "s", List.of(0.0, 1e-6, 2e-6),
                List.of("v(out)", "v(a,b)", "gain"), List.of("V", "V", ""),
                List.of(List.of(0.0, 0.5, 1.0), List.of(1.0, Double.NaN, 3.0), List.of(2.0, 4.0)));
        assertEquals("time (s),v(out) (V),\"v(a,b) (V)\",gain\r\n"
                + "0.0,0.0,1.0,2.0\r\n"
                + "1.0E-6,0.5,,4.0\r\n"
                + "2.0E-6,1.0,3.0,\r\n", csv);
    }

    @Test
    void numbersReadBackExactly() {
        double v = 0.1 + 0.2;
        String csv = GraphCsv.build("x", "", List.of(v), List.of("y"), List.of(""), List.of(List.of(-v)));
        String[] row = csv.split("\r\n")[1].split(",");
        assertEquals(v, Double.parseDouble(row[0]));
        assertEquals(-v, Double.parseDouble(row[1]));
    }

    @Test
    void quotesFieldsThatNeedIt() {
        assertEquals("plain", GraphCsv.cell("plain"));
        assertEquals("\"say \"\"hi\"\"\"", GraphCsv.cell("say \"hi\""));
        assertEquals("\"a,b\"", GraphCsv.cell("a,b"));
    }

    @Test
    void fileNamesAreSafe() {
        assertEquals("v_out", GraphCsv.fileStem("v(out)"));
        assertEquals("graph", GraphCsv.fileStem("/../"));
        assertEquals("time", GraphCsv.fileStem("time"));
        assertEquals(60, GraphCsv.fileStem("x".repeat(100)).length());
        assertEquals("a_b", GraphCsv.fileStem(String.join("", Arrays.asList("a", ":", "b"))));
    }
}
