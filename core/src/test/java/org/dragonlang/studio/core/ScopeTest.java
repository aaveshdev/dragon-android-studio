package org.dragonlang.studio.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ScopeTest {
    /** The place of `|` in a source. */
    private static Scope.Place at(String marked) {
        int offset = marked.indexOf('|');
        return Scope.at(marked.replace("|", ""), offset);
    }

    private static Set<String> names(String marked) {
        return at(marked).names().stream().map(Scope.Name::name).collect(Collectors.toCollection(TreeSet::new));
    }

    private static String type(String marked, String name) {
        return at(marked).names().stream().filter(n -> n.name().equals(name)).findFirst().orElseThrow().type();
    }

    private static boolean wantsType(String marked) {
        int offset = marked.indexOf('|');
        return Scope.wantsType(marked.replace("|", ""), offset);
    }

    @Test
    void variablesAndParameters() {
        assertEquals(Set.of("a", "x", "y"), names("var a = 1\nfunc f(x: int, y = 2) {\n    |\n}"));
        assertEquals(Set.of("a"), names("var a = 1\nfunc f(x) { var inner = 2 }\n|"));
        assertEquals(Set.of("b"), names("func f(x) { }\nb = 3\n|"));
    }

    @Test
    void loopsLambdasAndCatch() {
        assertEquals(Set.of("item", "items"), names("var items = []\nfor item in items {\n    |\n}"));
        assertEquals(Set.of("key", "value"), names("for (key, value in {}) { | }"));
        assertEquals(Set.of("i"), names("for (var i: int = 0; i < 3; i++) { | }"));
        assertEquals(Set.of("n"), names("list.map((n) => |"));
        assertEquals(Set.of("n", "twice"), names("var go = (n) => {\n    var twice = n * 2\n    |\n}").stream()
            .filter(n -> !n.equals("go")).collect(Collectors.toSet()));
        assertEquals(Set.of("problem"), names("try { } catch (problem) { | }"));
        assertEquals(Set.of("a", "b"), names("var [a, _, b] = f()\n|"));
    }

    @Test
    void comparisonsAreNotVariables() {
        assertEquals(Set.of(), names("if total == 3 { }\n|"));
        assertEquals(Set.of(), names("showln(total == 3, total)\n|"));
    }

    @Test
    void whatAVariableHolds() {
        assertEquals("Ball", type("var b = Ball(1, 2)\n|", "b"));
        assertEquals("Ball", type("var b = new Ball()\n|", "b"));
        assertEquals("Ball", type("func f(b: Ball) { | }", "b"));
        assertEquals("list", type("var l: list[float] = []\n|", "l"));
        assertEquals("list", type("var l = [1, 2]\n|", "l"));
        assertEquals("map", type("var m = {\"a\": 1}\n|", "m"));
        assertEquals("text", type("var s = \"hi\"\n|", "s"));
        assertEquals("", type("var n = \"hi\".split(\"\")\n|", "n"));
        assertEquals("", type("var n = [1, 2][0]\n|", "n"));
        assertEquals("", type("var n = Ball(1).x\n|", "n"));
    }

    @Test
    void fieldsOfAClass() {
        Map<String, Scope.Fields> classes = Scope.classes("""
            class Body { mass: float = 1 }
            class Ball extends Body {
                x: float
                tags = []
                func init(name: str) {
                    this.name = name
                    var local = 1
                }
            }""");
        assertEquals(List.of("x", "tags", "name"), classes.get("Ball").fields().stream().map(Scope.Name::name).toList());
        assertEquals("list", classes.get("Ball").fields().get(1).type());
        assertEquals(List.of("Ball", "Body"), List.copyOf(Scope.family("Ball", classes)));
        assertEquals("Ball", at("class Ball {\n    func move() {\n        if a { | }\n    }\n}").owner());
        assertEquals("", at("class Ball { }\n|").owner());
    }

    @Test
    void familiesThatGoInACircleEnd() {
        assertEquals(2, Scope.family("A", Scope.classes("class A extends B { }\nclass B extends A { }")).size());
    }

    @Test
    void whereATypeBelongs() {
        assertTrue(wantsType("func f(x: |"));
        assertTrue(wantsType("func (x: |"));
        assertTrue(wantsType("func f(x: int, all: list[|"));
        assertTrue(wantsType("func f(x) -> |"));
        assertTrue(wantsType("var x: |"));
        assertTrue(wantsType("class Ball {\n    x: |"));
        assertTrue(wantsType("class Ball extends Body {\n    x: float\n    y: |"));
        assertFalse(wantsType("Text(size: |"));
        assertFalse(wantsType("var m = {a: |"));
        assertFalse(wantsType("var y = a ? b : |"));
        assertFalse(wantsType("if a > |"));
    }

    @Test
    void importsByTheNameInUse() {
        assertEquals(Map.of("math", "math", "t", "time", "home", "pages/home", "json", "json"),
            Scope.imports("import \"math\"\nimport \"time\" as t\nimport \"pages/home\" as *\nimport json\n"));
    }

    @Test
    void partsOfATemplate() {
        assertEquals(List.of("${a}", "${ {\"k\": 1} }"), Scope.holes("`x ${a} \\${no} ${ {\"k\": 1} }`").stream()
            .map(h -> "`x ${a} \\${no} ${ {\"k\": 1} }`".substring(h[0], h[1])).toList());
        assertEquals(0, Scope.holes("\"${a}\"").size());
        assertEquals(0, Scope.holes("`${open").size());
    }
}
