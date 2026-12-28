package org.dragonlang.studio.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Names a program can use at one place: its variables and parameters, and the class around them. */
public final class Scope {
    /** `type` is a class name, or "text", "list" or "map", or "" when it is not known. */
    public record Name(String name, String kind, String type) {}

    /** `owner` is the class around the place, or "". */
    public record Place(List<Name> names, String owner) {}

    /** The fields a class declares or sets through `this`, and the class it extends. */
    public record Fields(String parent, List<Name> fields) {}

    private static final Pattern IMPORT = Pattern.compile("(?m)^\\s*import\\s+\"?([\\w/:]+)\"?(?:\\s+as\\s+(\\w+))?");

    private Scope() {}

    private static final class Block {
        final Map<String, Name> names = new LinkedHashMap<>();
        String owner = "";
    }

    public static Place at(String source, int offset) {
        List<Word> words = Word.of(source, offset);
        Deque<Block> blocks = new ArrayDeque<>();
        blocks.push(new Block());
        Block next = new Block();       // what belongs to the block that opens next
        for (int i = 0; i < words.size(); i++) {
            Word w = words.get(i);
            switch (w.text()) {
                case "{" -> {
                    if (startsMap(words, i)) {
                        blocks.push(new Block());
                    } else {
                        blocks.push(next);
                        next = new Block();
                    }
                }
                case "}" -> {
                    if (blocks.size() > 1) blocks.pop();
                }
                case "class" -> {
                    if (i + 1 < words.size()) next.owner = words.get(i + 1).text();
                }
                case "func", "catch" -> {
                    int open = i + 1;
                    if (w.is("func") && open < words.size() && words.get(open).named()) open++;
                    if (open < words.size() && words.get(open).is("(")) i = parameters(words, open, next);
                }
                case "for" -> {
                    int j = i + 1;
                    if (j < words.size() && words.get(j).is("(")) j++;
                    List<String> names = new ArrayList<>();
                    for (; j < words.size() && (words.get(j).named() || words.get(j).is(",")); j++) {
                        if (!words.get(j).is(",")) names.add(words.get(j).text());
                    }
                    if (j < words.size() && words.get(j).is("in")) {
                        for (String name : names) next.names.put(name, new Name(name, "variable", ""));
                        i = j;
                    }
                }
                case "(" -> {
                    // the parameters of `(a, b) => ...`
                    int close = Word.closing(words, i);
                    if (close + 2 < words.size() && words.get(close + 1).is("=") && words.get(close + 2).is(">")
                            && words.get(close + 2).start() == words.get(close + 1).end()) {
                        boolean body = close + 3 < words.size() && words.get(close + 3).is("{");
                        parameters(words, i, body ? next : blocks.peek());
                        i = close + 2;
                    }
                }
                default -> variable(words, i, blocks);
            }
        }
        Map<String, Name> seen = new LinkedHashMap<>();
        String owner = "";
        for (Block block : blocks) {
            block.names.forEach(seen::putIfAbsent);
            if (owner.isEmpty()) owner = block.owner;
        }
        return new Place(new ArrayList<>(seen.values()), owner);
    }

    /** Whether the `{` at `at` begins a map and not a block of code. */
    private static boolean startsMap(List<Word> words, int at) {
        if (at == 0) return false;
        Word before = words.get(at - 1);
        return before.is("(") || before.is("[") || before.is("in") || before.is("return")
            || before.kind() == Scan.Kind.OPERATOR && !before.is(">") && !before.is(";");
    }

    private static int parameters(List<Word> words, int open, Block into) {
        int close = Word.closing(words, open);
        for (String name : Word.parameters(words, open)) {
            String type = "";
            for (int i = open + 1; i + 1 < close; i++) {
                if (words.get(i).is(name) && words.get(i + 1).is(":")) type = declared(words, i + 2);
            }
            into.names.put(name, new Name(name, "parameter", type));
        }
        return Math.min(close, words.size() - 1);
    }

    private static void variable(List<Word> words, int i, Deque<Block> blocks) {
        Word w = words.get(i);
        boolean marked = i > 0 && (words.get(i - 1).is("var") || words.get(i - 1).is("const"));
        if (marked && w.is("[")) {
            for (int j = i + 1; j < words.size() && !words.get(j).is("]"); j++) {
                if (words.get(j).named() && !words.get(j).is("_")) put(blocks.peek(), words.get(j).text(), "");
            }
            return;
        }
        if (!w.named() || i > 0 && (words.get(i - 1).is(".") || words.get(i - 1).is(":"))) return;
        boolean typed = marked && i + 1 < words.size() && words.get(i + 1).is(":");
        int equals = i + 1;
        if (typed) while (equals < words.size() && !words.get(equals).is("=") && words.get(equals).start() < lineEnd(words, i)) equals++;
        boolean assigned = Word.assigns(words, equals);
        if (!marked && !assigned) return;
        // without `var` it changes the variable that is already there
        if (!marked) for (Block block : blocks) if (block.names.containsKey(w.text())) return;
        put(blocks.peek(), w.text(), typed ? declared(words, i + 2) : assigned ? value(words, equals + 1) : "");
    }

    /** Far enough for `name: list[Ball] =`. */
    private static int lineEnd(List<Word> words, int i) {
        return words.get(Math.min(i + 7, words.size() - 1)).end();
    }

    private static void put(Block block, String name, String type) {
        block.names.put(name, new Name(name, "variable", type));
    }

    private static String declared(List<Word> words, int at) {
        if (at >= words.size()) return "";
        String type = words.get(at).text();
        if (type.equals("str")) return "text";
        return type.equals("list") || type.equals("map") || Character.isUpperCase(type.charAt(0)) ? type : "";
    }

