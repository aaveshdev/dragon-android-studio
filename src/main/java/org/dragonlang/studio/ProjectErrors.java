package org.dragonlang.studio;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.problems.WolfTheProblemSolver;
import com.intellij.ui.EditorNotifications;
import com.intellij.util.Alarm;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.dragonlang.studio.core.Check;
import org.dragonlang.studio.core.Symbols;
import org.jetbrains.annotations.NotNull;

/** Checks every source of the app, so files that are not open are marked too. */
public final class ProjectErrors implements Disposable {
    private final Project project;
    private final Alarm alarm = new Alarm(Alarm.ThreadToUse.POOLED_THREAD, this);
    private boolean started;

    public ProjectErrors(Project project) {
        this.project = project;
    }

    synchronized void start() {
        if (started) return;
        started = true;
        EditorFactory.getInstance().getEventMulticaster().addDocumentListener(new DocumentListener() {
            @Override
            public void documentChanged(@NotNull DocumentEvent event) {
                VirtualFile file = FileDocumentManager.getInstance().getFile(event.getDocument());
                if (file != null && "dgn".equals(file.getExtension())) later(600);
                // the bar above package.json follows what is typed there
                if (file != null && file.getName().equals("package.json")) {
                    ApplicationManager.getApplication().invokeLater(() -> {
                        if (!project.isDisposed()) EditorNotifications.getInstance(project).updateNotifications(file);
                    });
                }
            }
        }, this);
        later(1500);
    }

    private void later(int delay) {
        alarm.cancelAllRequests();
        alarm.addRequest(this::scan, delay);
    }

    private void scan() {
        if (project.isDisposed() || project.getBasePath() == null) return;
        Path app = DragonSdk.appDir(Path.of(project.getBasePath()));
        if (app == null) return;
        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(app.resolve("lib"), 8)) {
            walk.filter(f -> f.toString().endsWith(".dgn")).limit(500).forEach(files::add);
        } catch (IOException e) {
            return;
        }
        List<DragonSdk.Declaration> declarations = DragonSdk.declarations(app);
        for (Path path : files) {
            VirtualFile file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path);
            if (file == null) continue;
            String text = ReadAction.compute(() -> {
                Document open = FileDocumentManager.getInstance().getCachedDocument(file);
                return open == null ? null : open.getText();
            });
            try {
                if (text == null) text = Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
            } catch (IOException e) {
                continue;
            }
            List<Symbols.Symbol> others = declarations.stream()
                .filter(d -> !d.file().toAbsolutePath().equals(path.toAbsolutePath()))
                .map(DragonSdk.Declaration::symbol)
                .toList();
            boolean bad = !Check.run(text, others).isEmpty();
            if (project.isDisposed()) return;
            WolfTheProblemSolver solver = WolfTheProblemSolver.getInstance(project);
            if (bad) solver.reportProblemsFromExternalSource(file, this);
            else solver.clearProblemsFromExternalSource(file, this);
        }
    }

    @Override
    public void dispose() {}
}
