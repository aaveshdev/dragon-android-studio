package org.dragonlang.studio.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Re-indents Dragon source by its brackets, adds missing spaces after commas and tidies blank lines.
 * Line breaks are never added or removed inside code, because Dragon reads them.
 */
public final class Format {
    private static final String STEP = "    ";

    private Format() {}

    public static String apply(String source) {
        String text = source.replace("\r\n", "\n");
        List<Integer> open = new ArrayList<>();      // the line each unclosed bracket is on
        StringBuilder out = new StringBuilder();
        StringBuilder line = new StringBuilder();
        int number = 0, indent = -1, blank = 0;
        boolean continues = false;
        String lastCode = "";
        for (int at = 0; at <= text.length(); ) {
            if (at == text.length() || text.charAt(at) == '\n') {
                String done = line.toString().stripTrailing();
                if (done.isEmpty()) {
                    blank++;
                } else {
                    if (out.length() > 0 && blank > 0) out.append('\n');
                    out.append(STEP.repeat(Math.max(0, indent))).append(done).append('\n');
                    blank = 0;
                }
                line.setLength(0);
                indent = -1;
                number++;
                at++;
                continue;
            }
            Scan.Token token = Scan.next(text, at, text.length());
            int end = token.end();
            String word = text.substring(at, end);
            if (token.kind() == Scan.Kind.SPACE) {
                int newline = word.indexOf('\n');
                if (newline == 0) continue;
                if (newline > 0) end = at + newline;
                if (line.length() > 0) line.append(text, at, end);
                at = end;
                continue;
            }
            // an unfinished string or comment: leave the whole file alone
            if (token.kind() == Scan.Kind.STRING && !closed(word)) return source;
            if (word.startsWith("/*") && !word.endsWith("*/")) return source;

            boolean closer = token.kind() == Scan.Kind.CLOSE_BRACE || token.kind() == Scan.Kind.CLOSE_BRACKET
                || token.kind() == Scan.Kind.CLOSE_PAREN;
            int opened = closer && !open.isEmpty() ? open.remove(open.size() - 1) : -1;
            if (indent < 0) {
                // a line that starts with a closing bracket lines up with the line that opened it
                int from = opened;
                indent = (int) open.stream().filter(n -> n != from).distinct().count();
                boolean leading = word.equals(".") || word.equals("?") || word.equals(":") || word.equals("and")
                    || word.equals("or") || word.equals("+");
                if (!closer && (continues || leading)) indent++;
            }
            if (token.kind() == Scan.Kind.BRACE || token.kind() == Scan.Kind.BRACKET || token.kind() == Scan.Kind.PAREN) {
                open.add(number);
            }
            line.append(word);
            if (word.equals(",") && end < text.length() && !Character.isWhitespace(text.charAt(end))) line.append(' ');
            number += (int) word.chars().filter(c -> c == '\n').count();
            if (token.kind() != Scan.Kind.COMMENT) {
                lastCode = word;
                continues = lastCode.equals("=") || lastCode.equals("+") || lastCode.equals("-") && line.length() > 1
                    || lastCode.equals("and") || lastCode.equals("or") || lastCode.equals("?");
            }
            at = end;
        }
        return out.toString();
    }

    private static boolean closed(String literal) {
        int start = literal.charAt(0) == 'r' ? 1 : 0;
        return literal.length() >= start + 2 && literal.charAt(literal.length() - 1) == literal.charAt(start);
    }
}
