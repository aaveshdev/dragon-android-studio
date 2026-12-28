package org.dragonlang.studio.core;

import java.util.Set;

/** Splits Dragon source into tokens. Every character belongs to exactly one token. */
public final class Scan {
    public enum Kind { SPACE, COMMENT, STRING, NUMBER, KEYWORD, TYPE, TYPE_NAME, CALL, NAME, BRACE, BRACKET, PAREN, CLOSE_BRACE, CLOSE_BRACKET, CLOSE_PAREN, OPERATOR }

    public static final Set<String> KEYWORDS = Set.of(
        "func", "class", "if", "elif", "else", "while", "return", "True", "False", "null", "and", "or", "not", "for",
        "in", "switch", "case", "default", "break", "continue", "import", "as", "try", "catch", "finally", "raise",
        "do", "new", "extends", "this", "super", "const", "var", "async", "await");

    /** Types the language knows. They are ordinary names anywhere else, so only their place tells them apart. */
    public static final Set<String> TYPES = Set.of("int", "float", "str", "bool", "list", "map", "number");

    public record Token(Kind kind, int end) {}

    public static Token next(CharSequence text, int start, int limit) {
        char c = text.charAt(start);
        int i = start + 1;
        if (Character.isWhitespace(c)) {
            while (i < limit && Character.isWhitespace(text.charAt(i))) i++;
            return new Token(Kind.SPACE, i);
        }
        if (c == '/' && i < limit && text.charAt(i) == '/') {
            while (i < limit && text.charAt(i) != '\n') i++;
            return new Token(Kind.COMMENT, i);
        }
        if (c == '/' && i < limit && text.charAt(i) == '*') {
            i++;
            while (i + 1 < limit && !(text.charAt(i) == '*' && text.charAt(i + 1) == '/')) i++;
            return new Token(Kind.COMMENT, Math.min(i + 2, limit));
        }
        boolean raw = c == 'r' && i < limit && (text.charAt(i) == '"' || text.charAt(i) == '\'');
        if (c == '"' || c == '\'' || c == '`' || raw) {
            char quote = raw ? text.charAt(i++) : c;
            // only backtick and raw strings are meant to span lines
            while (i < limit && text.charAt(i) != quote && (raw || quote == '`' || text.charAt(i) != '\n')) {
                i += !raw && text.charAt(i) == '\\' && i + 1 < limit ? 2 : 1;
            }
            return new Token(Kind.STRING, i < limit && text.charAt(i) == quote ? i + 1 : i);
        }
        if (Character.isDigit(c)) {
            boolean hex = c == '0' && i < limit && (text.charAt(i) == 'x' || text.charAt(i) == 'X');
            while (i < limit && (Character.isLetterOrDigit(text.charAt(i)) || text.charAt(i) == '_'
                    || !hex && (text.charAt(i) == '-' || text.charAt(i) == '+') && (text.charAt(i - 1) == 'e' || text.charAt(i - 1) == 'E')
                        && i + 1 < limit && Character.isDigit(text.charAt(i + 1))
                    || (text.charAt(i) == '.' && i + 1 < limit && Character.isDigit(text.charAt(i + 1))))) i++;
            return new Token(Kind.NUMBER, i);
        }
        if (Character.isLetter(c) || c == '_') {
            while (i < limit && (Character.isLetterOrDigit(text.charAt(i)) || text.charAt(i) == '_')) i++;
            String word = text.subSequence(start, i).toString();
            if (KEYWORDS.contains(word)) return new Token(Kind.KEYWORD, i);
            if (TYPES.contains(word) && isType(text, start, i, limit)) return new Token(Kind.TYPE_NAME, i);
            if (Character.isUpperCase(c)) return new Token(Kind.TYPE, i);
            return new Token(i < limit && text.charAt(i) == '(' ? Kind.CALL : Kind.NAME, i);
        }
        Kind kind = switch (c) {
            case '{' -> Kind.BRACE;
            case '}' -> Kind.CLOSE_BRACE;
            case '[' -> Kind.BRACKET;
            case ']' -> Kind.CLOSE_BRACKET;
            case '(' -> Kind.PAREN;
            case ')' -> Kind.CLOSE_PAREN;
            default -> Kind.OPERATOR;
        };
        return new Token(kind, i);
    }

    /** After `:`, after `->`, or inside `list[...]`. */
    private static boolean isType(CharSequence text, int start, int end, int limit) {
        if (end < limit && text.charAt(end) == '(') return false;
        int before = back(text, start);
        if (before < 0) return false;
        char c = text.charAt(before);
        if (c == ':') return true;
        if (c == '>') return before > 0 && text.charAt(before - 1) == '-';
        if (c != '[') return false;
        int open = back(text, before);
        return open >= 3 && text.subSequence(open - 3, open + 1).toString().equals("list")
            && isType(text, open - 3, open + 1, limit);
    }

    private static int back(CharSequence text, int from) {
        int i = from - 1;
        while (i >= 0 && (text.charAt(i) == ' ' || text.charAt(i) == '\t')) i--;
        return i;
    }
}
