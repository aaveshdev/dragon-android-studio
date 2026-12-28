package org.dragonlang.studio.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class CheckTest {
    private static List<String> problems(String source) {
        return Check.run(source, List.of()).stream().map(Check.Problem::message).toList();
    }

    @Test
    void callsOfTypedFunctions() {
        String area = "func area(w: float, h: float = 2) -> float { return w * h }\n";
        assertEquals(List.of(), problems(area + "area(1)\narea(w: 1, h: 2)"));
        assertEquals(List.of("area takes at most 2 arguments"), problems(area + "area(1, 2, 3)"));
        assertEquals(List.of("area has no argument named 'width'"), problems(area + "area(width: 2)"));
    }

    @Test
    void aClassUsedAsATypeIsStillChecked() {
        String ball = "class Ball {\n    func init(x: float) { this.x = x }\n}\n";
        List<String> tooMany = List.of("Ball takes at most 1 argument");
        assertEquals(tooMany, problems(ball + "func hit(b: Ball) { }\nBall(1, 2)"));
        assertEquals(tooMany, problems(ball + "var b: Ball = Ball(1, 2)"));
        assertEquals(tooMany, problems(ball + "func all(b: list[Ball] = null) { }\nBall(1, 2)"));
    }

    @Test
    void silentWhenANameMeansSomethingElse() {
        String f = "func f(a) { return a }\n";
        assertEquals(List.of(), problems(f + "func g(f) { return f(1, 2) }"));
        assertEquals(List.of(), problems(f + "var f = other\nf(1, 2)"));
        assertEquals(List.of(), problems("func sum(...n) { return n.sum() }\nsum(1, 2, 3)"));
    }
}
