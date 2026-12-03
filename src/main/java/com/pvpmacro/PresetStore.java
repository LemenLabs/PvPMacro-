package com.pvpmacro;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * NEW (1.2.0). The user's own keybind presets, saved to config/pvpmacro_presets.json (separate from pvpmacro.json so a config reset
 * never deletes them). A preset maps a keybind id ("stun_slam") to a key name as Minecraft writes it in options.txt ("key.keyboard.z").
 * The built-in presets live in KeyBinds and are never written here; their names are "reserved" so a user preset cannot shadow them.
 * Pure Java (no Minecraft classes) so it can be tested on its own. Every change is written to disk straight away.
 */
final class PresetStore {
    static final String DEFAULT = "Default";
    static final int MAX_NAME = 16;
    static final int MAX_PRESETS = 30;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static PresetStore instance;

    // ---- saved to disk ----
    private String active = DEFAULT;
    private LinkedHashMap<String, LinkedHashMap<String, String>> user = new LinkedHashMap<>();
    // Built-in layouts can also remember edits to the active layout, matching KeybindPresets' snapshot-before-switch behaviour.
    private LinkedHashMap<String, LinkedHashMap<String, String>> builtIn = new LinkedHashMap<>();

    // ---- not saved ----
    private transient Path file;
    private transient Set<String> reserved = Set.of();

    private PresetStore() {}

    /** Called once at start-up (KeyBinds.init). */
    static void init(Path file, Set<String> reservedNames) { instance = loadFrom(file, reservedNames); }

    static PresetStore get() {
        if (instance == null) throw new IllegalStateException("PresetStore.init() was not called");
        return instance;
    }

