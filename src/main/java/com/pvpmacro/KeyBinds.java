package com.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every keybind of the mod is registered here, once, as an ordinary Minecraft KeyMapping, so Options > Controls keeps working and the game
 * itself keeps the keys in options.txt. The menu's Keybinds and Presets tabs change those same KeyMappings, then call commit():
 * KeyMapping.resetMapping() + Options.save().
 *
 * 1.4.0: rewritten with direct calls. KeyMapping.setKey / saveString / isDefault / isUnbound / getDefaultKey / getTranslatedKeyMessage /
 * resetMapping (static), InputConstants.getKey(String) and Options.keyMappings are all confirmed for 26.2 from the bytecode of Keybindery
 * and Inventory Plus. The built-in presets are gone: presets are now only the ones the player saves (KeybindPresetManager).
 */
final class KeyBinds {
    /** One keybind: its id (also the lang key suffix), the menu label, the default key and the registered mapping. */
    static final class Entry {
        final String id, label;
        final int defaultKey;
        KeyMapping mapping;
        Entry(String id, String label, int defaultKey) { this.id = id; this.label = label; this.defaultKey = defaultKey; }
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private KeyBinds() {}

    static void init() { KeybindPresetManager.load(); }

    /** Registers (and returns) the mapping for one keybind. Call once per id from the mod initializer. */
    static KeyMapping register(String id, String label, int defaultKey, KeyMapping.Category category) {
        Entry e = new Entry(id, label, defaultKey);
        e.mapping = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pvpmacro." + id, defaultKey, category));
        ENTRIES.add(e);
        return e.mapping;
    }

    static List<Entry> entries() { return Collections.unmodifiableList(ENTRIES); }

    static Entry byId(String id) {
        for (Entry e : ENTRIES) if (e.id.equals(id)) return e;
        return null;
    }

    // ------------------------------------------------------------------ reading
    /** The localized action name, exactly as Options > Controls shows it (lang key key.pvpmacro.<id>). */
    static String actionName(Entry e) {
        try { return Component.translatable(e.mapping.getName()).getString(); }
        catch (RuntimeException x) { return e.label; }
    }

    /** The key as Minecraft writes it in options.txt, e.g. "key.keyboard.z" (this is InputConstants.Key.getName()). */
    static String currentName(Entry e) { return e.mapping.saveString(); }

    /** The key as shown to the player ("Z", "Right Shift", "Not bound"). */
    static String display(Entry e) { return e.mapping.getTranslatedKeyMessage().getString(); }

    static boolean isDefault(Entry e) { return e.mapping.isDefault(); }
    static boolean isUnbound(Entry e) { return e.mapping.isUnbound(); }

    /** id -> key name for every keybind of the mod right now (what a preset stores). */
    static Map<String, String> snapshot() {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        for (Entry e : ENTRIES) m.put(e.id, currentName(e));
        return m;
    }

    // ------------------------------------------------------------------ changing (call commit() afterwards)
    static void setKey(Entry e, InputConstants.Key key) { e.mapping.setKey(key); }

    static void unbind(Entry e) { e.mapping.setKey(InputConstants.UNKNOWN); }

    static void resetToDefault(Entry e) { e.mapping.setKey(e.mapping.getDefaultKey()); }

    /** Sets the key from a saved name such as "key.keyboard.z" or "key.mouse.4". Returns false if the name cannot be read. */
    static boolean setKeyByName(Entry e, String keyName) {
        try {
            e.mapping.setKey(InputConstants.getKey(keyName));
            return true;
        } catch (RuntimeException x) {
            PvpLog.info("keybinds: cannot read key name \"" + keyName + "\" for " + e.id + ": " + x);
            return false;
        }
    }

    /** After changing mappings: rebuild the game's key lookup table and write options.txt so the change survives a restart. */
    static void commit(Minecraft mc) {
        KeyMapping.resetMapping();
        mc.options.save();
    }

    static void resetAll(Minecraft mc) {
        for (Entry e : ENTRIES) resetToDefault(e);
        commit(mc);
    }

    /** Sets every keybind the preset mentions (ids it does not mention stay as they are). Returns how many saved key names could not be read. */
    static int apply(Minecraft mc, Map<String, String> keys) {
        int bad = 0;
        for (Entry e : ENTRIES) {
            String name = keys.get(e.id);
            if (name != null && !setKeyByName(e, name)) bad++;
        }
        commit(mc);
        return bad;
    }

    /** True when the keys right now are exactly the keys of that saved set (ids it does not mention are ignored). */
    static boolean matches(Map<String, String> keys) {
        for (Entry e : ENTRIES) {
            String want = keys.get(e.id);
            if (want != null && !want.equals(currentName(e))) return false;
        }
        return true;
    }

    /** Switches to the next saved preset (wrapping). Returns a message for the action bar. */
    static String cyclePreset(Minecraft mc) {
        List<KeybindPresetManager.Preset> all = KeybindPresetManager.list();
        if (all.isEmpty()) return "no saved presets yet (menu > Presets)";
        int at = -1;
        for (int i = 0; i < all.size(); i++) if (matches(all.get(i).keys)) { at = i; break; }
        KeybindPresetManager.Preset next = all.get((at + 1) % all.size());
        int bad = apply(mc, next.keys);
        return bad > 0 ? "preset " + next.name + ": " + bad + " key(s) could not be read" : "preset: " + next.name;
    }

    // ------------------------------------------------------------------ conflicts
    /** True when this key is also used by any other keybind in options.keyMappings (this mod's or the game's or another mod's). */
    static boolean conflicts(Minecraft mc, Entry e) {
        return !conflictNames(mc, e).isEmpty();
    }

    /** The other keybinds that share this key. Empty if unbound or no clash. */
    static List<String> conflictNames(Minecraft mc, Entry e) {
        List<String> out = new ArrayList<>();
        if (e.mapping.isUnbound()) return out;
        String key = e.mapping.saveString();
        for (KeyMapping other : mc.options.keyMappings) {
            if (other == e.mapping || other.isUnbound()) continue;
            if (key.equals(other.saveString())) out.add(Component.translatable(other.getName()).getString());
        }
        return out;
    }

    /** Distinct clash lookup for a whole screen refresh. */
    static Map<Entry, List<String>> allConflicts(Minecraft mc) {
        Map<Entry, List<String>> out = new IdentityHashMap<>();
        for (Entry e : ENTRIES) { List<String> c = conflictNames(mc, e); if (!c.isEmpty()) out.put(e, c); }
        return out;
    }
}
