package org.dragonlang.studio.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Puts newly compiled Dragon code into the running debug app, without Gradle or a reinstall. */
public final class HotPush {
    public record Result(int code, String output) {}

    public interface Runner {
        Result run(Path dir, List<String> command);
    }

    public static final class Failed extends Exception {
        public Failed(String message) { super(message); }
    }

    private final Runner runner;
    private final String dragon;
    private final String adb;
    private final Path appDir;

    public HotPush(Runner runner, String dragon, String adb, Path appDir) {
        this.runner = runner;
        this.dragon = dragon;
        this.adb = adb;
        this.appDir = appDir;
    }

    public static List<String> devices(String adbDevicesOutput) {
        List<String> found = new ArrayList<>();
        for (String line : adbDevicesOutput.split("\r?\n")) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length == 2 && parts[1].equals("device")) found.add(parts[0]);
        }
        return found;
    }

    private static String value(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([A-Za-z0-9_./-]+)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private String check(String what, List<String> command) throws Failed {
        Result result = runner.run(appDir, command);
        if (result.code() != 0) throw new Failed(what + " failed:\n" + result.output().strip());
        return result.output();
    }

    private String device(String serial, String... arguments) throws Failed {
        List<String> command = new ArrayList<>(List.of(adb, "-s", serial));
        command.addAll(List.of(arguments));
        return check("adb " + String.join(" ", arguments), command);
    }

    /** Returns a short line saying what happened. */
    public String push(String serial, boolean keepState) throws Failed {
        String manifest;
        try {
            manifest = Files.readString(appDir.resolve("package.json"));
        } catch (java.io.IOException e) {
            throw new Failed("Cannot read package.json");
        }
        String id = value(manifest, "package");
        if (id == null || !id.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) {
            throw new Failed("package.json needs a \"package\" id such as com.yourname.app.");
        }
        String folder = value(manifest, "androidDir");
        if (runner.run(appDir, List.of(adb, "-s", serial, "shell", "run-as", id, "id")).code() != 0) {
            throw new Failed("A debug build of " + id + " is not installed on this device. Use Run on Android first.");
        }

        check("Compiling", List.of(dragon, "android", "init"));
        String abi = device(serial, "shell", "getprop", "ro.product.cpu.abi").strip();
        Path library = appDir.resolve(folder == null ? "android" : folder).resolve("app/src/main/jniLibs/" + abi + "/libdragon_lib.so");
        if (!Files.isRegularFile(library)) {
            throw new Failed("No library was built for " + abi + ". Add it to \"abis\" in package.json.");
        }

        // only now that the new code compiled, touch the running app
        boolean saved = false;
        if (keepState) {
            saved = device(serial, "shell", "am", "broadcast", "-a", id + ".DRAGON_HOT_SAVE", "-p", id).contains("data=\"saved\"");
        }
        String staged = "/data/local/tmp/" + id + ".so";
        device(serial, "push", library.toString(), staged);
        device(serial, "shell", "am", "force-stop", id);
        if (!keepState) device(serial, "shell", "run-as", id, "rm", "-f", "files/dragon_docs/.dragon_hot.json");
        device(serial, "shell", "run-as", id, "mkdir", "-p", "files/dragon_hot");
        device(serial, "shell", "run-as", id, "rm", "-f", "files/dragon_hot/libdragon_lib.so");
        device(serial, "shell", "run-as", id, "cp", staged, "files/dragon_hot/libdragon_lib.so");
        device(serial, "shell", "rm", "-f", staged);
        device(serial, "shell", "am", "start", "-n", id + "/" + id + ".MainActivity");

        if (!keepState) return "Restarted with new code";
        return saved ? "Reloaded, screen state kept" : "Reloaded. State was not kept: the app was not open, or needs one more Run on Android";
    }
}
