package org.dragonlang.studio.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

/** Reads what adb and the emulator report, and notices when the app's sources change. */
public final class Devices {
    public record Device(String serial, String name) {
        public String label() { return name + " (" + serial + ")"; }
    }

    private Devices() {}

    /** Parses `adb devices -l`. */
    public static List<Device> connected(String output) {
        List<Device> found = new ArrayList<>();
        for (String line : output.split("\\r?\\n")) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 2 || !parts[1].equals("device")) continue;
            String name = "Android";
            for (String part : parts) {
                if (part.startsWith("model:")) name = part.substring(6).replace('_', ' ');
            }
            found.add(new Device(parts[0], name));
        }
        return found;
    }

    /** Parses `emulator -list-avds`, which may print log lines too. */
    public static List<String> emulators(String output) {
        List<String> found = new ArrayList<>();
        for (String line : output.split("\\r?\\n")) {
            if (line.matches("[A-Za-z0-9_.-]+")) found.add(line);
        }
        return found;
    }

    /** Changes whenever a Dragon source of the app or of its local packages does. */
    public static String fingerprint(Path app) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String folder : new String[] {"lib", "packages"}) {
                Path root = app.resolve(folder);
                if (!Files.isDirectory(root)) continue;
                try (Stream<Path> files = Files.walk(root, 8)) {
                    for (Path file : files.filter(f -> f.toString().endsWith(".dgn")).sorted().toList()) {
                        digest.update(app.relativize(file).toString().getBytes());
                        digest.update(Files.readAllBytes(file));
                    }
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException e) {
            return "";
        }
    }
}
