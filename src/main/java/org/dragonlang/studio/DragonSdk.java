package org.dragonlang.studio;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.util.SystemInfo;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.dragonlang.studio.core.Symbols;

/** Where Dragon is installed, and what the sources there and in the app declare. */
final class DragonSdk {
    static final String KEY = "org.dragonlang.home";

    record Declaration(Symbols.Symbol symbol, Path file) {}

    private record Cached(long stamp, List<Symbols.Symbol> symbols) {}

    private static final Map<Path, Cached> CACHE = new ConcurrentHashMap<>();

    private static String exeName() {
        return SystemInfo.isWindows ? "dragon.exe" : "dragon";
    }

    static final String NOT_FOUND = "Dragon was not found. Set its folder under Settings > Tools > Dragon.";

    /**
     * The folder holding the dragon program: the setting, then DRAGON_HOME, then PATH, then where
     * install.sh puts it. Programs started from a desktop often do not see the PATH of a terminal.
     */
    static Path home() {
        List<String> places = new ArrayList<>();
        places.add(PropertiesComponent.getInstance().getValue(KEY, ""));
        String variable = System.getenv("DRAGON_HOME");
        if (variable != null) places.add(variable);
        String path = System.getenv("PATH");
        if (path != null) places.addAll(List.of(path.split(File.pathSeparator)));
        places.add(System.getProperty("user.home") + File.separator + ".dragon");
        for (String place : places) {
            if (place.isBlank()) continue;
            for (File exe : List.of(new File(place, exeName()), new File(new File(place, "bin"), exeName()))) {
                if (!exe.isFile()) continue;
                try {
                    // winget and some package managers put only a link on the PATH
                    return exe.toPath().toRealPath().getParent();
                } catch (IOException e) {
                    return exe.toPath().getParent();
                }
            }
        }
        return null;
    }

    /** The folder holding app/. An unpacked Linux or macOS release keeps it in templates/, next to bin/. */
    static Path support() {
        Path home = home();
        if (home == null || Files.isDirectory(home.resolve("app"))) return home;
        Path templates = home.resolveSibling("templates");
        return Files.isDirectory(templates.resolve("app")) ? templates : home;
    }

    static String executable() {
        Path home = home();
        return home == null ? null : home.resolve(exeName()).toString();
    }

    /** The nearest folder at or above `from` that has a package.json. */
    static Path appDir(Path from) {
        for (Path dir = from; dir != null; dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve("package.json"))) return dir;
        }
        return null;
    }

    static List<Declaration> declarations(Path appDir) {
        List<Declaration> all = new ArrayList<>();
        Path home = support();
        if (home != null) collect(home.resolve("app").resolve("framework"), all);
        if (appDir != null) {
            collect(appDir.resolve("lib"), all);
            collect(appDir.resolve("packages"), all);
        }
        return all;
    }

    private static void collect(Path root, List<Declaration> into) {
        if (!Files.isDirectory(root)) return;
        try (Stream<Path> files = Files.walk(root, 8)) {
            files.filter(f -> f.toString().endsWith(".dgn")).limit(500).forEach(file -> {
                for (Symbols.Symbol symbol : symbols(file)) into.add(new Declaration(symbol, file));
            });
        } catch (IOException ignored) {
            // an unreadable folder only means fewer suggestions
        }
    }

    private static List<Symbols.Symbol> symbols(Path file) {
        try {
            long stamp = Files.getLastModifiedTime(file).toMillis();
            Cached cached = CACHE.get(file);
            if (cached != null && cached.stamp() == stamp) return cached.symbols();
            List<Symbols.Symbol> found = Symbols.of(Files.readString(file, StandardCharsets.UTF_8)
                .replace("\r\n", "\n"));      // the editor's offsets count a line ending once
            CACHE.put(file, new Cached(stamp, found));
            return found;
        } catch (IOException e) {
            return List.of();
        }
    }
}
