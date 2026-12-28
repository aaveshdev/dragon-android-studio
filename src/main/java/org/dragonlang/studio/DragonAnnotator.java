package org.dragonlang.studio;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.process.CapturingProcessHandler;
import com.intellij.execution.process.ProcessOutput;
import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.ExternalAnnotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.dragonlang.studio.core.Problems;
import org.dragonlang.studio.core.Single;
import org.jetbrains.annotations.NotNull;

/** Underlines what the compiler reports for the saved app, or for a file on its own. */
public final class DragonAnnotator extends ExternalAnnotator<DragonAnnotator.Job, List<Problems.Problem>> {
    /** `source` is null for an app, which is compiled as a whole. */
    public record Job(String executable, Path folder, Path file, String source) {}

    @Override
    public Job collectInformation(@NotNull PsiFile file) {
        VirtualFile source = file.getVirtualFile();
        if (source == null || !source.isInLocalFileSystem()) return null;
        String executable = DragonSdk.executable();
        Path path = Path.of(source.getPath());
        Path appDir = DragonSdk.appDir(path.getParent());
        if (executable == null) return null;
        return Single.isApp(appDir) ? new Job(executable, appDir, path, null) : new Job(executable, path.getParent(), path, file.getText());
    }

    @Override
    public List<Problems.Problem> doAnnotate(Job job) {
        if (job.source() == null) return report(job, List.of("ui-dump", "."));
        Path folder = null;
        try {
            folder = Files.createTempDirectory("dragon-check");
            Path output = folder.resolve(SystemInfo.isWindows ? "check.exe" : "check");
            List<String> arguments = Single.arguments(job.source(), job.file(), output, SystemInfo.isMac);
            return arguments == null ? List.of() : report(job, arguments);
        } catch (IOException e) {
            return List.of();
        } finally {
            if (folder != null) FileUtil.delete(folder.toFile());
        }
    }

    private static List<Problems.Problem> report(Job job, List<String> arguments) {
        try {
            GeneralCommandLine command = new GeneralCommandLine(job.executable())
                .withParameters(arguments)
                .withWorkDirectory(job.folder().toFile())
                .withCharset(StandardCharsets.UTF_8);
            ProcessOutput output = new CapturingProcessHandler(command).runProcess(60000, true);
            if (output.getExitCode() == 0) return List.of();
            return Problems.parse(output.getStdout() + "\n" + output.getStderr()).stream()
                .filter(p -> sameFile(job, p.file()))
                .toList();
        } catch (ExecutionException e) {
            return List.of();
        }
    }

    private static boolean sameFile(Job job, String reported) {
        Path path = Path.of(reported);
        if (!path.isAbsolute()) path = job.folder().resolve(path);
        return path.normalize().toString().equalsIgnoreCase(job.file().normalize().toString());
    }

    @Override
    public void apply(@NotNull PsiFile file, List<Problems.Problem> problems, @NotNull AnnotationHolder holder) {
        Document document = PsiDocumentManager.getInstance(file.getProject()).getDocument(file);
        if (document == null || problems == null) return;
        for (Problems.Problem p : problems) {
            int line = p.line() - 1;
            if (line < 0 || line >= document.getLineCount()) continue;
            int lineEnd = document.getLineEndOffset(line);
            int start = Math.min(document.getLineStartOffset(line) + Math.max(0, p.column() - 1), lineEnd);
            int end = Math.min(start + Math.max(1, p.length()), lineEnd);
            if (end <= start) start = document.getLineStartOffset(line);
            if (end <= start) continue;
            String message = p.help().isEmpty() ? p.message() : p.message() + " (help: " + p.help() + ")";
            holder.newAnnotation(p.error() ? HighlightSeverity.ERROR : HighlightSeverity.WARNING, message)
                .range(new TextRange(start, end))
                .create();
        }
    }
}
