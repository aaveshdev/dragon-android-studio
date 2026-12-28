package org.dragonlang.studio.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProjectTest {
    private static final Path FILE = Path.of("a.dgn"), OUT = Path.of("out");

    @Test
    void singleFiles() {
        assertEquals(List.of("-c", "a.dgn", "-o", "out"), Single.arguments("import \"math\"\nshowln(1)", FILE, OUT, false));
        assertEquals(List.of("-c", "a.dgn", "-o", "out", "--target", "linux-x64"), Single.arguments("", FILE, OUT, true));
        assertNull(Single.arguments("import \"dragon/ui\" as *", FILE, OUT, false));
        assertNull(Single.arguments("import \"arduino\"\nimport \"board.h\"", FILE, OUT, false));
        assertNull(Single.arguments("import \"hw\"", FILE, OUT, false));
        assertFalse(Single.isApp(null));
    }

    @Test
    void declarations() {
        List<Symbols.Symbol> all = Symbols.of("var score: int = 0\nconst MAX = 5\nLIMIT = 3\nasync func load(url: str) -> str { }\nif a == 1 { }");
        assertEquals(List.of("score", "MAX", "LIMIT", "load"), all.stream().map(Symbols.Symbol::name).toList());
        assertEquals("url: str", all.get(3).params());
    }

    @Test
    void compilerReport() {
        List<Problems.Problem> found = Problems.parse("error: unknown name 'foo'\n --> a.dgn:3:5\n  |\n3 |     foo\n  |     ^^^\n  = help: check the spelling\n");
        assertEquals(1, found.size());
        assertEquals(new Problems.Problem(true, "unknown name 'foo'", "a.dgn", 3, 5, 3, "check the spelling"), found.get(0));
    }

    @Test
    void builtInModules() {
        assertTrue(Language.modules().containsAll(List.of("math", "gpu", "js", "sqlite", "thread")));
        assertFalse(Language.modules().contains("http"));
        assertEquals("x", Language.module("math").stream().filter(e -> e.name().equals("sqrt")).findFirst().orElseThrow().params());
        assertNull(Language.functions().stream().filter(e -> e.name().equals("PI")).findFirst().orElseThrow().params());
        for (String word : Scan.TYPES) assertTrue(Language.types().stream().anyMatch(e -> e.name().equals(word)), word);
        List<String> offered = Imports.options(null, null, FILE).stream().map(Imports.Option::path).toList();
        assertTrue(offered.contains("gpu") && offered.contains("dragon/ui"));
    }

    @Test
    void formattingKeepsTypes() {
        assertEquals("class Ball {\n    x: float\n    func move(t: float) -> float {\n        return this.x * 1e-5\n    }\n}\n",
            Format.apply("class Ball {\nx: float\nfunc move(t: float) -> float {\nreturn this.x * 1e-5\n}\n}\n"));
    }

    @Test
    void wrappingAWidget() {
        List<Fixes.Wrappable> found = Fixes.wrappers("body: Text(\"a\").pad(4)");
        assertEquals(1, found.size());
        assertEquals("Col([Text(\"a\").pad(4)])", found.get(0).fixes().get(0).replacement());
    }
}
