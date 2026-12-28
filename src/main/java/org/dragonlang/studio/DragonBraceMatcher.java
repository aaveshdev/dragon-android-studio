package org.dragonlang.studio;

import com.intellij.lang.BracePair;
import com.intellij.lang.PairedBraceMatcher;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IElementType;
import org.dragonlang.studio.core.Scan;
import org.jetbrains.annotations.NotNull;

public final class DragonBraceMatcher implements PairedBraceMatcher {
    private static BracePair pair(Scan.Kind open, Scan.Kind close, boolean structural) {
        return new BracePair(DragonTokens.of(open), DragonTokens.of(close), structural);
    }

    @Override
    public BracePair @NotNull [] getPairs() {
        return new BracePair[] {
            pair(Scan.Kind.BRACE, Scan.Kind.CLOSE_BRACE, true),
            pair(Scan.Kind.BRACKET, Scan.Kind.CLOSE_BRACKET, false),
            pair(Scan.Kind.PAREN, Scan.Kind.CLOSE_PAREN, false),
        };
    }

    @Override public boolean isPairedBracesAllowedBeforeType(@NotNull IElementType brace, IElementType next) { return true; }
    @Override public int getCodeConstructStart(PsiFile file, int openingBraceOffset) { return openingBraceOffset; }
}
