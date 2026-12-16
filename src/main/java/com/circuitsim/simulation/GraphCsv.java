package com.circuitsim.simulation;

import java.util.List;

/**
 * A graph's data as CSV (RFC 4180): the sweep axis in the first column, one
 * column per series, a header row with names and units. Numbers are written
 * with {@link Double#toString}, which reads back to the same double and never
 * uses a decimal comma; a missing or NaN value is an empty cell.
 */
public final class GraphCsv {
    private GraphCsv() {}

    public static String build(String xName, String xUnit, List<Double> x,
                               List<String> names, List<String> units, List<List<Double>> series) {
        StringBuilder sb = new StringBuilder();
        sb.append(cell(withUnit(xName, xUnit)));
        int rows = x.size();
        for (int i = 0; i < names.size(); i++) {
            String unit = i < units.size() ? units.get(i) : "";
            sb.append(',').append(cell(withUnit(names.get(i), unit)));
            if (i < series.size()) rows = Math.max(rows, series.get(i).size());
        }
        sb.append("\r\n");
        for (int r = 0; r < rows; r++) {
            sb.append(number(r < x.size() ? x.get(r) : null));
            for (int i = 0; i < names.size(); i++) {
                List<Double> s = i < series.size() ? series.get(i) : List.of();
                sb.append(',').append(number(r < s.size() ? s.get(r) : null));
            }
            sb.append("\r\n");
        }
        return sb.toString();
    }

    private static String withUnit(String name, String unit) {
        String n = name == null ? "" : name;
        return unit == null || unit.isBlank() ? n : n + " (" + unit + ")";
    }

    private static String number(Double v) {
        return v == null || v.isNaN() ? "" : Double.toString(v);
    }

    /** One field, quoted when it holds a comma, a quote or a line break (a differential probe "v(a,b)"). */
    static String cell(String text) {
        if (text.indexOf(',') < 0 && text.indexOf('"') < 0 && text.indexOf('\n') < 0 && text.indexOf('\r') < 0) {
            return text;
        }
        return '"' + text.replace("\"", "\"\"") + '"';
    }

    /**
     * A file-name-safe version of {@code title}: letters, digits, '-', '_' and
     * '.' only, and no dot or underscore at either end (no hidden files, no "..").
     */
    public static String fileStem(String title) {
        String s = title == null ? "" : title.replaceAll("[^A-Za-z0-9._-]+", "_").replaceAll("^[._]+|[._]+$", "");
        if (s.length() > 60) s = s.substring(0, 60);
        return s.isEmpty() ? "graph" : s;
    }
}
