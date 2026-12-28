package org.dragonlang.studio.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ScanTest {
    private static String kinds(String source) {
        return Word.of(source).stream().map(w -> w.kind() + ":" + w.text()).collect(Collectors.joining(" "));
    }

    private static String typed(String source) {
        return Word.of(source).stream().filter(w -> w.kind() == Scan.Kind.TYPE_NAME).map(Word::text).collect(Collectors.joining(" "));
    }

    @Test
    void typesAreKnownByTheirPlace() {
        assertEquals("float list int bool", typed("func area(w: float, all: list[int]) -> bool { }"));
        assertEquals("float list", typed("class Ball {\n    x: float\n    near: list[Ball]\n}"));
        assertEquals("map", typed("var ages:map = {}"));
    }

    @Test
    void theSameWordsAreOrdinaryNamesElsewhere() {
        assertEquals("", typed("var n = int(\"5\") + float(2)\nitems.map(f)\nvar list = [1]\nshowln(list[0], map)"));
    }

    @Test
    void numbersWithExponentsStayWhole() {
        assertEquals("NUMBER:1e-5 OPERATOR:+ NUMBER:2.5E+3", kinds("1e-5+2.5E+3"));
        assertEquals("NUMBER:0xFE OPERATOR:- NUMBER:1", kinds("0xFE-1"));
        assertEquals("NUMBER:3 OPERATOR:- NUMBER:1", kinds("3-1"));
    }

    @Test
    void everyCharacterBelongsToOneToken() {
        String source = "// note\nvar a = `x ${b + 1} y` /* c */ ?? 'q' \"open\nfunc f(x: int) => x";
        StringBuilder all = new StringBuilder();
        for (int at = 0; at < source.length(); ) {
            int end = Scan.next(source, at, source.length()).end();
            all.append(source, at, end);
            at = end;
        }
        assertEquals(source, all.toString());
    }
}
