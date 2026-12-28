package org.dragonlang.studio.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The edits offered on Alt+Enter. Each one replaces a single range of the source. */
public final class Fixes {
    public record Fix(String title, int start, int end, String replacement) {}

    /** A widget call: the range of its name, and the edits that wrap the whole call. */
    public record Wrappable(int nameStart, int nameEnd, List<Fix> fixes) {}

    private static final Pattern SUGGESTION = Pattern.compile("Did you mean '(\\w+)'\\?");

    private Fixes() {}

    public static List<Fix> forProblem(String source, Check.Problem problem) {
        List<Fix> fixes = new ArrayList<>();
        Matcher m = SUGGESTION.matcher(problem.message());
        if (m.find()) fixes.add(new Fix("Change to '" + m.group(1) + "'", problem.start(), problem.end(), m.group(1)));
        Fix removal = removal(source, problem.start());
        if (removal != null) fixes.add(removal);
        return fixes;
    }

    /** Removes the argument that starts at `start`, together with the comma that belongs to it. */
    private static Fix removal(String source, int start) {
        List<Word> words = Word.of(source);
        int first = 0;
        while (first < words.size() && words.get(first).start() != start) first++;
        if (first == words.size()) return null;
        int depth = 0, after = first;
        for (; after < words.size(); after++) {
            Word w = words.get(after);
            if (depth == 0 && (w.text().equals(",") || w.closes())) break;
            if (w.opens()) depth++;
            if (w.closes()) depth--;
        }
        if (after == words.size() || after == first) return null;
        int from = start, to = words.get(after - 1).end();
        if (words.get(after).text().equals(",") && after + 1 < words.size() && !words.get(after + 1).closes()) {
            to = words.get(after + 1).start();
        } else if (first > 0 && words.get(first - 1).text().equals(",")) {
            from = words.get(first - 1).start();
        }
        return new Fix("Remove this argument", from, to, "");
    }

    public static List<Wrappable> wrappers(String source) {
        List<Word> words = Word.of(source);
        List<Wrappable> found = new ArrayList<>();
        for (int i = 1; i + 1 < words.size(); i++) {
            Word name = words.get(i);
            if (name.kind() != Scan.Kind.TYPE || !words.get(i + 1).text().equals("(")) continue;
            String before = words.get(i - 1).text();
            if (!List.of("[", ",", ":", "(", "=", "return").contains(before)) continue;
            int last = closing(words, i + 1);
            // keep chained calls such as .pad(8).centered() with the widget
            while (last >= 0 && last + 3 < words.size() && words.get(last + 1).text().equals(".")
                    && words.get(last + 3).text().equals("(")) {
                last = closing(words, last + 3);
            }
            if (last < 0) continue;
            int from = name.start(), to = words.get(last).end();
            String call = source.substring(from, to);
            found.add(new Wrappable(from, name.end(), List.of(
                new Fix("Wrap with Col", from, to, "Col([" + call + "])"),
                new Fix("Wrap with Row", from, to, "Row([" + call + "])"),
                new Fix("Wrap with Center", from, to, "Center(" + call + ")"),
                new Fix("Wrap with Card", from, to, "Card(" + call + ")"),
                new Fix("Add padding", from, to, call + ".pad(16)"))));
        }
        return found;
    }

    private static int closing(List<Word> words, int open) {
        int depth = 0;
        for (int i = open; i < words.size(); i++) {
            if (words.get(i).opens()) depth++;
            if (words.get(i).closes() && --depth == 0) return i;
        }
        return -1;
    }
}
