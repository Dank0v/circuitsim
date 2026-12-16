package com.circuitsim.simulation;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * The safe subset of ngspice that players without full access get (see
 * {@code security.fullAccess} in the config).
 *
 * <p>A Commands block's lines run in the deck's {@code .control} section, and
 * ngspice's control language can do much more than simulate: {@code shell}
 * runs programs, {@code wrdata}/{@code write} and {@code >} redirection write
 * files, {@code codemodel}/{@code osdi} load native code, backquotes run the
 * system shell, and {@code .include} of an arbitrary file prints its lines in
 * the error messages. On a server that is the server machine.
 *
 * <p>The checks, each verified against ngspice 45–47 in batch mode:
 * <ul>
 *   <li>Every {@code .control} line starts with a command from
 *       {@link #CONTROL_COMMANDS}.</li>
 *   <li>No {@code <} or {@code >} in a control line, except in {@code let},
 *       {@code if}, {@code while} and {@code dowhile}, where they compare:
 *       elsewhere ngspice redirects output to a file ({@code >}, {@code >>},
 *       {@code >&}, even {@code \>}).</li>
 *   <li>A {@code $variable} must be one the deck sets itself ({@code set},
 *       {@code foreach}, {@code strcmp}), or {@code $&vector}, {@code $?name}
 *       or {@code $#name}: ngspice substitutes a variable before it looks for
 *       redirection, so {@code set f = ">"} followed by {@code print v(1) $f
 *       file} writes the file; and an {@code .option} line sets variables too.
 *       With no {@code <}/{@code >} in any value a deck can set, no
 *       substitution can make one.</li>
 *   <li>No {@code <}, {@code >} or backquote in {@code .option} and
 *       {@code .title} lines, and no backquote anywhere.</li>
 *   <li>{@code .include} and {@code .lib} name files the library check allows,
 *       and no {@code file=} parameter (XSPICE models that read files).</li>
 * </ul>
 * Pipes, history substitution ({@code !}), globbing and environment variables
 * are not expanded by ngspice in batch mode, and {@code ;} starts a comment.
 */
public final class DeckPolicy {
    private DeckPolicy() {}

    /** Commands a restricted deck may use in {@code .control}. */
    public static final Set<String> CONTROL_COMMANDS = Set.of(
            // analyses
            "run", "op", "ac", "dc", "tran", "noise", "pz", "sens", "tf", "disto", "sp", "pss",
            // output (to the screen only)
            "print", "echo", "show", "showmod", "display", "listing", "asciiplot", "plot",
            "fourier", "meas", "measure", "version", "rusage", "inventory", "status",
            // vectors and plots
            "let", "unlet", "compose", "linearize", "fft", "spec", "psd", "cross", "transpose",
            "destroy", "setplot", "setscale", "save", "deftype", "settype", "define", "undefine",
            // variables and control flow
            "set", "unset", "shift", "strcmp", "foreach", "end", "if", "else", "while", "repeat",
            "dowhile", "break", "continue", "label", "goto",
            // changing the circuit
            "alter", "altermod", "alterparam", "reset", "remcirc", "setcirc", "option", "options",
            "setseed", "mc_source",
            // stepping
            "stop", "resume", "step", "trace", "iplot", "delete", "quit", "exit");

    /** Commands whose arguments are expressions, where {@code <} and {@code >} compare. */
    private static final Set<String> EXPRESSION_COMMANDS = Set.of("let", "if", "while", "dowhile");

    private static final Pattern IDENT = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Pattern FILE_PARAM = Pattern.compile("(?i)(?:^|[\\s(,])(?:file|input_file|state_file)\\s*=");

    /**
     * Checks {@code deck}.
     *
     * @param libraryCheck why a library path may not be included, or null when it may
     * @return why the deck is refused, or {@code null} when it is allowed
     */
    public static String check(String deck, Function<String, String> libraryCheck) {
        String[] lines = deck.replace("\r", "").split("\n", -1);
        Set<String> defined = definedVariables(lines);
        boolean inControl = false;
        for (int i = 0; i < lines.length; i++) {
            int lineNo = i + 1;
            String line = lines[i].strip();
            if (line.isEmpty() || line.startsWith("*")) continue;
            String first = firstWord(line).toLowerCase(Locale.ROOT);
            String why;
            if (inControl) {
                if (first.equals(".endc")) {
                    inControl = false;
                    continue;
                }
                why = checkControlLine(line, first, defined);
            } else {
                if (first.equals(".control")) {
                    inControl = true;
                    continue;
                }
                // A directive may go on in '+' lines.
                StringBuilder full = new StringBuilder(line);
                while (i + 1 < lines.length && lines[i + 1].strip().startsWith("+")) {
                    full.append(' ').append(lines[++i].strip().substring(1));
                }
                why = checkNetlistLine(full.toString(), first, libraryCheck);
            }
            if (why != null) return "Line " + lineNo + ": " + why;
        }
        return null;
    }

    private static String checkControlLine(String line, String first, Set<String> defined) {
        if (line.indexOf('`') >= 0) return "backquotes aren't allowed on this server.";
        if (!CONTROL_COMMANDS.contains(first)) {
            return "'" + firstWord(line) + "' isn't allowed on this server (only simulation and output "
                    + "commands are).";
        }
        if (!EXPRESSION_COMMANDS.contains(first) && (line.indexOf('>') >= 0 || line.indexOf('<') >= 0)) {
            return "'<' and '>' (output redirection) aren't allowed on this server, except in "
                    + "let, if, while and dowhile.";
        }
        if (first.equals("altermod") && FILE_PARAM.matcher(line).find()) {
            return "altermod with file= isn't allowed on this server.";
        }
        return checkVariables(line, defined);
    }

    private static String checkNetlistLine(String line, String first, Function<String, String> libraryCheck) {
        if (line.indexOf('`') >= 0) return "backquotes aren't allowed on this server.";
        if (first.startsWith(".inc")) {
            String rest = line.substring(firstWord(line).length()).strip();
            if (rest.isEmpty()) return ".include needs a file.";
            return libraryCheck.apply(quotedOrWhole(rest));
        }
        if (first.startsWith(".lib")) {
            String rest = line.substring(firstWord(line).length()).strip();
            if (rest.isEmpty()) return ".lib needs a file.";
            return libraryCheck.apply(LibraryPaths.splitLibLine(rest)[0]);
        }
        if (first.startsWith(".opt") || first.equals(".title")) {
            if (line.indexOf('>') >= 0 || line.indexOf('<') >= 0) {
                return "'<' and '>' aren't allowed in " + first + " lines on this server.";
            }
        }
        if (FILE_PARAM.matcher(line).find()) {
            return "file= parameters (models that read files) aren't allowed on this server.";
        }
        return null;
    }

    /**
     * The path of an {@code .include}: the quoted text, or else the whole rest
     * of the line, so a path with spaces is checked as ngspice reads it.
     */
    private static String quotedOrWhole(String rest) {
        char q = rest.charAt(0);
        if ((q == '"' || q == '\'') && rest.indexOf(q, 1) > 0) {
            return "\"" + rest.substring(1, rest.indexOf(q, 1)) + "\"";
        }
        return rest;
    }

    private static String checkVariables(String line, Set<String> defined) {
        for (int i = line.indexOf('$'); i >= 0; i = line.indexOf('$', i + 1)) {
            if (i + 1 >= line.length()) break;
            char c = line.charAt(i + 1);
            // $&vector, $?name and $#name give numbers; a lone '$' is just text.
            if (c == '&' || c == '?' || c == '#' || Character.isWhitespace(c)) continue;
            int start = c == '{' ? i + 2 : i + 1;
            int end = start;
            while (end < line.length() && (Character.isLetterOrDigit(line.charAt(end)) || line.charAt(end) == '_')) {
                end++;
            }
            String name = line.substring(start, end);
            if (name.isEmpty()) return "'$" + c + "' isn't allowed on this server.";
            if (!defined.contains(name)) {
                return "'$" + name + "': on this server a deck may only use variables it sets itself "
                        + "(set, foreach).";
            }
        }
        return null;
    }

    /** Names the deck's control sections define with set, foreach and strcmp. */
    static Set<String> definedVariables(String[] lines) {
        Set<String> names = new HashSet<>();
        boolean inControl = false;
        for (String raw : lines) {
            String line = raw.strip();
            String first = firstWord(line).toLowerCase(Locale.ROOT);
            if (first.equals(".control")) { inControl = true; continue; }
            if (first.equals(".endc")) { inControl = false; continue; }
            if (!inControl) continue;
            String rest = line.substring(firstWord(line).length());
            switch (first) {
                case "foreach", "strcmp" -> {
                    String name = firstWord(rest.strip());
                    if (IDENT.matcher(name).matches()) names.add(name);
                }
                case "set" -> {
                    String[] t = rest.replace("=", " = ").strip().split("\\s+");
                    for (int k = 0; k < t.length; k++) {
                        if (t[k].equals("=")) {
                            // Skip the value: one word, or a ( list ).
                            k++;
                            if (k < t.length && t[k].startsWith("(")) {
                                while (k < t.length && !t[k].endsWith(")")) k++;
                            }
                            continue;
                        }
                        if (IDENT.matcher(t[k]).matches()) names.add(t[k]);
                    }
                }
                default -> {}
            }
        }
        return names;
    }

    private static String firstWord(String line) {
        int end = 0;
        while (end < line.length() && !Character.isWhitespace(line.charAt(end))) end++;
        return line.substring(0, end);
    }

    /** The defined-variable scan, for tests. */
    static Set<String> definedVariables(String deck) {
        return definedVariables(deck.replace("\r", "").split("\n", -1));
    }
}
