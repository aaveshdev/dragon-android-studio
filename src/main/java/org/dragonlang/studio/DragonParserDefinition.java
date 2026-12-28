package org.dragonlang.studio;

import com.intellij.extapi.psi.ASTWrapperPsiElement;
import com.intellij.extapi.psi.PsiFileBase;
import com.intellij.lang.ASTNode;
import com.intellij.lang.ParserDefinition;
import com.intellij.lang.PsiParser;
import com.intellij.lexer.Lexer;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.project.Project;
import com.intellij.psi.FileViewProvider;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IFileElementType;
import com.intellij.psi.tree.TokenSet;
import org.dragonlang.studio.core.Scan;
import org.jetbrains.annotations.NotNull;

/** A flat tree of tokens: the compiler does the real parsing. */
public final class DragonParserDefinition implements ParserDefinition {
    private static final IFileElementType FILE = new IFileElementType(DragonLanguage.INSTANCE);

    @Override public @NotNull Lexer createLexer(Project project) { return new DragonLexer(); }

    @Override
    public @NotNull PsiParser createParser(Project project) {
        return (root, builder) -> {
            var marker = builder.mark();
            while (!builder.eof()) builder.advanceLexer();
            marker.done(root);
            return builder.getTreeBuilt();
        };
    }

    @Override public @NotNull IFileElementType getFileNodeType() { return FILE; }
    @Override public @NotNull TokenSet getWhitespaceTokens() { return TokenSet.create(DragonTokens.of(Scan.Kind.SPACE)); }
    @Override public @NotNull TokenSet getCommentTokens() { return TokenSet.create(DragonTokens.of(Scan.Kind.COMMENT)); }
    @Override public @NotNull TokenSet getStringLiteralElements() { return TokenSet.create(DragonTokens.of(Scan.Kind.STRING)); }
    @Override public @NotNull PsiElement createElement(ASTNode node) { return new ASTWrapperPsiElement(node); }

    @Override
    public @NotNull PsiFile createFile(@NotNull FileViewProvider viewProvider) {
        return new PsiFileBase(viewProvider, DragonLanguage.INSTANCE) {
            @Override public @NotNull FileType getFileType() { return DragonFileType.INSTANCE; }
        };
    }
}