    static PresetStore loadFrom(Path file, Set<String> reservedNames) {
        PresetStore s = null;
        if (Files.exists(file)) {
            try {
                s = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), PresetStore.class);
            } catch (Exception e) {
                PvpLog.info("presets file could not be read (" + e + "), keeping a copy as pvpmacro_presets.json.bad");
                try { Files.copy(file, file.resolveSibling(file.getFileName() + ".bad"), StandardCopyOption.REPLACE_EXISTING); } catch (IOException ignored) {}
            }
        }
        if (s == null) s = new PresetStore();
        s.file = file;
        s.reserved = reservedNames;
        s.repair();
        return s;
    }

    /** Fixes anything a hand-edited or old file could contain (null maps, bad names, a preset that no longer exists as the active one). */
    private void repair() {
        if (user == null) user = new LinkedHashMap<>();
        if (builtIn == null) builtIn = new LinkedHashMap<>();
        LinkedHashMap<String, LinkedHashMap<String, String>> cleanBuiltIn = new LinkedHashMap<>();
        for (Map.Entry<String, LinkedHashMap<String, String>> e : builtIn.entrySet()) {
            String name = findIgnoreCase(reserved, e.getKey());
            if (name == null || e.getValue() == null) continue;
            LinkedHashMap<String, String> keys = new LinkedHashMap<>();
            for (Map.Entry<String, String> k : e.getValue().entrySet()) if (k.getKey() != null && k.getValue() != null) keys.put(k.getKey(), k.getValue());
            cleanBuiltIn.put(name, keys);
        }
        builtIn = cleanBuiltIn;
        LinkedHashMap<String, LinkedHashMap<String, String>> clean = new LinkedHashMap<>();
        for (Map.Entry<String, LinkedHashMap<String, String>> e : user.entrySet()) {
            String name = cleanName(e.getKey());
            if (name.isEmpty() || isBuiltIn(name) || e.getValue() == null || containsIgnoreCase(clean.keySet(), name)) continue;
            LinkedHashMap<String, String> keys = new LinkedHashMap<>();
            for (Map.Entry<String, String> k : e.getValue().entrySet()) if (k.getKey() != null && k.getValue() != null) keys.put(k.getKey(), k.getValue());
            clean.put(name, keys);
        }
        user = clean;
        if (active == null || !(isBuiltIn(active) || user.containsKey(active))) active = DEFAULT;
    }

    // ------------------------------------------------------------------ queries
    String active() { return active; }
    List<String> userNames() { return new ArrayList<>(user.keySet()); }
    boolean hasUser(String name) { return user.containsKey(name); }
    boolean isBuiltIn(String name) { return containsIgnoreCase(reserved, name); }
    Map<String, String> userKeys(String name) { LinkedHashMap<String, String> m = user.get(name); return m == null ? null : new LinkedHashMap<>(m); }
    Map<String, String> builtInKeys(String name) {
        String canonical = findIgnoreCase(reserved, name);
        LinkedHashMap<String, String> m = canonical == null ? null : builtIn.get(canonical);
        return m == null ? null : new LinkedHashMap<>(m);
    }

    /** Save edits to the currently active layout before another layout is applied. */
    String snapshotActive(Map<String, String> keys) {
        if (keys == null) return "No current keybinds to save";
        if (isBuiltIn(active)) builtIn.put(canonicalBuiltIn(active), new LinkedHashMap<>(keys));
        else if (user.containsKey(active)) user.put(active, new LinkedHashMap<>(keys));
        else return "Active preset does not exist";
        return write();
    }

    /** Trims, drops control characters and the section sign (it would colour the label), collapses spaces. */
    static String cleanName(String raw) {
        if (raw == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : raw.toCharArray()) if (c >= 32 && c != 127 && c != '§') b.append(c);
        String n = b.toString().trim().replaceAll("\\s+", " ");
        return n.length() > MAX_NAME ? n.substring(0, MAX_NAME).trim() : n;
    }

    // ------------------------------------------------------------------ changes (each one saves). They return an error text, or null on success.
    /** Saves the given keys as a user preset. An existing USER preset with the same name is overwritten; built-in names are refused. */
    String save(String rawName, Map<String, String> keys) {
        String name = cleanName(rawName);
        if (name.isEmpty()) return "Type a name first";
        if (isBuiltIn(name)) return "\"" + name + "\" is a built-in preset name";
        String existing = findIgnoreCase(user.keySet(), name);
        if (existing != null) name = existing;                                   // same name, different case: overwrite that one
        else if (user.size() >= MAX_PRESETS) return "Too many presets (max " + MAX_PRESETS + ")";
        user.put(name, new LinkedHashMap<>(keys));
        active = name;
        return write();
    }

    String rename(String from, String rawTo) {
        if (!user.containsKey(from)) return "That preset no longer exists";
        String to = cleanName(rawTo);
        if (to.isEmpty()) return "Type a name first";
        if (isBuiltIn(to)) return "\"" + to + "\" is a built-in preset name";
        String clash = findIgnoreCase(user.keySet(), to);
        if (clash != null && !clash.equals(from)) return "\"" + clash + "\" already exists";
        LinkedHashMap<String, LinkedHashMap<String, String>> next = new LinkedHashMap<>();     // keep the list order
        for (Map.Entry<String, LinkedHashMap<String, String>> e : user.entrySet()) next.put(e.getKey().equals(from) ? to : e.getKey(), e.getValue());
        user = next;
        if (active.equals(from)) active = to;
        return write();
    }

    String delete(String name) {
        if (user.remove(name) == null) return "That preset no longer exists";
        if (active.equals(name)) active = DEFAULT;
        return write();
    }

    String setActive(String name) {
        if (!isBuiltIn(name) && !user.containsKey(name)) return "That preset does not exist";
        active = isBuiltIn(name) ? canonicalBuiltIn(name) : name;
        return write();
    }

    private String canonicalBuiltIn(String name) { String c = findIgnoreCase(reserved, name); return c == null ? name : c; }

    // ------------------------------------------------------------------ disk
    private String write() {
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(this), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return null;
        } catch (IOException | RuntimeException e) {
            PvpLog.info("could not save the presets file: " + e);
            return "Could not save presets (see the log)";
        }
    }

    private static boolean containsIgnoreCase(Set<String> set, String s) { return findIgnoreCase(set, s) != null; }
    private static String findIgnoreCase(Set<String> set, String s) {
        if (s == null) return null;
        String l = s.toLowerCase(Locale.ROOT);
        for (String x : set) if (x.toLowerCase(Locale.ROOT).equals(l)) return x;
        return null;
    }
}
