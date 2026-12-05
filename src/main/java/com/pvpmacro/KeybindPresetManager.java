package com.pvpmacro;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Saved keybind presets, stored with Gson in config/pvpmacro_presets.json (the mod id is "pvpmacro") so they survive restarts.
 * A preset is a name plus a snapshot of every mod keybind: keybind id -> InputConstants.Key.getName() (e.g. "key.keyboard.z").
 * File format: {"version":3,"presets":[{"name":"PvP","keys":{"stun_slam":"key.keyboard.z", ...}}, ...]}.
 * A file written by 1.3.0 ({"user":{name:{id:key}}, "builtIn":..., "active":...}) is read once and its own presets are kept; the old built-in
 * layouts are dropped.
 */
final class KeybindPresetManager {
    static final class Preset {
        String name;
        LinkedHashMap<String, String> keys = new LinkedHashMap<>();
        Preset() {}
        Preset(String name, Map<String, String> keys) { this.name = name; this.keys = new LinkedHashMap<>(keys); }
    }

    private static final class FileData {
        int version = 3;
        List<Preset> presets = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static List<Preset> presets = new ArrayList<>();

    private KeybindPresetManager() {}

    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("pvpmacro_presets.json"); }

    // ------------------------------------------------------------------ disk
    static void load() {
        presets = new ArrayList<>();
        Path p = path();
        if (!Files.exists(p)) return;
        try {
            JsonElement root = JsonParser.parseString(Files.readString(p));
            if (root.isJsonObject()) {
                JsonObject o = root.getAsJsonObject();
                if (o.has("presets") && o.get("presets").isJsonArray()) {
                    FileData d = GSON.fromJson(o, FileData.class);
                    if (d != null && d.presets != null) for (Preset x : d.presets) addLoaded(x);
                } else if (o.has("user") && o.get("user").isJsonObject()) {        // 1.3.0 layout: keep the player's own presets
                    for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("user").entrySet()) {
                        if (!e.getValue().isJsonObject()) continue;
                        Preset x = new Preset(); x.name = e.getKey();
                        for (Map.Entry<String, JsonElement> k : e.getValue().getAsJsonObject().entrySet())
                            if (k.getValue().isJsonPrimitive()) x.keys.put(k.getKey(), k.getValue().getAsString());
                        addLoaded(x);
                    }
                    save();       // rewrite in the new layout
                }
            }
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("PvpMacro").warn("config/pvpmacro_presets.json could not be read ({}), keeping a copy as .bad", e.toString());
            try { Files.copy(p, p.resolveSibling("pvpmacro_presets.json.bad"), StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
            presets = new ArrayList<>();
        }
    }

    private static void addLoaded(Preset x) {
        if (x == null || x.name == null || x.name.trim().isEmpty() || x.keys == null || find(x.name) != null) return;
        x.name = x.name.trim();
        presets.add(x);
    }

    /** Writes the file (temp file first, then moved over the old one). Returns false if it failed. */
    static boolean save() {
        try {
            FileData d = new FileData();
            d.presets = presets;
            Path p = path();
            Path tmp = p.resolveSibling("pvpmacro_presets.json.tmp");
            Files.writeString(tmp, GSON.toJson(d));
            try { Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (java.nio.file.AtomicMoveNotSupportedException e) { Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING); }
            return true;
        } catch (Exception e) {
            PvpLog.info("could not save config/pvpmacro_presets.json: " + e);
            return false;
        }
    }

    // ------------------------------------------------------------------ access
    static List<Preset> list() { return Collections.unmodifiableList(presets); }

    /** Case-insensitive lookup. */
    static Preset find(String name) {
        if (name == null) return null;
        for (Preset p : presets) if (p.name.equalsIgnoreCase(name.trim())) return p;
        return null;
    }

    /**
     * Adds a preset holding the given keys. Returns null when it worked, otherwise the reason (empty name, name already used, disk error).
     * A name that already exists is refused: use overwrite() (the Overwrite button of that row) to replace it.
     */
    static String add(String rawName, Map<String, String> keys) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) return "Type a preset name first";
        if (name.length() > 32) return "Name is too long (32 characters at most)";
        if (find(name) != null) return "\"" + name + "\" already exists (use its Overwrite button)";
        presets.add(new Preset(name, keys));
        if (!save()) return "Saved in memory only: could not write the file (see latest.log)";
        return null;
    }

    /** Replaces the keys of an existing preset with these. Returns null when it worked, otherwise the reason. */
    static String overwrite(String name, Map<String, String> keys) {
        Preset p = find(name);
        if (p == null) return "Preset \"" + name + "\" no longer exists";
        p.keys = new LinkedHashMap<>(keys);
        return save() ? null : "Updated in memory only: could not write the file (see latest.log)";
    }

    /** Removes a preset and rewrites the file. Returns null when it worked, otherwise the reason. */
    static String delete(String name) {
        Preset p = find(name);
        if (p == null) return "Preset \"" + name + "\" no longer exists";
        presets.remove(p);
        return save() ? null : "Deleted in memory only: could not write the file (see latest.log)";
    }
}
