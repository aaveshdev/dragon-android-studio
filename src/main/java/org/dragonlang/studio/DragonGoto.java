package org.dragonlang.studio;

import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiManager;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class DragonGoto implements GotoDeclarationHandler {
    @Override
    public PsiElement[] getGotoDeclarationTargets(PsiElement element, int offset, Editor editor) {
        if (element == null || element.getLanguage() != DragonLanguage.INSTANCE) return null;
        VirtualFile file = element.getContainingFile().getVirtualFile();
        if (file == null || !file.isInLocalFileSystem()) return null;
        String name = element.getText();
        List<PsiElement> targets = new ArrayList<>();
        Path appDir = DragonSdk.appDir(Path.of(file.getPath()).getParent());
        for (DragonSdk.Declaration declaration : DragonSdk.declarations(appDir)) {
            if (!declaration.symbol().name().equals(name)) continue;
            VirtualFile other = LocalFileSystem.getInstance().findFileByNioFile(declaration.file());
            if (other == null) continue;
            PsiFile psi = PsiManager.getInstance(element.getProject()).findFile(other);
            if (psi == null) continue;
            PsiElement target = psi.findElementAt(declaration.symbol().offset());
            if (target != null) targets.add(target);
        }
        return targets.isEmpty() ? null : targets.toArray(PsiElement.EMPTY_ARRAY);
    }
}
