package org.dragonlang.studio.core;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The packages an app lists in package.json, and which of them are on this computer. */
public final class Packages {
    private Packages() {}

    private static Map<?, ?> map(Object value) {
        return value instanceof Map<?, ?> m ? m : Map.of();
    }

    private static Map<?, ?> read(Path file) {
        try {
            return map(Json.parse(Files.readString(file, StandardCharsets.UTF_8).strip()));
        } catch (java.io.IOException | RuntimeException e) {
            return Map.of();
        }
    }

    private static boolean isPackage(Path dir) {
        return Files.isRegularFile(dir.resolve("package.json"));
    }

    private static Object pathOf(Object spec) {
        if (spec instanceof Map<?, ?> m) return m.get("path");
        return spec instanceof String s && s.startsWith("path:") ? s.substring(5) : null;
    }

    /** A version from the registry, such as "^1.2.0", not a folder. */
    private static boolean fromRegistry(Object spec) {
        return spec instanceof String s && !s.startsWith("path:");
    }

    private static Path downloaded(Path cache, String name, Object entry) {
        if (!(map(entry).get("commit") instanceof String commit) || !name.matches("\\w+") || !commit.matches("\\w+")) return null;
        Path base = cache.resolve("packages").resolve(name);
        Path root = base.resolve(commit).resolve("packages").resolve(name);
        return Files.exists(base.resolve(commit + ".ok")) && isPackage(root) ? root : null;
    }

    public static Path cache() {
        String set = System.getenv("DRAGON_CACHE");
        return set != null && !set.isEmpty() ? Path.of(set) : Path.of(System.getProperty("user.home"), ".dragon");
    }

    /** Name and folder of every package that is both listed in package.json and present. */
    public static Map<String, Path> installed(Path app, Path home, Path cache) {
        Map<String, Path> roots = new LinkedHashMap<>();
        Map<?, ?> locked = map(read(app.resolve("dragon.lock")).get("packages"));
        map(read(app.resolve("package.json")).get("dependencies")).forEach((key, spec) -> {
            String name = String.valueOf(key);
            Path root = null;
            if (pathOf(spec) instanceof String path) {
                root = app.resolve(path);
            } else if (fromRegistry(spec)) {
                root = downloaded(cache, name, locked.get(name));
            } else {
                // listed without a version or folder: a package inside the app or one that comes with Dragon
                root = app.resolve("packages").resolve(name);
                if (!isPackage(root) && home != null) root = home.resolve("app").resolve("packages").resolve(name);
            }
            if (root != null && isPackage(root)) roots.put(name, root);
        });
        return roots;
    }

    private static int[] version(Object text) {
        String s = String.valueOf(text);
        String[] parts = (s.startsWith("^") ? s.substring(1) : s).split("\\.");
        if (parts.length != 3) return null;
        try {
            return new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean satisfies(Object have, Object wanted) {
        int[] a = version(have), b = version(wanted);
        if (a == null || b == null || a[0] != b[0] || b[0] == 0 && a[1] != b[1]) return false;
        return a[1] != b[1] ? a[1] > b[1] : a[2] >= b[2];
    }

    /**
     * Why `dragon install` should be run, or null when everything listed is in place.
     * `manifest` is the text of package.json, which may not be saved yet.
     */
    public static String outdated(Path app, String manifest, Path cache) {
        Map<?, ?> wanted;
        try {
            wanted = map(map(Json.parse(manifest.strip())).get("dependencies"));
        } catch (RuntimeException e) {
            return "package.json is not valid JSON";
        }
        Map<?, ?> locked = map(read(app.resolve("dragon.lock")).get("packages"));
        List<String> missing = new ArrayList<>();
        ArrayDeque<Object> needed = new ArrayDeque<>();
        for (Map.Entry<?, ?> entry : wanted.entrySet()) {
            String name = String.valueOf(entry.getKey());
            Object spec = entry.getValue();
            if (pathOf(spec) instanceof String path) {
                if (!isPackage(app.resolve(path))) return "No package in the folder " + path;
            } else if (fromRegistry(spec)) {
                needed.add(name);
                if (downloaded(cache, name, locked.get(name)) == null || !satisfies(map(locked.get(name)).get("version"), spec)) {
                    missing.add(name);
                }
            }
        }
        if (!missing.isEmpty()) return "Not downloaded yet: " + String.join(", ", missing);
        // something left in dragon.lock that nothing asks for any more
        Set<Object> used = new HashSet<>();
        while (!needed.isEmpty()) {
            Object name = needed.poll();
            if (used.add(name)) needed.addAll(map(map(locked.get(name)).get("dependencies")).keySet());
        }
        for (Object name : locked.keySet()) {
            if (!used.contains(name)) return name + " was removed from package.json";
        }
        return null;
    }
}
