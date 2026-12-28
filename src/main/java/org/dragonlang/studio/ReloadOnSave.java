package org.dragonlang.studio;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.actionSystem.ActionManager;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.AnActionResult;
import com.intellij.openapi.actionSystem.ex.AnActionListener;
import com.intellij.openapi.project.Project;
import java.nio.file.Path;
import org.jetbrains.annotations.NotNull;

/** Ctrl+S reloads the running app. */
public final class ReloadOnSave implements AnActionListener {
    static final String KEY = "org.dragonlang.reloadOnSave";

    static boolean enabled() {
        return PropertiesComponent.getInstance().getBoolean(KEY, true);
    }

    @Override
    public void afterActionPerformed(@NotNull AnAction action, @NotNull AnActionEvent event, @NotNull AnActionResult result) {
        if (!"SaveAll".equals(ActionManager.getInstance().getId(action)) || !enabled()) return;
        Project project = event.getProject();
        if (project == null) return;
        Path dir = DragonActions.appDir(event);
        if (dir != null && DragonSdk.executable() != null) DragonActions.push(project, dir, true, true);
    }
}
