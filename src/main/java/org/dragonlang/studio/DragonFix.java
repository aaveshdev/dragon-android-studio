package org.dragonlang.studio;

import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiFile;
import org.dragonlang.studio.core.Fixes;
import org.jetbrains.annotations.NotNull;

final class DragonFix implements IntentionAction {
    private final Fixes.Fix fix;
    private final String expected;

    DragonFix(Fixes.Fix fix, String source) {
        this.fix = fix;
        this.expected = source.substring(fix.start(), fix.end());
    }

    @Override public @NotNull String getText() { return fix.title(); }
    @Override public @NotNull String getFamilyName() { return "Dragon"; }
    @Override public boolean startInWriteAction() { return true; }

    @Override
    public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) {
        if (editor == null || fix.end() > editor.getDocument().getTextLength()) return false;
        // the text may have changed since the fix was worked out
        return editor.getDocument().getCharsSequence().subSequence(fix.start(), fix.end()).toString().equals(expected);
    }

    @Override
    public void invoke(@NotNull Project project, Editor editor, PsiFile file) {
        editor.getDocument().replaceString(fix.start(), fix.end(), fix.replacement());
    }
}
