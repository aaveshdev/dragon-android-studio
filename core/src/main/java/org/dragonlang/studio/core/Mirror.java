package org.dragonlang.studio.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;

/** A throwaway copy of an app, so the preview can show text that has not been saved. */
public final class Mirror {
    private static final Set<String> SKIPPED = Set.of("android", "ios", "windows", "linux", "build", "dist");

    private final Path app;
    private final Path copy;

    public Mirror(Path app) throws IOException {
        this.app = app.toAbsolutePath().normalize();
        this.copy = Files.createTempDirectory("dragon-preview");
        Files.walkFileTree(this.app, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                if (!dir.equals(Mirror.this.app)) {
                    String name = dir.getFileName().toString();
                    if (name.startsWith(".") || dir.getParent().equals(Mirror.this.app) && SKIPPED.contains(name)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                }
                Files.createDirectories(copy.resolve(Mirror.this.app.relativize(dir)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.copy(file, copy.resolve(Mirror.this.app.relativize(file)), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    public Path folder() { return copy; }

    /** Writes the editor's text for one of the app's sources. Other files are ignored. */
    public void update(Path file, String text) throws IOException {
        Path source = file.toAbsolutePath().normalize();
        if (!source.startsWith(app) || !source.toString().endsWith(".dgn")) return;
        Path target = copy.resolve(app.relativize(source));
        if (!Files.isDirectory(target.getParent())) return;
        if (Files.exists(target) && Files.readString(target, StandardCharsets.UTF_8).equals(text)) return;
        Files.writeString(target, text, StandardCharsets.UTF_8);
    }

    public void delete() {
        try (Stream<Path> all = Files.walk(copy)) {
            all.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
            // the system clears its temporary folder later
        }
    }
}
