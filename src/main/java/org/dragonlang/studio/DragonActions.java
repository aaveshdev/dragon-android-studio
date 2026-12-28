package org.dragonlang.studio;

import com.intellij.ui.EditorNotifications;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.RunContentExecutor;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.filters.Filter;
import com.intellij.execution.filters.OpenFileHyperlinkInfo;
import com.intellij.execution.process.KillableProcessHandler;
import com.intellij.ide.impl.ProjectUtil;
import com.intellij.execution.process.CapturingProcessHandler;
import com.intellij.execution.process.ProcessOutput;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.dragonlang.studio.core.Devices;
import org.dragonlang.studio.core.Problems;
import org.dragonlang.studio.core.HotPush;
import com.intellij.openapi.wm.WindowManager;
import com.intellij.openapi.wm.StatusBar;
import org.jetbrains.annotations.NotNull;

public final class DragonActions {
    private DragonActions() {}

    private static void error(Project project, String message) {
        Messages.showErrorDialog(project, message, "Dragon");
    }

    /** The Dragon app that the open file, or else the project, belongs to. */
    static Path appDir(AnActionEvent event) {
        VirtualFile file = event.getData(CommonDataKeys.VIRTUAL_FILE);
        if (file != null && file.isInLocalFileSystem()) {
            Path dir = DragonSdk.appDir(file.isDirectory() ? Path.of(file.getPath()) : Path.of(file.getPath()).getParent());
            if (dir != null) return dir;
        }
        Project project = event.getProject();
        if (project == null || project.getBasePath() == null) return null;
        return DragonSdk.appDir(Path.of(project.getBasePath()));
    }

    /** Runs a program in the Run window, where error locations can be clicked. */
    private static void run(Project project, Path dir, String title, List<String> command, Runnable after) {
        run(project, dir, title, command, Map.of(), after);
    }

    private static void run(Project project, Path dir, String title, List<String> command, Map<String, String> variables, Runnable after) {
        FileDocumentManager.getInstance().saveAllDocuments();
        try {
            GeneralCommandLine line = new GeneralCommandLine(command).withWorkDirectory(dir.toFile()).withCharset(StandardCharsets.UTF_8)
                .withEnvironment(variables);
            RunContentExecutor executor = new RunContentExecutor(project, new KillableProcessHandler(line))
                .withTitle(title)
                .withFilter(links(project, dir));
            if (after != null) executor.withAfterCompletion(after);
            executor.run();
        } catch (ExecutionException e) {
            if (after != null) after.run();
            error(project, e.getMessage());
        }
    }

    /** dragon install, add or update, then show what changed on disk. */
    static void packages(Project project, Path dir, String... arguments) {
        String executable = DragonSdk.executable();
        if (executable == null) {
            error(project, DragonSdk.NOT_FOUND);
            return;
        }
        List<String> command = new ArrayList<>();
        command.add(executable);
        command.addAll(List.of(arguments));
        run(project, dir, "Dragon Packages", command, () -> ApplicationManager.getApplication().invokeLater(() -> {
            VirtualFileManager.getInstance().asyncRefresh(() -> EditorNotifications.getInstance(project).updateAllNotifications());
        }));
    }

