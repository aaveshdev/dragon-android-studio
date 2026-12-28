package org.dragonlang.studio;

import com.intellij.ide.IconProvider;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.util.IconLoader;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiDirectory;
import com.intellij.psi.PsiElement;
import javax.swing.Icon;
import org.jetbrains.annotations.NotNull;

/** Shows the Dragon logo on the folder of a Dragon app. */
public final class DragonFolderIcon extends IconProvider implements DumbAware {
    private static final Icon ICON = IconLoader.getIcon("/icons/dragon.svg", DragonFolderIcon.class);

    @Override
    public Icon getIcon(@NotNull PsiElement element, int flags) {
        if (!(element instanceof PsiDirectory directory)) return null;
        VirtualFile folder = directory.getVirtualFile();
        // package.json alone is not enough: Node projects have one as well
        return folder.findChild("package.json") != null && folder.findFileByRelativePath("lib/main.dgn") != null
            ? ICON : null;
    }
}