    /** What the value that starts at `at` is, when it can be seen. */
    private static String value(List<Word> words, int at) {
        if (at < words.size() && words.get(at).is("new")) at++;
        if (at >= words.size()) return "";
        Word first = words.get(at);
        if (first.kind() == Scan.Kind.TYPE) {
            if (at + 1 >= words.size() || !words.get(at + 1).is("(")) return "";
            return after(words, Word.closing(words, at + 1)) ? "" : first.text();
        }
        if (first.kind() == Scan.Kind.STRING) return after(words, at) ? "" : "text";
        if (first.is("[") || first.is("{")) return after(words, Word.closing(words, at)) ? "" : first.is("[") ? "list" : "map";
        return "";
    }

    /** Whether the expression goes on after its first part, so that it may be something else. */
    private static boolean after(List<Word> words, int end) {
        if (end + 1 >= words.size()) return false;
        Word next = words.get(end + 1);
        return next.kind() == Scan.Kind.OPERATOR && !next.is(";") && !next.is(",") || next.is("[") && next.start() == words.get(end).end();
    }

    /** The classes a source declares, with their fields. */
    public static Map<String, Fields> classes(String source) {
        Map<String, Fields> found = new LinkedHashMap<>();
        List<Word> words = Word.of(source);
        for (int i = 0; i + 1 < words.size(); i++) {
            if (!words.get(i).is("class") || !words.get(i + 1).named()) continue;
            String name = words.get(i + 1).text(), parent = "";
            int open = i + 2;
            if (open + 1 < words.size() && words.get(open).is("extends")) {
                parent = words.get(open + 1).text();
                open += 2;
            }
            if (open >= words.size() || !words.get(open).is("{")) continue;
            int close = Word.closing(words, open), depth = 0;
            Map<String, Name> fields = new LinkedHashMap<>();
            for (int j = open + 1; j < close; j++) {
                Word w = words.get(j);
                if (depth == 0 && w.is("func")) {
                    // skip to the body, so that parameters are not taken for fields
                    while (j < close && !words.get(j).is("{")) j++;
                    if (j < close) depth++;
                    continue;
                }
                boolean more = j + 1 < close;
                boolean own = depth == 0 && w.named() && more && !words.get(j - 1).is(":")
                    && (words.get(j + 1).is(":") || Word.assigns(words, j + 1));
                boolean set = w.named() && more && words.get(j - 1).is(".") && words.get(j - 2).is("this") && Word.assigns(words, j + 1);
                if (own || set) {
                    boolean typed = words.get(j + 1).is(":");
                    fields.putIfAbsent(w.text(), new Name(w.text(), "field", typed ? declared(words, j + 2) : value(words, j + 2)));
                }
                depth += w.depth();
            }
            found.put(name, new Fields(parent, new ArrayList<>(fields.values())));
            i = open;
        }
        return found;
    }

    /** Imported modules by the name the program uses for them. */
    public static Map<String, String> imports(String source) {
        Map<String, String> found = new LinkedHashMap<>();
        Matcher m = IMPORT.matcher(source);
        while (m.find()) {
            String path = m.group(1);
            found.put(m.group(2) != null ? m.group(2) : path.substring(path.lastIndexOf('/') + 1), path);
        }
        return found;
    }

    /** A class and those it extends, nearest first. */
    public static Set<String> family(String name, Map<String, Fields> classes) {
        Set<String> names = new LinkedHashSet<>();
        for (String at = name; !at.isEmpty() && names.add(at); ) at = classes.containsKey(at) ? classes.get(at).parent() : "";
        return names;
    }

    /** Whether a type belongs here: after `->`, or after the `:` of a parameter, a variable or a field. */
    public static boolean wantsType(String source, int offset) {
        List<Word> words = Word.of(source, offset);
        int last = words.size() - 1;
        if (last < 1) return false;
        if (words.get(last).is("[") && words.get(last - 1).kind() == Scan.Kind.TYPE_NAME && words.get(last - 1).is("list")) return true;
        if (words.get(last).is(">")) return words.get(last - 1).is("-") && words.get(last - 1).end() == words.get(last).start();
        if (!words.get(last).is(":") || !words.get(last - 1).identifier()) return false;
        if (last >= 2 && (words.get(last - 2).is("var") || words.get(last - 2).is("const"))) return true;
        // the bracket around this place
        int open = last, depth = 0;
        for (; open >= 0; open--) {
            depth += words.get(open).depth();
            if (depth > 0) break;
        }
        if (open < 1) return false;
        if (words.get(open).is("(")) {
            return words.get(open - 1).is("func") || open >= 2 && words.get(open - 2).is("func");
        }
        if (!words.get(open).is("{")) return false;
        int before = open - 2;          // class Name {   or   class Name extends Other {
        if (before >= 1 && words.get(before).is("extends")) before -= 2;
        return before >= 0 && words.get(before).is("class");
    }

    /** The `${...}` parts of a text in backticks, as offsets within it. */
    public static List<int[]> holes(String literal) {
        List<int[]> found = new ArrayList<>();
        if (!literal.startsWith("`")) return found;
        for (int i = 1; i + 1 < literal.length(); i++) {
            if (literal.charAt(i) == '\\') {
                i++;
            } else if (literal.charAt(i) == '$' && literal.charAt(i + 1) == '{') {
                int depth = 0, end = i + 1;
                for (; end < literal.length(); end++) {
                    if (literal.charAt(end) == '{') depth++;
                    if (literal.charAt(end) == '}' && --depth == 0) break;
                }
                if (end == literal.length()) break;
                found.add(new int[] {i, end + 1});
                i = end;
            }
        }
        return found;
    }
}
