package org.dragonlang.studio.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the classes, functions and global values a source file declares. */
public final class Symbols {
    public record Symbol(String name, String kind, String params, String owner, int offset) {}

    private static final Pattern DECLARATION = Pattern.compile(
        "(?m)^([ \\t]*)(?:(class)\\s+([A-Za-z_]\\w*)|(?:async\\s+)?(func)\\s+([A-Za-z_]\\w*)\\s*\\(([^\\n]*)|(?:(?:var|const)\\s+(\\w+)|([A-Z_][A-Z0-9_]*))\\s*(?::\\s*[\\w\\[\\]]+\\s*)?=(?![=>]))");

    public static List<Symbol> of(String source) {
        List<Symbol> found = new ArrayList<>();
        String owner = "";
        Matcher m = DECLARATION.matcher(source);
        while (m.find()) {
            boolean top = m.group(1).isEmpty();
            if (m.group(2) != null) {
                owner = m.group(3);
                // a class that inherits its constructor takes arguments this file cannot see
                int lineEnd = source.indexOf('\n', m.end(3));
                boolean inherits = source.substring(m.end(3), lineEnd < 0 ? source.length() : lineEnd).contains("extends");
                found.add(new Symbol(owner, "class", inherits ? null : "", "", m.start(3)));
            } else if (m.group(4) != null) {
                String params = parameters(source, m.start(6));
                if (top) {
                    owner = "";
                    found.add(new Symbol(m.group(5), "func", params, "", m.start(5)));
                } else if (m.group(5).equals("init")) {
                    // the constructor's parameters belong to its class
                    for (int i = found.size() - 1; i >= 0; i--) {
                        Symbol s = found.get(i);
                        if (s.kind().equals("class") && s.name().equals(owner)) {
                            found.set(i, new Symbol(s.name(), "class", params, "", s.offset()));
                            break;
                        }
                    }
                } else {
                    found.add(new Symbol(m.group(5), "method", params, owner, m.start(5)));
                }
            } else if (top) {
                owner = "";
                int name = m.group(7) != null ? 7 : 8;
                found.add(new Symbol(m.group(name), "value", "", "", m.start(name)));
            }
        }
        return found;
    }

    /** The text between the parentheses, which may run over several lines. */
    private static String parameters(String source, int from) {
        int depth = 1;
        for (int i = from; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '(') depth++;
            if (c == ')' && --depth == 0) return source.substring(from, i).replaceAll("\\s+", " ").trim();
        }
        return "";
    }
}
