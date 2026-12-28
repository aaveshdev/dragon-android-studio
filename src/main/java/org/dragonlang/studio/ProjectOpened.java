package org.dragonlang.studio;

import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;
import org.jetbrains.annotations.NotNull;

public final class ProjectOpened implements StartupActivity, DumbAware {
    @Override
    public void runActivity(@NotNull Project project) {
        project.getService(ProjectErrors.class).start();
    }
}
