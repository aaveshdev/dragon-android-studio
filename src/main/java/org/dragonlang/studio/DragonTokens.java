package org.dragonlang.studio;

import com.intellij.psi.tree.IElementType;
import java.util.EnumMap;
import org.dragonlang.studio.core.Scan;

final class DragonTokens {
    private static final EnumMap<Scan.Kind, IElementType> TYPES = new EnumMap<>(Scan.Kind.class);

    static {
        for (Scan.Kind kind : Scan.Kind.values()) TYPES.put(kind, new IElementType("DRAGON_" + kind, DragonLanguage.INSTANCE));
    }

    static IElementType of(Scan.Kind kind) {
        return TYPES.get(kind);
    }
}
