package org.dragonlang.studio.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the compiler's error and warning report. */
public final class Problems {
    public record Problem(boolean error, String message, String file, int line, int column, int length, String help) {}

    public static final Pattern LOCATION = Pattern.compile("-->\\s+(.+):(\\d+):(\\d+)\\s*$");

    public static List<Problem> parse(String output) {
        List<Problem> problems = new ArrayList<>();
        String message = null, file = null, help = "";
        boolean error = true;
        int line = 0, column = 0, length = 1;
        for (String text : (output + "\nerror: end").split("\r?\n")) {
            if (text.startsWith("error: ") || text.startsWith("warning: ")) {
                if (message != null && file != null) problems.add(new Problem(error, message, file, line, column, length, help));
                error = text.startsWith("error");
                message = text.substring(text.indexOf(": ") + 2);
                file = null;
                help = "";
                length = 1;
                continue;
            }
            Matcher m = LOCATION.matcher(text);
            if (m.find()) {
                file = m.group(1).trim();
                line = Integer.parseInt(m.group(2));
                column = Integer.parseInt(m.group(3));
            }
            int carets = text.indexOf('^');
            if (carets >= 0 && text.substring(0, carets).matches("\\s*\\|\\s*")) {
                int end = carets;
                while (end < text.length() && text.charAt(end) == '^') end++;
                length = end - carets;
            }
            int at = text.indexOf("= help: ");
            if (at >= 0) help = text.substring(at + 8);
        }
        return problems;
    }
}
