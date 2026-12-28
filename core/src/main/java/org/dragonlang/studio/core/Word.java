package org.dragonlang.studio.core;

import java.util.ArrayList;
import java.util.List;

/** The tokens of a source without spaces and comments. */
record Word(Scan.Kind kind, String text, int start, int end) {
    static List<Word> of(String source) { return of(source, source.length()); }

    static List<Word> of(String source, int limit) {
        List<Word> words = new ArrayList<>();
        for (int at = 0; at < limit; ) {
            Scan.Token token = Scan.next(source, at, limit);
            if (token.kind() != Scan.Kind.SPACE && token.kind() != Scan.Kind.COMMENT) {
                words.add(new Word(token.kind(), source.substring(at, token.end()), at, token.end()));
            }
            at = token.end();
        }
        return words;
    }

    boolean is(String other) { return text.equals(other); }

    /** A name of the program's own, also when it is spelled like a type. */
    boolean named() {
        return kind == Scan.Kind.NAME || kind == Scan.Kind.CALL || kind == Scan.Kind.TYPE || kind == Scan.Kind.TYPE_NAME;
    }

    boolean identifier() { return named() || kind == Scan.Kind.KEYWORD; }

    boolean opens() { return kind == Scan.Kind.BRACE || kind == Scan.Kind.BRACKET || kind == Scan.Kind.PAREN; }

    boolean closes() {
        return kind == Scan.Kind.CLOSE_BRACE || kind == Scan.Kind.CLOSE_BRACKET || kind == Scan.Kind.CLOSE_PAREN;
    }

    int depth() { return opens() ? 1 : closes() ? -1 : 0; }

    /** Where the bracket at `open` ends, or the end of the list while it is still being typed. */
    static int closing(List<Word> words, int open) {
        int depth = 0;
        for (int i = open; i < words.size(); i++) {
            depth += words.get(i).depth();
            if (depth == 0) return i;
        }
        return words.size();
    }

    /** Names of the parameters in the list that opens at `open`, without their types and default values. */
    static List<String> parameters(List<Word> words, int open) {
        List<String> names = new ArrayList<>();
        int close = closing(words, open), depth = 0;
        boolean expected = true;
        for (int i = open + 1; i < close; i++) {
            Word w = words.get(i);
            if (depth == 0 && expected && w.identifier()) {
                names.add(w.text());
                expected = false;
            } else if (depth == 0 && w.is(",")) {
                expected = true;
            }
            depth += w.depth();
        }
        return names;
    }

    /** `=` as an assignment, not the start of `==` or `=>`. */
    static boolean assigns(List<Word> words, int at) {
        if (at >= words.size() || !words.get(at).is("=")) return false;
        if (at + 1 == words.size()) return true;
        Word next = words.get(at + 1);
        return next.start() != words.get(at).end() || !next.is("=") && !next.is(">");
    }
}
