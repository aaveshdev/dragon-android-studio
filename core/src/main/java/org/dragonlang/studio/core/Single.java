package org.dragonlang.studio.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** How the compiler can look at one file on its own. */
public final class Single {
    private static final Set<String> NO_SYSTEM = Set.of("hw", "task", "blob", "gfx", "input", "con", "disk", "proc");

    private Single() {}

    /**
     * Arguments that compile `file` to `output` without running it, or null when the file is meant for
     * something this computer cannot stand in for: an app, a board or a machine without a system.
     */
    public static List<String> arguments(String source, Path file, Path output, boolean mac) {
        for (String module : Scope.imports(source).values()) {
            if (module.startsWith("dragon/") || module.equals("arduino") || module.startsWith("avr") || module.startsWith("rv32")
                    || module.startsWith("arm32") || NO_SYSTEM.contains(module)) return null;
        }
        if (source.matches("(?s).*\\bimport\\s+\"[^\"\\n]+\\.h\".*")) return null;
        List<String> arguments = new ArrayList<>(List.of("-c", file.toString(), "-o", output.toString()));
        // on a Mac a program for the Mac would also go through Apple's linker
        if (mac) arguments.addAll(List.of("--target", "linux-x64"));
        return arguments;
    }

    /** Whether the folder of a package.json holds an app that `dragon ui-dump` can compile. */
    public static boolean isApp(Path folder) {
        return folder != null && Files.isRegularFile(folder.resolve("lib").resolve("main.dgn"));
    }
}
