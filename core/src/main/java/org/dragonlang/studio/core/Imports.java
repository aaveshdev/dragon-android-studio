package org.dragonlang.studio.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** What may follow `import`: framework and built-in modules, the app's own files and packages. */
public final class Imports {
    /** `group` says where it comes from; `star` is true when it is normally imported with `as *`. */
    public record Option(String path, String group, boolean star) {}

    /** `start` is where the typed part of the name begins; `quoted` is false before the quote is typed. */
    public record Spot(int start, boolean quoted) {}

    private static final Pattern LINE = Pattern.compile("\\s*import\\s+(\"?)([^\"\\s]*)");

    private static final String[] FRAMEWORK = {"ui", "core", "runtime", "widgets", "material", "services", "extras"};

    private Imports() {}

    public static Spot spot(CharSequence text, int offset) {
        int line = offset;
        while (line > 0 && text.charAt(line - 1) != '\n') line--;
        Matcher m = LINE.matcher(text.subSequence(line, offset));
        return m.matches() ? new Spot(line + m.start(2), !m.group(1).isEmpty()) : null;
    }

    /** `file` is the source being edited, `home` the Dragon folder; `app` and `home` may be null. */
    public static List<Option> options(Path app, Path home, Path file) {
        Map<String, Option> found = new LinkedHashMap<>();
        if (app != null) {
            files(app.resolve("lib"), file.toAbsolutePath().normalize(), found);
            packages(app, home, found);
        }
        for (String name : FRAMEWORK) add(found, "dragon/" + name, "framework", true);
        for (String name : Language.modules()) add(found, name, "built-in", false);
        return new ArrayList<>(found.values());
    }

    private static void add(Map<String, Option> found, String path, String group, boolean star) {
        found.putIfAbsent(path, new Option(path, group, star));
    }

    private static List<Path> sources(Path root) {
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> walk = Files.walk(root, 8)) {
            return walk.filter(f -> f.toString().endsWith(".dgn")).sorted().limit(500).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static String module(Path path) {
        String name = path.toString().replace('\\', '/');
        name = name.substring(0, name.length() - ".dgn".length());
        if (name.endsWith("/index")) return name.substring(0, name.length() - "/index".length());
        return name;
    }

    /** Other files of the app, named relative to the folder of the file being edited. */
    private static void files(Path lib, Path file, Map<String, Option> found) {
        for (Path source : sources(lib.toAbsolutePath().normalize())) {
            if (source.equals(file) || source.getFileName().toString().equals("main.dgn")) continue;
            add(found, module(file.getParent().relativize(source)), "your app", true);
        }
    }

    /** Only packages that package.json lists and that are on this computer. */
    private static void packages(Path app, Path home, Map<String, Option> found) {
        Packages.installed(app, home, Packages.cache()).forEach((name, root) -> {
            Path lib = root.resolve("lib");
            Path entry = lib.resolve(name + ".dgn");
            try {
                if (Json.parse(Files.readString(root.resolve("package.json"), StandardCharsets.UTF_8).strip()) instanceof Map<?, ?> m
                        && m.get("main") instanceof String main) entry = root.resolve(main);
            } catch (IOException | RuntimeException ignored) {
                // the usual main file
            }
            add(found, "package:" + name, "package", true);
            for (Path source : sources(lib)) {
                if (!source.normalize().equals(entry.normalize())) add(found, "package:" + name + "/" + module(lib.relativize(source)), "package", true);
            }
        });
    }
}
