package org.dragonlang.studio;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.SystemInfo;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.dragonlang.studio.core.Devices;

/** The phones, emulators and other targets an app can run on, and the one chosen for a project. */
final class DeviceList {
    static final String WINDOWS = "windows";
    static final String LINUX = "linux";
    static final String WEB = "web";
    private static final String KEY = "org.dragonlang.target";

    private static volatile List<Devices.Device> connected = List.of();
    private static volatile List<String> emulators = List.of();
    private static volatile long refreshed;
    private static final AtomicBoolean refreshing = new AtomicBoolean();

    private DeviceList() {}

    static List<Devices.Device> connected() { return connected; }
    static List<String> emulators() { return emulators; }

    private static String sdk() {
        String sdk = System.getenv("ANDROID_HOME");
        if (sdk == null && SystemInfo.isWindows) sdk = System.getenv("LOCALAPPDATA") + "/Android/Sdk";
        if (sdk == null && SystemInfo.isMac) sdk = System.getProperty("user.home") + "/Library/Android/sdk";
        return sdk != null ? sdk : System.getProperty("user.home") + "/Android/Sdk";
    }

    private static String tool(String folder, String name) {
        File file = new File(sdk(), folder + "/" + (SystemInfo.isWindows ? name + ".exe" : name));
        return file.isFile() ? file.getPath() : name;
    }

    static String adb() { return tool("platform-tools", "adb"); }

    /** Asks adb and the emulator again. Not for the UI thread. */
    static void refreshNow(Path dir) {
        connected = Devices.connected(DragonActions.capture(dir, List.of(adb(), "devices", "-l")).output());
        emulators = Devices.emulators(DragonActions.capture(dir, List.of(tool("emulator", "emulator"), "-list-avds")).output());
        refreshed = System.currentTimeMillis();
    }

    /** Refreshes in the background when the list is more than a few seconds old. */
    static void refreshSoon(Path dir) {
        if (System.currentTimeMillis() - refreshed < 3000 || !refreshing.compareAndSet(false, true)) return;
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                refreshNow(dir);
            } finally {
                refreshing.set(false);
            }
        });
    }

    static void startEmulator(String name) {
        try {
            new ProcessBuilder(tool("emulator", "emulator"), "-avd", name)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        } catch (java.io.IOException e) {
            com.intellij.openapi.ui.Messages.showErrorDialog("Could not start the emulator: " + e.getMessage(), "Dragon");
        }
    }

    static void choose(Project project, String target) {
        PropertiesComponent.getInstance(project).setValue(KEY, target);
    }

    /** "android:serial", "windows", "linux" or "web": the choice if it is still there, else the best available. */
    static String target(Project project) {
        String chosen = PropertiesComponent.getInstance(project).getValue(KEY, "");
        if (chosen.equals(WEB) || chosen.equals(WINDOWS) && SystemInfo.isWindows || chosen.equals(LINUX) && SystemInfo.isLinux) return chosen;
        for (Devices.Device device : connected) {
            if (chosen.equals("android:" + device.serial())) return chosen;
        }
        if (!connected.isEmpty()) return "android:" + connected.get(0).serial();
        return SystemInfo.isWindows ? WINDOWS : SystemInfo.isLinux ? LINUX : WEB;
    }

    static String label(String target) {
        if (target.equals(WINDOWS)) return "Windows";
        if (target.equals(LINUX)) return "Linux";
        if (target.equals(WEB)) return "Browser preview";
        String serial = target.substring("android:".length());
        for (Devices.Device device : connected) {
            if (device.serial().equals(serial)) return device.label();
        }
        return serial;
    }
}
