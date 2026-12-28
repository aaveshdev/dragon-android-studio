package org.dragonlang.studio;

import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.Annotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.dragonlang.studio.core.Check;
import org.dragonlang.studio.core.Fixes;
import org.dragonlang.studio.core.Scan;
import org.dragonlang.studio.core.Scope;
import org.dragonlang.studio.core.Symbols;
import org.jetbrains.annotations.NotNull;

/**
 * Checks calls while you type. This is a plain annotator on purpose: an external annotator would wait
 * for the compiler run that DragonAnnotator starts.
 */
public final class DragonChecks implements Annotator, DumbAware {
    private record Known(long time, List<DragonSdk.Declaration> declarations) {}

    private static final Map<Path, Known> KNOWN = new ConcurrentHashMap<>();

    @Override
    public void annotate(@NotNull PsiElement element, @NotNull AnnotationHolder holder) {
        if (!(element instanceof PsiFile file)) return;
        VirtualFile source = file.getOriginalFile().getVirtualFile();
        if (source == null || !source.isInLocalFileSystem()) return;
        Path path = Path.of(source.getPath()).toAbsolutePath();
        List<Symbols.Symbol> others = declarations(DragonSdk.appDir(path.getParent()), path).stream()
            .filter(d -> !d.file().toAbsolutePath().equals(path))
            .map(DragonSdk.Declaration::symbol)
            .toList();
        String text = file.getText();
        for (Check.Problem p : Check.run(text, others)) {
            if (p.end() > text.length()) continue;
            var annotation = holder.newAnnotation(HighlightSeverity.ERROR, p.message()).range(new TextRange(p.start(), p.end()));
            for (Fixes.Fix fix : Fixes.forProblem(text, p)) annotation = annotation.withFix(new DragonFix(fix, text));
            annotation.create();
        }
        for (int at = 0; at < text.length(); ) {
            Scan.Token token = Scan.next(text, at, text.length());
            if (token.kind() == Scan.Kind.STRING) {
                for (int[] hole : Scope.holes(text.substring(at, token.end()))) {
                    holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(new TextRange(at + hole[0], at + hole[1]))
                        .textAttributes(DragonHighlighterFactory.TEMPLATE).create();
                }
            }
            at = token.end();
        }
        // nothing is drawn for these: they only add the wrap actions to Alt+Enter on a widget's name
        for (Fixes.Wrappable w : Fixes.wrappers(text)) {
            var annotation = holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(new TextRange(w.nameStart(), w.nameEnd()));
            for (Fixes.Fix fix : w.fixes()) annotation = annotation.withFix(new DragonFix(fix, text));
            annotation.create();
        }
    }

    /** The folders are read again at most every few seconds, not on every key press. */
    private static List<DragonSdk.Declaration> declarations(Path appDir, Path file) {
        Path key = appDir != null ? appDir : file.getParent();
        Known known = KNOWN.get(key);
        long now = System.currentTimeMillis();
        if (known == null || now - known.time() > 3000) {
            known = new Known(now, DragonSdk.declarations(appDir));
            KNOWN.put(key, known);
        }
        return known.declarations();
    }
}
