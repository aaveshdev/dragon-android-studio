package org.dragonlang.studio;

import com.intellij.lexer.LexerBase;
import com.intellij.psi.tree.IElementType;
import org.dragonlang.studio.core.Scan;
import org.jetbrains.annotations.NotNull;

public final class DragonLexer extends LexerBase {
    private CharSequence buffer = "";
    private int limit;
    private int start;
    private Scan.Token token;

    @Override
    public void start(@NotNull CharSequence text, int startOffset, int endOffset, int initialState) {
        buffer = text;
        limit = endOffset;
        start = startOffset;
        read();
    }

    private void read() {
        token = start < limit ? Scan.next(buffer, start, limit) : null;
    }

    @Override public int getState() { return 0; }
    @Override public IElementType getTokenType() { return token == null ? null : DragonTokens.of(token.kind()); }
    @Override public int getTokenStart() { return start; }
    @Override public int getTokenEnd() { return token == null ? start : token.end(); }

    @Override
    public void advance() {
        start = getTokenEnd();
        read();
    }

    @Override public @NotNull CharSequence getBufferSequence() { return buffer; }
    @Override public int getBufferEnd() { return limit; }
}
