package org.dragonlang.studio;

import com.intellij.codeInsight.AutoPopupController;
import com.intellij.codeInsight.completion.CompletionConfidence;
import com.intellij.codeInsight.editorActions.TypedHandlerDelegate;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.util.ThreeState;
import org.dragonlang.studio.core.Imports;
import org.jetbrains.annotations.NotNull;

/** Opens the list by itself on an import line. */
public final class ImportPopup extends TypedHandlerDelegate {
    @Override
    public @NotNull Result checkAutoPopup(char typed, @NotNull Project project, @NotNull Editor editor, @NotNull PsiFile file) {
        if (file.getFileType() != DragonFileType.INSTANCE || "\"/: ".indexOf(typed) < 0) return Result.CONTINUE;
        int offset = editor.getCaretModel().getOffset();
        CharSequence text = editor.getDocument().getCharsSequence();
        // the character is not in the document yet
        String after = text.subSequence(0, offset).toString() + typed;
        if (Imports.spot(after, after.length()) == null) return Result.CONTINUE;
        AutoPopupController.getInstance(project).scheduleAutoPopup(editor);
        return Result.STOP;
    }

    /** By default no list opens inside a string; on an import line it should. */
    public static final class InImports extends CompletionConfidence {
        @Override
        public @NotNull ThreeState shouldSkipAutopopup(@NotNull PsiElement element, @NotNull PsiFile file, int offset) {
            CharSequence text = file.getViewProvider().getContents();
            return offset <= text.length() && Imports.spot(text, offset) != null ? ThreeState.NO : ThreeState.UNSURE;
        }
    }
}
