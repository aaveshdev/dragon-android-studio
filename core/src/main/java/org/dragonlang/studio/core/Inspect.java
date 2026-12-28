package org.dragonlang.studio.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Asks the open debug app for its widget tree. */
public final class Inspect {
    public record Node(String widget, String key, Map<?, ?> props, Map<?, ?> state, List<Node> children) {
        @Override
        public String toString() {
            Object text = props.get("text");
            if (text != null) return widget + "  \"" + text + "\"";
            return key.isEmpty() ? widget : widget + "  [" + key + "]";
        }

        public String details() {
            StringBuilder out = new StringBuilder(widget);
            append(out, "State", state);
            append(out, "Properties", props);
            return out.toString();
        }

        private static void append(StringBuilder out, String title, Map<?, ?> values) {
            if (values.isEmpty()) return;
            out.append("\n\n").append(title);
            values.forEach((k, v) -> {
                if (v instanceof Map<?, ?> inner) {
                    inner.forEach((ik, iv) -> {
                        if (iv != null) out.append("\n  ").append(k).append('.').append(ik).append(" = ").append(show(iv));
                    });
                } else {
                    out.append("\n  ").append(k).append(" = ").append(show(v));
                }
            });
        }

        private static String show(Object v) {
            if (v instanceof Double d && d == Math.rint(d)) return String.valueOf(d.longValue());
            if (v instanceof String s) return "\"" + s + "\"";
            return String.valueOf(v);
        }
    }

    private Inspect() {}

    public static List<Node> nodes(Object json) {
        List<Node> nodes = new ArrayList<>();
        if (!(json instanceof List<?> list)) return nodes;
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> m)) continue;
            nodes.add(new Node(String.valueOf(m.get("name")),
                m.get("key") == null ? "" : String.valueOf(m.get("key")),
                m.get("props") instanceof Map<?, ?> p ? p : Map.of(),
                m.get("state") instanceof Map<?, ?> s ? s : Map.of(),
                nodes(m.get("children"))));
        }
        return nodes;
    }

    public static List<Node> read(HotPush.Runner runner, String adb, String serial, String id, Path dir) throws HotPush.Failed {
        List<String> shell = List.of(adb, "-s", serial, "shell");
        HotPush.Result asked = runner.run(dir, join(shell, "am", "broadcast", "-a", id + ".DRAGON_INSPECT", "-p", id));
        if (asked.code() != 0 || !asked.output().contains("data=\"saved\"")) {
            throw new HotPush.Failed("The app did not answer. Open it on the device; after updating Dragon, press Run once.");
        }
        HotPush.Result tree = runner.run(dir, join(shell, "run-as", id, "cat", "files/dragon_docs/.dragon_inspect.json"));
        if (tree.code() != 0) throw new HotPush.Failed("Could not read the widget tree:\n" + tree.output().strip());
        try {
            return nodes(Json.parse(tree.output().strip()));
        } catch (RuntimeException e) {
            throw new HotPush.Failed("The widget tree could not be read. Press Run once to update the app.");
        }
    }

    private static List<String> join(List<String> first, String... rest) {
        List<String> all = new ArrayList<>(first);
        all.addAll(List.of(rest));
        return all;
    }
}
