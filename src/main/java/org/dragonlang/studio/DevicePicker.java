package org.dragonlang.studio;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.DataContext;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.actionSystem.ex.ComboBoxAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.SystemInfo;
import java.nio.file.Path;
import javax.swing.JComponent;
import org.dragonlang.studio.core.Devices;
import org.jetbrains.annotations.NotNull;

/** The device list in the toolbar. */
public final class DevicePicker extends ComboBoxAction {
    @Override public @NotNull ActionUpdateThread getActionUpdateThread() { return ActionUpdateThread.BGT; }

    @Override
    public void update(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        Path dir = project == null ? null : DragonActions.appDir(event);
        event.getPresentation().setEnabledAndVisible(dir != null);
        if (dir == null) return;
        DeviceList.refreshSoon(dir);
        event.getPresentation().setText(DeviceList.label(DeviceList.target(project)), false);
    }

    private static AnAction item(String text, Runnable action) {
        AnAction item = new AnAction() {
            @Override public void actionPerformed(@NotNull AnActionEvent event) { action.run(); }
        };
        item.getTemplatePresentation().setText(text, false);
        return item;
    }

    @Override
    protected @NotNull DefaultActionGroup createPopupActionGroup(@NotNull JComponent button, @NotNull DataContext context) {
        DefaultActionGroup group = new DefaultActionGroup();
        Project project = CommonDataKeys.PROJECT.getData(context);
        if (project == null) return group;
        for (Devices.Device device : DeviceList.connected()) {
            group.add(item(device.label(), () -> DeviceList.choose(project, "android:" + device.serial())));
        }
        group.addSeparator();
        if (SystemInfo.isWindows) group.add(item("Windows", () -> DeviceList.choose(project, DeviceList.WINDOWS)));
        if (SystemInfo.isLinux) group.add(item("Linux", () -> DeviceList.choose(project, DeviceList.LINUX)));
        group.add(item("Browser preview", () -> DeviceList.choose(project, DeviceList.WEB)));
        if (!DeviceList.emulators().isEmpty()) {
            group.addSeparator("Start an emulator");
            for (String name : DeviceList.emulators()) group.add(item(name, () -> DeviceList.startEmulator(name)));
        }
        return group;
    }
}
