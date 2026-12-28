package org.dragonlang.studio.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the language itself offers, read from language.txt. */
public final class Language {
    /** `params` is null for a value such as PI. */
    public record Entry(String name, String params, String about) {}

    private static final Map<String, List<Entry>> ALL = read();

    private Language() {}

    private static Map<String, List<Entry>> read() {
        Map<String, List<Entry>> all = new LinkedHashMap<>();
        try (InputStream in = Language.class.getResourceAsStream("/dragon/language.txt");
             BufferedReader lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            List<Entry> section = null;
            for (String line; (line = lines.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                if (line.startsWith("[")) {
                    section = new ArrayList<>();
                    all.put(line.substring(1, line.length() - 1), section);
                    continue;
                }
                int gap = line.indexOf("  ");
                String head = line.substring(0, gap);
                int open = head.indexOf('(');
                section.add(new Entry(open < 0 ? head : head.substring(0, open),
                    open < 0 ? null : head.substring(open + 1, head.length() - 1), line.substring(gap).strip()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return all;
    }

    private static List<Entry> section(String name) {
        return ALL.getOrDefault(name, List.of());
    }

    public static List<Entry> types() { return section("types"); }
    public static List<Entry> functions() { return section("functions"); }

    /** Methods of a "text", "list" or "map". */
    public static List<Entry> methods(String kind) { return section(kind); }

    /** Functions of a built-in module; empty when there is no such module. */
    public static List<Entry> module(String name) { return section("module " + name); }

    public static List<String> modules() {
        return ALL.keySet().stream().filter(k -> k.startsWith("module ")).map(k -> k.substring(7)).toList();
    }
}
