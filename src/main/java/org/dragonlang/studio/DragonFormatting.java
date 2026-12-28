package org.dragonlang.studio;

import com.intellij.formatting.service.AsyncDocumentFormattingService;
import com.intellij.formatting.service.AsyncFormattingRequest;
import com.intellij.psi.PsiFile;
import java.util.Set;
import org.dragonlang.studio.core.Format;
import org.jetbrains.annotations.NotNull;

/** Code > Reformat Code for .dgn files. */
public final class DragonFormatting extends AsyncDocumentFormattingService {
    @Override public @NotNull Set<Feature> getFeatures() { return Set.of(); }
    @Override public boolean canFormat(@NotNull PsiFile file) { return file.getFileType() == DragonFileType.INSTANCE; }
    @Override protected @NotNull String getNotificationGroupId() { return "Dragon"; }
    @Override protected @NotNull String getName() { return "Dragon formatter"; }

    @Override
    protected FormattingTask createFormattingTask(@NotNull AsyncFormattingRequest request) {
        String text = request.getDocumentText();
        return new FormattingTask() {
            @Override public boolean cancel() { return true; }
            @Override public void run() { request.onTextReady(Format.apply(text)); }
        };
    }
}
