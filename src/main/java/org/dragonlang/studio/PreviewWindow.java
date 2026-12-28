package org.dragonlang.studio;

import com.intellij.ide.BrowserUtil;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import com.intellij.util.Alarm;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import org.dragonlang.studio.core.Mirror;
import org.jetbrains.annotations.NotNull;

/** The app drawn beside the code, updated as you type. It runs `dragon preview` on a copy of the app. */
public final class PreviewWindow implements ToolWindowFactory, DumbAware {
    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow window) {
        Session session = new Session(project);
        Content content = ContentFactory.getInstance().createContent(session.panel, "", false);
        content.setDisposer(session);
        window.getContentManager().addContent(content);
    }

    private static final class Session implements Disposable {
        final JPanel panel = new JPanel(new BorderLayout());
        private final Project project;
        private final JButton start = new JButton("Start");
        private final JButton browser = new JButton("Open in browser");
        private final JLabel status = new JLabel(" ");
        private final JLabel empty = new JLabel("Press Start to preview the app", SwingConstants.CENTER);
        private final Alarm typing = new Alarm(Alarm.ThreadToUse.POOLED_THREAD, this);
        private final Map<Path, String> changed = new LinkedHashMap<>();
        private volatile Process process;
        private volatile Mirror mirror;
        private String url;
        private JComponent view;
        private PreviewBrowser embedded;

        Session(Project project) {
            this.project = project;
            JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
            top.add(start);
            top.add(browser);
            top.add(status);
            browser.setEnabled(false);
            panel.add(top, BorderLayout.NORTH);
            panel.add(empty, BorderLayout.CENTER);
            view = empty;
            start.addActionListener(e -> {
                if (process == null) begin();
                else stop("Stopped");
            });
            browser.addActionListener(e -> BrowserUtil.browse(url));
            EditorFactory.getInstance().getEventMulticaster().addDocumentListener(new DocumentListener() {
                @Override
                public void documentChanged(@NotNull DocumentEvent event) {
                    VirtualFile file = FileDocumentManager.getInstance().getFile(event.getDocument());
                    if (mirror == null || file == null || !file.isInLocalFileSystem()) return;
                    synchronized (changed) {
                        changed.put(Path.of(file.getPath()), event.getDocument().getText());
                    }
                    typing.cancelAllRequests();
                    typing.addRequest(Session.this::send, 700);
                }
            }, this);
        }

        private void send() {
            Mirror target = mirror;
            if (target == null) return;
            synchronized (changed) {
                changed.forEach((file, text) -> {
                    try {
                        target.update(file, text);
                    } catch (IOException e) {
                        say("Could not update the preview: " + e.getMessage());
                    }
                });
                changed.clear();
            }
        }

        private void begin() {
            String executable = DragonSdk.executable();
            Path app = project.getBasePath() == null ? null : DragonSdk.appDir(Path.of(project.getBasePath()));
            if (executable == null || app == null) {
                status.setText(app == null ? "Open a Dragon app first" : "Set the Dragon folder in Settings");
                return;
            }
            FileDocumentManager.getInstance().saveAllDocuments();
            start.setEnabled(false);
            status.setText("Building...");
            ApplicationManager.getApplication().executeOnPooledThread(() -> launch(executable, app));
        }

        private void launch(String executable, Path app) {
            try {
                Mirror copy = new Mirror(app);
                int port;
                try (ServerSocket socket = new ServerSocket(0)) {
                    port = socket.getLocalPort();
                }
                Process started = new ProcessBuilder(executable, "preview", copy.folder().toString(), "--port", String.valueOf(port))
                    .directory(copy.folder().toFile())
                    .redirectErrorStream(true)
                    .start();
                mirror = copy;
                process = started;
                String address = "http://127.0.0.1:" + port + "/";
                StringBuffer output = new StringBuffer();
                // ask the server itself: what a program prints to a pipe may arrive late
                ApplicationManager.getApplication().executeOnPooledThread(() -> awaitServer(started, address));
                try (BufferedReader lines = new BufferedReader(new InputStreamReader(started.getInputStream(), StandardCharsets.UTF_8))) {
                    for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                        if (line.contains("[preview] reloaded")) say("Updated");
                        else if (line.contains("[preview] reload failed")) say("Not updated: the code does not build yet");
                        output.append(line).append('\n');
                        if (output.length() > 20000) output.delete(0, output.length() - 20000);
                    }
                }
                if (process == started) {
                    int code = started.waitFor();
                    ApplicationManager.getApplication().invokeLater(() -> fail("The preview stopped",
                        "dragon preview ended with code " + code + "\n\n" + output));
                }
            } catch (IOException e) {
                ApplicationManager.getApplication().invokeLater(() -> fail("Could not start", String.valueOf(e.getMessage())));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        private void awaitServer(Process started, String address) {
            while (process == started && started.isAlive()) {
                try {
                    HttpURLConnection connection = (HttpURLConnection) URI.create(address + "api/version").toURL().openConnection();
                    connection.setConnectTimeout(1000);
                    connection.setReadTimeout(5000);
                    if (connection.getResponseCode() == 200) {
                        show(address);
                        return;
                    }
                } catch (IOException notYet) {
                    // still building
                }
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }

        /** Shows everything the program said, where it can be read and copied. */
        private void fail(String title, String detail) {
            stop(title);
            JTextArea text = new JTextArea(detail);
            text.setEditable(false);
            text.setLineWrap(true);
            replace(new JBScrollPane(text));
        }

        private void say(String text) {
            ApplicationManager.getApplication().invokeLater(() -> status.setText(text));
        }

        private void show(String address) {
            ApplicationManager.getApplication().invokeLater(() -> {
                url = address;
                start.setText("Stop");
                start.setEnabled(true);
                browser.setEnabled(true);
                status.setText("Running");
                try {
                    embedded = PreviewBrowser.create(address + "?embed=1");
                } catch (Throwable unavailable) {       // some IDE runtimes have no embedded browser
                    embedded = null;
                }
                if (embedded != null) {
                    replace(embedded.component());
                } else {
                    replace(new JLabel("<html><div style='width:240px'>This Android Studio runtime cannot show a web page "
                        + "inside the IDE. To fix it: press Shift twice, run <b>Choose Boot Java Runtime for the IDE</b>, "
                        + "pick one marked <b>with JCEF</b> and restart. Or use <b>Open in browser</b>.</div></html>",
                        SwingConstants.CENTER));
                    BrowserUtil.browse(address);
                }
            });
        }

        private void replace(JComponent next) {
            panel.remove(view);
            view = next;
            panel.add(view, BorderLayout.CENTER);
            panel.revalidate();
            panel.repaint();
        }

        private void stop(String reason) {
            Process running = process;
            process = null;
            if (running != null) {
                running.descendants().forEach(ProcessHandle::destroyForcibly);
                running.destroyForcibly();
            }
            Mirror copy = mirror;
            mirror = null;
            if (copy != null) ApplicationManager.getApplication().executeOnPooledThread(copy::delete);
            replace(empty);
            if (embedded != null) Disposer.dispose(embedded);
            embedded = null;
            start.setText("Start");
            start.setEnabled(true);
            browser.setEnabled(false);
            status.setText(reason);
        }

        @Override
        public void dispose() {
            stop(" ");
        }
    }
}
