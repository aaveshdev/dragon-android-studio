package org.dragonlang.studio;

import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.EditorNotificationPanel;
import com.intellij.ui.EditorNotificationProvider;
import java.nio.file.Path;
import java.util.function.Function;
import javax.swing.JComponent;
import org.dragonlang.studio.core.Packages;
import org.jetbrains.annotations.NotNull;

/** The bar above package.json: get, add and upgrade packages. */
public final class PackageBar implements EditorNotificationProvider, DumbAware {
    @Override
    public Function<? super FileEditor, ? extends JComponent> collectNotificationData(@NotNull Project project, @NotNull VirtualFile file) {
        if (!file.getName().equals("package.json") || !file.isInLocalFileSystem() || file.getParent() == null
                || file.getParent().findFileByRelativePath("lib/main.dgn") == null) return null;
        Path app = Path.of(file.getParent().getPath());
        Document document = FileDocumentManager.getInstance().getDocument(file);
        if (document == null) return null;
        String outdated = Packages.outdated(app, document.getText(), Packages.cache());

        return editor -> {
            EditorNotificationPanel bar = new EditorNotificationPanel(editor, outdated == null
                ? EditorNotificationPanel.Status.Info : EditorNotificationPanel.Status.Warning);
            bar.setText(outdated == null ? "Dragon packages are up to date" : outdated);
            bar.createActionLabel("Get packages (dragon install)", () -> DragonActions.packages(project, app, "install"));
            bar.createActionLabel("Add package...", () -> {
                String name = Messages.showInputDialog(project, "Package name:", "Add Dragon Package", null);
                if (name != null && name.trim().matches("[a-z0-9_]+(@[0-9.]+)?")) DragonActions.packages(project, app, "add", name.trim());
            });
            bar.createActionLabel("Upgrade (dragon update)", () -> DragonActions.packages(project, app, "update"));
            return bar;
        };
    }
}
