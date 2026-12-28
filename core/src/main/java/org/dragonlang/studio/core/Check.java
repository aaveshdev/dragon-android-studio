package org.dragonlang.studio.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks calls against what is declared: unknown or repeated argument names, too many arguments.
 * It stays silent whenever it cannot be sure which declaration a call means.
 */
public final class Check {
    public record Problem(int start, int end, String message) {}

    private Check() {}

    /** Parameter names in order, or null when the list cannot be read reliably. */
    private static List<String> parameters(String params) {
        List<String> names = new ArrayList<>();
        List<Word> words = Word.of(params);
        int level = 0;
        boolean expectName = true;
        for (Word w : words) {
            if (level == 0 && expectName) {
                if (!w.identifier()) return null;
                names.add(w.text());
                expectName = false;
            } else if (level == 0 && w.text().equals(",")) {
                expectName = true;
            }
            level += w.depth();
        }
        return names;
    }

    /** `others` are the declarations of every other file; the current file is read from `source`. */
    public static List<Problem> run(String source, List<Symbols.Symbol> others) {
        List<Symbols.Symbol> all = new ArrayList<>(others);
        all.addAll(Symbols.of(source));
        Set<String> classes = new HashSet<>();
        Map<String, Set<String>> declared = new LinkedHashMap<>();
        for (Symbols.Symbol s : all) {
            if (s.kind().equals("value")) continue;
            if (s.kind().equals("class")) classes.add(s.name());
            String key = s.kind().equals("method") ? s.owner() + "." + s.name() : s.name();
            declared.computeIfAbsent(key, k -> new HashSet<>()).add(s.params() == null ? "?" : s.params());
        }

        List<Word> words = Word.of(source);
        Set<String> local = new HashSet<>();        // names this file also uses for values or parameters
        for (int i = 0; i < words.size(); i++) {
            Word w = words.get(i);
            // a name after ':' is the type of what is being declared
            boolean type = i > 0 && words.get(i - 1).is(":");
            if (!type && w.identifier() && i + 1 < words.size() && words.get(i + 1).is("=")) local.add(w.text());
            if (w.text().equals("func")) {
                int j = i + 1;
                while (j < words.size() && !words.get(j).text().equals("(")) j++;
                if (j < words.size()) local.addAll(Word.parameters(words, j));
            }
        }

        List<Problem> problems = new ArrayList<>();
        for (int i = 0; i + 1 < words.size(); i++) {
            Word name = words.get(i);
            if (!name.identifier() || name.kind() == Scan.Kind.KEYWORD || !words.get(i + 1).text().equals("(")) continue;
            String before = i > 0 ? words.get(i - 1).text() : "";
            if (before.equals("func") || before.equals("class")) continue;
            String key = name.text();
            if (before.equals(".")) {
                if (i < 2 || !classes.contains(words.get(i - 2).text()) || i > 2 && words.get(i - 3).text().equals(".")) continue;
                key = words.get(i - 2).text() + "." + name.text();
            } else if (local.contains(key)) {
                continue;
            }
            Set<String> forms = declared.get(key);
            if (forms == null || forms.size() != 1) continue;
            String params = forms.iterator().next();
            List<String> names = params.equals("?") ? null : parameters(params);
            if (names == null) continue;

            Set<String> given = new HashSet<>();
            int level = 0, positional = 0;
            boolean startOfArgument = true;
            for (int j = i + 2; j < words.size(); j++) {
                Word w = words.get(j);
                if (level == 0 && w.text().equals(")")) break;
                if (level == 0 && w.text().equals(",")) {
                    startOfArgument = true;
                    continue;
                }
                if (level == 0 && startOfArgument) {
                    startOfArgument = false;
                    if (w.identifier() && j + 1 < words.size() && words.get(j + 1).text().equals(":")) {
                        int index = names.indexOf(w.text());
                        if (index < 0) {
                            problems.add(new Problem(w.start(), w.end(), key + " has no argument named '" + w.text() + "'" + suggest(w.text(), names)));
                        } else if (!given.add(w.text()) || index < positional) {
                            problems.add(new Problem(w.start(), w.end(), "argument '" + w.text() + "' is given twice"));
                        }
                    } else if (++positional > names.size()) {
                        problems.add(new Problem(w.start(), w.end(), key + " takes " + (names.isEmpty() ? "no arguments" : "at most " + names.size() + (names.size() == 1 ? " argument" : " arguments"))));
                        break;
                    }
                }
                level += w.depth();
                if (level < 0) break;
            }
        }
        return problems;
    }

    private static String suggest(String wrong, List<String> names) {
        String best = null;
        int closest = 3;
        for (String name : names) {
            int d = distance(wrong, name);
            if (d < closest) {
                closest = d;
                best = name;
            }
        }
        return best == null ? "" : ". Did you mean '" + best + "'?";
    }

    private static int distance(String a, String b) {
        int[] row = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) row[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int diagonal = row[0];
            row[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int next = Math.min(Math.min(row[j] + 1, row[j - 1] + 1), diagonal + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                diagonal = row[j];
                row[j] = next;
            }
        }
        return row[b.length()];
    }
}