    private static Filter links(Project project, Path dir) {
        return (line, total) -> {
            Matcher m = Problems.LOCATION.matcher(line.stripTrailing());
            if (!m.find()) return null;
            Path path = Path.of(m.group(1).trim());
            if (!path.isAbsolute()) path = dir.resolve(path);
            VirtualFile file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path);
            if (file == null) return null;
            int lineStart = total - line.length();
            return new Filter.Result(lineStart + m.start(1), lineStart + m.end(3),
                new OpenFileHyperlinkInfo(project, file, Integer.parseInt(m.group(2)) - 1, Integer.parseInt(m.group(3)) - 1));
        };
    }

    abstract static class Base extends AnAction {
        @Override public @NotNull ActionUpdateThread getActionUpdateThread() { return ActionUpdateThread.BGT; }

        @Override
        public void update(@NotNull AnActionEvent event) {
            event.getPresentation().setEnabledAndVisible(event.getProject() != null && appDir(event) != null);
        }
    }

    abstract static class Command extends Base {
        private final String title;
        private final String[] arguments;

        Command(String title, String... arguments) {
            this.title = title;
            this.arguments = arguments;
        }

        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            Project project = event.getProject();
            String executable = DragonSdk.executable();
            if (executable == null) {
                error(project, DragonSdk.NOT_FOUND);
                return;
            }
            List<String> command = new ArrayList<>();
            command.add(executable);
            command.addAll(List.of(arguments));
            run(project, appDir(event), title, command, null);
        }
    }

    /** What is happening to one app: a full build in progress, a reload in progress, what it last received. */
    private static final class Session {
        volatile boolean building;
        volatile boolean reloading;
        volatile boolean again;
        volatile String sent = "";
    }

    private static final Map<Path, Session> SESSIONS = new ConcurrentHashMap<>();

    private static Session session(Path dir) {
        return SESSIONS.computeIfAbsent(dir, d -> new Session());
    }

    /** Builds, installs and starts the app on the device chosen in the toolbar. */
    public static final class Run extends Base {
        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            Project project = event.getProject();
            String executable = DragonSdk.executable();
            Path dir = appDir(event);
            if (executable == null) {
                error(project, DragonSdk.NOT_FOUND);
                return;
            }
            String target = DeviceList.target(project);
            if (target.equals(DeviceList.WEB)) {
                run(project, dir, "Dragon Preview", List.of(executable, "preview", "--open"), null);
            } else if (target.equals(DeviceList.WINDOWS) || target.equals(DeviceList.LINUX)) {
                run(project, dir, "Dragon " + DeviceList.label(target), List.of(executable, "run", "--platform", target), null);
            } else {
                Session session = session(dir);
                FileDocumentManager.getInstance().saveAllDocuments();
                session.building = true;
                session.sent = Devices.fingerprint(dir);
                run(project, dir, "Dragon Android", List.of(executable, "run", "--platform", "android"),
                    Map.of("ANDROID_SERIAL", target.substring("android:".length())), () -> session.building = false);
            }
        }
    }

    private static void notify(Project project, String message) {
        String text = StringUtil.escapeXmlEntities(message.strip()).replace("\n", "<br>");
        NotificationGroupManager.getInstance().getNotificationGroup("Dragon")
            .createNotification("Dragon hot reload", text, NotificationType.ERROR)
            .notify(project);
    }

    /**
     * Sends the current code to the chosen device. A reload from saving does nothing unless
     * the app is open there and a source changed.
     */
    static void push(Project project, Path dir, boolean keepState, boolean fromSave) {
        String executable = DragonSdk.executable();
        Session session = session(dir);
        if (executable == null || session.building) return;
        if (session.reloading) {
            session.again |= fromSave;
            return;
        }
        session.reloading = true;
        FileDocumentManager.getInstance().saveAllDocuments();
        ProgressManager.getInstance().run(new Task.Backgroundable(project, keepState ? "Hot reload" : "Hot restart", false) {
            private String done;
            private String failure;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                DeviceList.refreshNow(dir);
                String target = DeviceList.target(project);
                if (!target.startsWith("android:")) {
                    failure = "Hot reload works on an Android device or emulator. Choose one in the toolbar.";
                    return;
                }
                String serial = target.substring("android:".length());
                String now = Devices.fingerprint(dir);
                if (fromSave && (now.equals(session.sent) || !isOpen(dir, serial))) return;
                try {
                    done = new HotPush(DragonActions::capture, executable, DeviceList.adb(), dir).push(serial, keepState);
                    session.sent = now;
                } catch (HotPush.Failed e) {
                    failure = e.getMessage();
                }
            }

            @Override
            public void onSuccess() {
                if (failure != null) {
                    // saving must never interrupt typing with a dialog, or complain about other targets
                    if (!fromSave) error(project, failure);
                    else if (DeviceList.target(project).startsWith("android:")) DragonActions.notify(project, failure);
                } else if (done != null) {
                    StatusBar bar = WindowManager.getInstance().getStatusBar(project);
                    if (bar != null) bar.setInfo("Dragon: " + done);
                }
            }

            @Override
            public void onFinished() {
                session.reloading = false;
                if (session.again) {
                    session.again = false;
                    DragonActions.push(project, dir, true, true);
                }
            }
        });
    }

    static String packageId(Path dir) {
        try {
            Matcher m = PACKAGE.matcher(Files.readString(dir.resolve("package.json")));
            return m.find() ? m.group(1) : null;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    private static boolean isOpen(Path dir, String serial) {
        String id = packageId(dir);
        if (id == null) return false;
        HotPush.Result result = capture(dir, List.of(DeviceList.adb(), "-s", serial, "shell", "pidof", id));
        return result.code() == 0 && !result.output().isBlank();
    }

    private static final Pattern PACKAGE = Pattern.compile("\"package\"\\s*:\\s*\"([A-Za-z0-9_.]+)\"");

    public static final class RunWindows extends Command {
        public RunWindows() { super("Dragon Windows", "run", "--platform", "windows"); }
    }

    public static final class RunLinux extends Command {
        public RunLinux() { super("Dragon Linux", "run", "--platform", "linux"); }
    }

    /** Runs the file in the editor, or the one chosen in the project, as a program of its own. */
    public static final class RunFile extends AnAction {
        @Override public @NotNull ActionUpdateThread getActionUpdateThread() { return ActionUpdateThread.BGT; }

        private static VirtualFile file(AnActionEvent event) {
            VirtualFile file = event.getData(CommonDataKeys.VIRTUAL_FILE);
            return file != null && file.isInLocalFileSystem() && "dgn".equals(file.getExtension()) ? file : null;
        }

        @Override
        public void update(@NotNull AnActionEvent event) {
            VirtualFile file = file(event);
            event.getPresentation().setEnabledAndVisible(event.getProject() != null && file != null);
            if (file != null) event.getPresentation().setText("Run '" + file.getName() + "'", false);
        }

        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            Project project = event.getProject();
            VirtualFile file = file(event);
            String executable = DragonSdk.executable();
            if (file == null) return;
            if (executable == null) {
                error(project, DragonSdk.NOT_FOUND);
                return;
            }
            Path path = Path.of(file.getPath());
            run(project, path.getParent(), "Dragon " + file.getName(), List.of(executable, path.toString()), null);
        }
    }

    public static final class Preview extends Command {
        public Preview() { super("Dragon Preview", "preview", "--open"); }
    }

    public static final class Release extends Command {
        public Release() { super("Dragon Release", "build", "--platform", "android", "--release"); }
    }

    public static final class Keystore extends Command {
        public Keystore() { super("Dragon Keystore", "keystore"); }
    }

    public static final class AddPackage extends Base {
        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            Project project = event.getProject();
            String executable = DragonSdk.executable();
            if (executable == null) {
                error(project, DragonSdk.NOT_FOUND);
                return;
            }
            String name = Messages.showInputDialog(project, "Package name:", "Add Dragon Package", null);
            if (name == null || !name.trim().matches("[a-z0-9_]+(@[0-9.]+)?")) return;
            packages(project, appDir(event), "add", name.trim());
        }
    }

    static HotPush.Result capture(Path dir, List<String> command) {
        try {
            GeneralCommandLine line = new GeneralCommandLine(command).withWorkDirectory(dir.toFile()).withCharset(StandardCharsets.UTF_8);
            ProcessOutput output = new CapturingProcessHandler(line).runProcess(300000, true);
            int code = output.isTimeout() ? -1 : output.getExitCode();
            return new HotPush.Result(code, output.getStdout() + output.getStderr());
        } catch (ExecutionException e) {
            return new HotPush.Result(-1, e.getMessage());
        }
    }

    abstract static class Push extends Base {
        private final boolean keepState;

        Push(boolean keepState) { this.keepState = keepState; }

        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            Project project = event.getProject();
            if (DragonSdk.executable() == null) {
                error(project, DragonSdk.NOT_FOUND);
                return;
            }
            DragonActions.push(project, appDir(event), keepState, false);
        }
    }

    public static final class HotReload extends Push {
        public HotReload() { super(true); }
    }

    public static final class HotRestart extends Push {
        public HotRestart() { super(false); }
    }

    public static final class Logcat extends Base {
        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            Project project = event.getProject();
            Path dir = appDir(event);
            String name = packageId(dir);
            if (name == null) {
                error(project, "package.json has no \"package\" id.");
                return;
            }
            String target = DeviceList.target(project);
            List<String> command = new ArrayList<>(List.of(DeviceList.adb()));
            if (target.startsWith("android:")) command.addAll(List.of("-s", target.substring("android:".length())));
            // the phone's shell looks up the running app, so that only its lines are shown
            command.addAll(List.of("shell", "logcat --pid=$(pidof -s " + name + ")"));
            run(project, dir, "Dragon App Output", command, null);
        }
    }

    public static final class NewProject extends AnAction {
        @Override public @NotNull ActionUpdateThread getActionUpdateThread() { return ActionUpdateThread.BGT; }

        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            Project project = event.getProject();        // null on the welcome screen
            String executable = DragonSdk.executable();
            if (executable == null) {
                error(project, DragonSdk.NOT_FOUND);
                return;
            }
            NewProjectDialog dialog = new NewProjectDialog(project);
            if (dialog.showAndGet()) create(project, executable, dialog);
        }

        private static void create(Project project, String executable, NewProjectDialog dialog) {
            Path parent = dialog.location();
            Path created = parent.resolve(dialog.projectName());
            List<String> platforms = dialog.platforms();
            List<String> first = List.of(executable, "create", dialog.projectName(),
                "--package", dialog.packageId(), "--platforms", String.join(",", platforms));
            ProgressManager.getInstance().run(new Task.Backgroundable(project, "Creating Dragon project", true) {
                private String failure;

                @Override
                public void run(@NotNull ProgressIndicator indicator) {
                    failure = step(indicator, parent, first);
                    for (String platform : platforms) {
                        if (failure != null || indicator.isCanceled()) return;
                        indicator.setText("Writing the " + platform + " folder");
                        failure = step(indicator, created, List.of(executable, platform, "init"));
                    }
                }

                @Override
                public void onSuccess() {
                    if (failure != null) error(getProject(), failure);
                    LocalFileSystem.getInstance().refreshAndFindFileByNioFile(created);
                    if (Files.isDirectory(created)) ProjectUtil.openOrImport(created, getProject(), true);
                }
            });
        }

        /** Runs one command; returns what went wrong, or null. */
        private static String step(ProgressIndicator indicator, Path dir, List<String> command) {
            try {
                GeneralCommandLine line = new GeneralCommandLine(command).withWorkDirectory(dir.toFile()).withCharset(StandardCharsets.UTF_8);
                ProcessOutput output = new CapturingProcessHandler(line).runProcessWithProgressIndicator(indicator);
                if (output.getExitCode() == 0 || output.isCancelled()) return null;
                return String.join(" ", command.subList(1, command.size())) + " failed:\n" + output.getStdout() + output.getStderr();
            } catch (ExecutionException e) {
                return e.getMessage();
            }
        }
    }
}
