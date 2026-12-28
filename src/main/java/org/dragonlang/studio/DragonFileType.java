package org.dragonlang.studio;

import com.intellij.openapi.fileTypes.LanguageFileType;
import com.intellij.openapi.util.IconLoader;
import javax.swing.Icon;
import org.jetbrains.annotations.NotNull;

public final class DragonFileType extends LanguageFileType {
    public static final DragonFileType INSTANCE = new DragonFileType();
    private static final Icon ICON = IconLoader.getIcon("/icons/dragon.svg", DragonFileType.class);

    private DragonFileType() {
        super(DragonLanguage.INSTANCE);
    }

    @Override public @NotNull String getName() { return "Dragon"; }
    @Override public @NotNull String getDescription() { return "Dragon source file"; }
    @Override public @NotNull String getDefaultExtension() { return "dgn"; }
    @Override public Icon getIcon() { return ICON; }
}
