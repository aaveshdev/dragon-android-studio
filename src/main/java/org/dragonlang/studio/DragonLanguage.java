package org.dragonlang.studio;

import com.intellij.lang.Language;

public final class DragonLanguage extends Language {
    public static final DragonLanguage INSTANCE = new DragonLanguage();

    private DragonLanguage() {
        super("Dragon");
    }
}
