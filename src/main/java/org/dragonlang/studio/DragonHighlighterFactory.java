package org.dragonlang.studio;

import com.intellij.lexer.Lexer;
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors;
import com.intellij.openapi.editor.colors.TextAttributesKey;
import com.intellij.openapi.fileTypes.SyntaxHighlighter;
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase;
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.tree.IElementType;
import org.dragonlang.studio.core.Scan;
import org.jetbrains.annotations.NotNull;

public final class DragonHighlighterFactory extends SyntaxHighlighterFactory {
    private static TextAttributesKey[] key(String name, TextAttributesKey base) {
        return new TextAttributesKey[] { TextAttributesKey.createTextAttributesKey("DRAGON_" + name, base) };
    }

    private static final TextAttributesKey[] NONE = new TextAttributesKey[0];
    private static final TextAttributesKey[] KEYWORD = key("KEYWORD", DefaultLanguageHighlighterColors.KEYWORD);
    private static final TextAttributesKey[] COMMENT = key("COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT);
    private static final TextAttributesKey[] STRING = key("STRING", DefaultLanguageHighlighterColors.STRING);
    private static final TextAttributesKey[] NUMBER = key("NUMBER", DefaultLanguageHighlighterColors.NUMBER);
    private static final TextAttributesKey[] TYPE = key("TYPE", DefaultLanguageHighlighterColors.CLASS_NAME);
    private static final TextAttributesKey[] BUILT_IN_TYPE = key("BUILT_IN_TYPE", DefaultLanguageHighlighterColors.KEYWORD);
    private static final TextAttributesKey[] CALL = key("CALL", DefaultLanguageHighlighterColors.FUNCTION_CALL);

    /** The parts of a text in backticks that are code. */
    static final TextAttributesKey TEMPLATE = key("TEMPLATE", DefaultLanguageHighlighterColors.VALID_STRING_ESCAPE)[0];

    @Override
    public @NotNull SyntaxHighlighter getSyntaxHighlighter(Project project, VirtualFile file) {
        return new SyntaxHighlighterBase() {
            @Override public @NotNull Lexer getHighlightingLexer() { return new DragonLexer(); }

            @Override
            public TextAttributesKey @NotNull [] getTokenHighlights(IElementType type) {
                if (type == DragonTokens.of(Scan.Kind.KEYWORD)) return KEYWORD;
                if (type == DragonTokens.of(Scan.Kind.COMMENT)) return COMMENT;
                if (type == DragonTokens.of(Scan.Kind.STRING)) return STRING;
                if (type == DragonTokens.of(Scan.Kind.NUMBER)) return NUMBER;
                if (type == DragonTokens.of(Scan.Kind.TYPE)) return TYPE;
                if (type == DragonTokens.of(Scan.Kind.TYPE_NAME)) return BUILT_IN_TYPE;
                if (type == DragonTokens.of(Scan.Kind.CALL)) return CALL;
                return NONE;
            }
        };
    }
}
