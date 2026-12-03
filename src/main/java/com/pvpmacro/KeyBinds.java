package com.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * NEW (1.2.0). Every keybind of the mod (macros, auto totem, restock, cancel, menu) is registered here, once, as an ordinary Minecraft
 * KeyMapping. That keeps Options > Controls working and keeps the keys saved in options.txt by the game itself, so there is a single source of
 * truth: the menu's Keybinds tab and the presets just change those same KeyMappings and then save options.
 * The KeyMapping calls that are not used anywhere else in this mod (setKey, saveString, resetMapping ...) go through Reflect, like the rest of
 * the mod does for names that could not be confirmed for 26.2: if one is missing the menu says so and the log has the reason, the build is not affected.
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

    /** Key name Minecraft uses for "no key". */
    static String unboundName() { return keyOf(GLFW.GLFW_KEY_UNKNOWN).getName(); }

    // ------------------------------------------------------------------ built-in presets (name -> id -> GLFW key; an id that is missing uses its default)
    private static final LinkedHashMap<String, Map<String, Integer>> BUILTIN = new LinkedHashMap<>();
    private static final LinkedHashMap<String, String> BUILTIN_INFO = new LinkedHashMap<>();
    static {
        BUILTIN.put(PresetStore.DEFAULT, Map.of());
        BUILTIN_INFO.put(PresetStore.DEFAULT, "Factory keys: Z X B N G C V J K L, Backspace cancels, Right Shift menu");

        LinkedHashMap<String, Integer> bottom = new LinkedHashMap<>();
        bottom.put("stun_slam", GLFW.GLFW_KEY_Z);      bottom.put("sword_swap", GLFW.GLFW_KEY_X);
        bottom.put("breach_swap", GLFW.GLFW_KEY_C);    bottom.put("lunge_swap", GLFW.GLFW_KEY_V);
        bottom.put("riptide_mace", GLFW.GLFW_KEY_B);   bottom.put("elytra_mace", GLFW.GLFW_KEY_N);
        bottom.put("insta_cart", GLFW.GLFW_KEY_M);     bottom.put("expo", GLFW.GLFW_KEY_COMMA);
        bottom.put("pearl_catch", GLFW.GLFW_KEY_PERIOD); bottom.put("spear_mace", GLFW.GLFW_KEY_SLASH);
        BUILTIN.put("Bottom Row", bottom);
        BUILTIN_INFO.put("Bottom Row", "Z X C V B N M , . / in a row along the bottom of the keyboard");

        LinkedHashMap<String, Integer> pad = new LinkedHashMap<>();
        pad.put("stun_slam", GLFW.GLFW_KEY_KP_1);      pad.put("sword_swap", GLFW.GLFW_KEY_KP_2);
        pad.put("breach_swap", GLFW.GLFW_KEY_KP_3);    pad.put("lunge_swap", GLFW.GLFW_KEY_KP_4);
        pad.put("riptide_mace", GLFW.GLFW_KEY_KP_5);   pad.put("elytra_mace", GLFW.GLFW_KEY_KP_6);
        pad.put("insta_cart", GLFW.GLFW_KEY_KP_7);     pad.put("expo", GLFW.GLFW_KEY_KP_8);
        pad.put("pearl_catch", GLFW.GLFW_KEY_KP_9);    pad.put("spear_mace", GLFW.GLFW_KEY_KP_DECIMAL); pad.put("cancel", GLFW.GLFW_KEY_KP_0);
        pad.put("auto_totem", GLFW.GLFW_KEY_KP_ADD);   pad.put("restock", GLFW.GLFW_KEY_KP_SUBTRACT);
        BUILTIN.put("Numpad", pad);
        BUILTIN_INFO.put("Numpad", "Numpad 1-9 for the macros, 0 cancels, + totem, - restock (needs Num Lock on)");

        LinkedHashMap<String, Integer> clean = new LinkedHashMap<>();
        for (String id : new String[]{"stun_slam", "sword_swap", "breach_swap", "lunge_swap", "riptide_mace", "elytra_mace",
                                      "insta_cart", "expo", "pearl_catch", "spear_mace", "auto_totem", "restock", "auto_tool", "preset_cycle"}) clean.put(id, GLFW.GLFW_KEY_UNKNOWN);
        BUILTIN.put("Clean Slate", clean);
        BUILTIN_INFO.put("Clean Slate", "Everything unbound except Backspace (cancel) and Right Shift (menu)");
    }

    static Set<String> builtInNames() { return Collections.unmodifiableSet(BUILTIN.keySet()); }
    static String builtInInfo(String name) { String s = BUILTIN_INFO.get(name); return s == null ? "" : s; }

    // ------------------------------------------------------------------ registration
    static void init() {
        PresetStore.init(FabricLoader.getInstance().getConfigDir().resolve("pvpmacro_presets.json"), builtInNames());
    }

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
    private static InputConstants.Key keyOf(int glfwKey) { return InputConstants.Type.KEYSYM.getOrCreate(glfwKey); }

    /** The key as Minecraft writes it in options.txt, e.g. "key.keyboard.z". Empty if it cannot be read. */
    static String currentName(Entry e) {
        try { return String.valueOf(invokeCompat(e.mapping, "saveString")); }
        catch (ReflectiveOperationException | RuntimeException x) {
            PvpLog.info("keybinds: cannot read current key for " + e.id + ": " + x);
            return "";
        }
    }

    static boolean isUnbound(Entry e) { String n = currentName(e); return n.isEmpty() || n.equals(unboundName()); }

    /** The key as shown to the player ("Z", "Right Shift", "Not bound"). */
    static String display(Entry e) {
        try { return ((Component) invokeCompat(e.mapping, "getTranslatedKeyMessage")).getString(); }
        catch (ReflectiveOperationException | RuntimeException x) {
            String n = currentName(e);
            return n.isEmpty() ? "?" : n.substring(n.lastIndexOf('.') + 1).toUpperCase();
        }
    }

    static boolean isDefault(Entry e) { return currentName(e).equals(nameOfCode(e.defaultKey)); }

    static String nameOfCode(int glfwKey) { return keyOf(glfwKey).getName(); }

    /** id -> key name for every keybind right now. */
    static Map<String, String> snapshot() {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        for (Entry e : ENTRIES) m.put(e.id, currentName(e));
        return m;
    }

    /** id -> key name of a built-in preset (ids it does not list use their default key). Null if there is no such built-in preset. */
    static Map<String, String> builtInKeys(String name) {
        Map<String, Integer> codes = BUILTIN.get(name);
        if (codes == null) return null;
        Map<String, String> saved = PresetStore.get().builtInKeys(name);
        if (saved != null) return saved;
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        for (Entry e : ENTRIES) m.put(e.id, nameOfCode(codes.getOrDefault(e.id, e.defaultKey)));
        return m;
    }

    /** True when the keys right now are exactly the keys of that preset (ids the preset does not mention are ignored). */
    static boolean matches(Map<String, String> preset) {
        if (preset == null) return false;
        for (Entry e : ENTRIES) {
            String want = preset.get(e.id);
            if (want != null && !want.equals(currentName(e))) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ changing
    static boolean setKey(Entry e, InputConstants.Key key) {
        try {
            invokeCompat(e.mapping, "setKey", InputConstants.Key.class, key);
            String actual = currentName(e);
            if (!key.getName().equals(actual)) {
                PvpLog.info("keybinds: setKey verification failed for " + e.id + " (wanted "
                        + key.getName() + ", got " + actual + ")");
                return false;
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException x) {
            PvpLog.info("keybinds: setKey failed for " + e.id + ": " + x);
            return false;
        }
    }

    static boolean setKeyByName(Entry e, String keyName) {
        try {
            Object key;
            try {
                key = InputConstants.class.getMethod("getKey", String.class).invoke(null, keyName);
            } catch (NoSuchMethodException missingPublic) {
                java.lang.reflect.Method parser = InputConstants.class.getDeclaredMethod("getKey", String.class);
                parser.setAccessible(true);
                key = parser.invoke(null, keyName);
            }
            if (!(key instanceof InputConstants.Key parsed)) {
                PvpLog.info("keybinds: parser returned no key for " + keyName);
                return false;
            }
            return setKey(e, parsed);
        } catch (ReflectiveOperationException | RuntimeException x) {
            PvpLog.info("keybinds: cannot read key name \"" + keyName + "\" for " + e.id + ": " + x);
            return false;
        }
    }

    static boolean setKeyboardKey(Entry e, int glfwKey) { return setKey(e, keyOf(glfwKey)); }
    static boolean setMouseButton(Entry e, int glfwButton) { return setKey(e, InputConstants.Type.MOUSE.getOrCreate(glfwButton)); }

    /** After changing any mapping: rebuild the game's key lookup table and write options.txt so the change survives a restart. Returns false if saving failed. */
    static boolean commit(Minecraft mc) {
        boolean ok = true;
        try { invokeStaticCompat(KeyMapping.class, "resetMapping"); }
        catch (ReflectiveOperationException | RuntimeException x) { ok = false; PvpLog.info("keybinds: KeyMapping.resetMapping() failed: " + x); }
        // Minecraft also maintains a separate lookup for toggle-style mappings; rebuild it as KeybindPresets does.
        try { invokeStaticCompat(KeyMapping.class, "resetToggleKeys"); }
        catch (NoSuchMethodException ignored) { /* not present on every Minecraft mapping version */ }
        catch (ReflectiveOperationException | RuntimeException x) { ok = false; PvpLog.info("keybinds: KeyMapping.resetToggleKeys() failed: " + x); }
        try { invokeCompat(mc.options, "save"); }
        catch (ReflectiveOperationException | RuntimeException x) { ok = false; PvpLog.info("keybinds: options.save() failed: " + x); }
        return ok;
    }

    /** Invoke a Minecraft method even if the current mappings expose it as non-public. */
    private static Object invokeCompat(Object target, String name, Object... args) throws ReflectiveOperationException {
        Class<?> type = target.getClass();
        while (type != null) {
            for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
                if (!method.getName().equals(name) || method.getParameterCount() != args.length) continue;
                if (!compatible(method.getParameterTypes(), args)) continue;
                method.setAccessible(true);
                return method.invoke(target, args);
            }
            type = type.getSuperclass();
        }
        throw new NoSuchMethodException(target.getClass().getName() + "." + name);
    }

    private static Object invokeCompat(Object target, String name, Class<?> parameter, Object arg)
            throws ReflectiveOperationException {
        java.lang.reflect.Method method = KeyMapping.class.getDeclaredMethod(name, parameter);
        method.setAccessible(true);
        return method.invoke(target, arg);
    }

    private static Object invokeStaticCompat(Class<?> owner, String name) throws ReflectiveOperationException {
        java.lang.reflect.Method method = owner.getDeclaredMethod(name);
        method.setAccessible(true);
        return method.invoke(null);
    }

    private static boolean compatible(Class<?>[] parameters, Object[] args) {
        if (parameters.length != args.length) return false;
        for (int i = 0; i < parameters.length; i++) {
            if (args[i] == null) { if (parameters[i].isPrimitive()) return false; }
            else if (!wrap(parameters[i]).isAssignableFrom(args[i].getClass())) return false;
        }
        return true;
    }

    private static Class<?> wrap(Class<?> c) {
        if (c == int.class) return Integer.class;
        if (c == boolean.class) return Boolean.class;
        if (c == long.class) return Long.class;
        if (c == float.class) return Float.class;
        if (c == double.class) return Double.class;
        return c;
    }

    static boolean reset(Minecraft mc, Entry e) { boolean ok = setKeyboardKey(e, e.defaultKey); return commit(mc) && ok; }

    static boolean resetAll(Minecraft mc) {
        boolean ok = true;
        for (Entry e : ENTRIES) ok &= setKeyboardKey(e, e.defaultKey);
        return commit(mc) && ok;
    }

    /** Sets every keybind the preset mentions. Returns how many could not be set (0 = all good). */
    static int apply(Minecraft mc, Map<String, String> preset) {
        if (preset == null) return 1;
        Map<String, String> before = snapshot();
        int failed = 0;
        for (Entry e : ENTRIES) {
            String name = preset.get(e.id);
            if (name != null && !setKeyByName(e, name)) failed++;
        }
        if (failed > 0) {
            for (Entry e : ENTRIES) {
                String previous = before.get(e.id);
                if (previous != null) setKeyByName(e, previous);
            }
            commit(mc);
            return failed;
        }
        return commit(mc) ? 0 : 1;
    }

    /** Switches to the next preset (built-ins first, then the player's own, wrapping around). Returns a message for the action bar. */
    static String cyclePreset(Minecraft mc) {
        PresetStore store = PresetStore.get();
        List<String> all = new ArrayList<>(builtInNames());
        all.addAll(store.userNames());
        String next = all.get((Math.max(0, all.indexOf(store.active())) + 1) % all.size());
        String snapshotError = store.snapshotActive(snapshot());
        if (snapshotError != null) return "could not save current preset: " + snapshotError;
        Map<String, String> keys = builtInKeys(next);
        if (keys == null) keys = store.userKeys(next);
        if (keys == null) return "preset " + next + " is missing";
        int failed = apply(mc, keys);
        if (failed == 0) {
            String error = store.setActive(next);
            if (error != null) return "preset " + next + " could not be saved: " + error;
        }
        return failed > 0 ? "preset " + next + " failed to apply (" + failed + " problem(s), see the log)" : "preset: " + next;
    }

    // ------------------------------------------------------------------ conflicts
    /** For every keybind of this mod that shares its key with another keybind (ours or any other in the game): what it clashes with. */
    static Map<Entry, List<String>> conflicts(Minecraft mc) {
        Map<Entry, List<String>> out = new IdentityHashMap<>();
        Map<Object, String> others = new IdentityHashMap<>();       // every mapping that is not ours -> readable name
        try {
            Object all;
            try { all = Reflect.field(mc.options, "keyMappings"); }
            catch (ReflectiveOperationException noField) { all = Reflect.invokeAny(mc.options, new String[]{"getKeyMappings", "keyMappings"}); }
            if (all instanceof Object[] arr) {
                for (Object m : arr) {
                    boolean ours = false;
                    for (Entry e : ENTRIES) if (e.mapping == m) { ours = true; break; }
                    if (!ours) others.put(m, Component.translatable(String.valueOf(Reflect.invoke(m, "getName"))).getString());
                }
            }
        } catch (ReflectiveOperationException | RuntimeException x) {
            PvpLog.info("keybinds: cannot list the game's other keybinds, only checking this mod's own: " + x);
        }
        for (Entry a : ENTRIES) {
            if (isUnbound(a)) continue;
            String key = currentName(a);
            List<String> clash = new ArrayList<>();
            for (Entry b : ENTRIES) if (b != a && !isUnbound(b) && key.equals(currentName(b))) clash.add(b.label);
            for (Map.Entry<Object, String> o : others.entrySet()) {
                try { if (key.equals(String.valueOf(Reflect.invoke(o.getKey(), "saveString")))) clash.add(o.getValue()); }
                catch (ReflectiveOperationException | RuntimeException ignored) { }
            }
            if (!clash.isEmpty()) out.put(a, clash);
        }
        return out;
    }
}
