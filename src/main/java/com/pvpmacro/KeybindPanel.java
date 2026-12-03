package com.pvpmacro;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * NEW (1.2.0). The "Keybinds" and "Presets" tabs of the menu.
 *
 * Keybinds: one row per keybind (click it, then press the new key; Delete unbinds), a Reset button per row, and a Reset ALL row.
 * A key that two features share is marked in red and listed at the top. Rebinding reads the keyboard / mouse straight from GLFW (polled once
 * per tick while a row is waiting for a key), so it does not depend on how the game names its key-press handler.
 *
 * Presets: built-in layouts and named user layouts, with explicit Apply; user layouts can be renamed and deleted. The active layout is
 * snapshotted before switching so edits are preserved. Key mappings are rebuilt and options.txt is saved after every successful apply.
 */
final class KeybindPanel {
    private enum Naming { NONE, NEW, RENAME }

    private static int capturing = -1;                       // index into KeyBinds.entries() of the row waiting for a key, or -1
    private static final boolean[] prevKey = new boolean[GLFW.GLFW_KEY_LAST + 1];
    private static final boolean[] prevMouse = new boolean[GLFW.GLFW_MOUSE_BUTTON_LAST + 1];
    private static long windowHandle = 0L;

    private static String status = "";
    private static String pendingDelete = null;
    private static Naming naming = Naming.NONE;
    private static String renameFrom = null;
    private static Object nameBox = null, nameInfo = null;
    private static boolean boxFailed = false;

    private KeybindPanel() {}

    /** Forget any half-finished action (menu opened, or another tab was picked). */
    static void reset() {
        capturing = -1; status = ""; pendingDelete = null; naming = Naming.NONE; renameFrom = null; nameBox = null; nameInfo = null; boxFailed = false;
    }

    private static void rebuild() { MenuScreen m = MenuScreen.current; if (m != null) m.build(); }

    // ================================================================== Keybinds tab
    static List<MenuScreen.Row> keybindRows() {
        List<MenuScreen.Row> rows = new ArrayList<>();
        rows.add(MenuScreen.info("Use Minecraft's own Controls screen to change PvP Macro keys."));
        rows.add(MenuScreen.action("Open Minecraft Controls (PvP Macro category)", KeybindPanel::openNativeControls));
        rows.add(MenuScreen.action("Reset ALL PvP Macro keys", () -> {
            boolean ok = KeyBinds.resetAll(Minecraft.getInstance());
            status = ok ? "All PvP Macro keys reset to defaults" : "Reset failed (see latest.log)";
            rebuild();
        }));
        return rows;
    }

    /**
     * Open the real vanilla keybind screen. Its buttons implement the same click-to-rebind,
     * conflict highlighting and reset behaviour as every other Minecraft control.
     */
    private static void openNativeControls() {
        Minecraft mc = Minecraft.getInstance();
        try {
            String[] candidates = {
                "net.minecraft.client.gui.screens.options.controls.KeyBindsScreen",
                "net.minecraft.client.gui.screens.options.controls.KeybindsScreen",
                "net.minecraft.client.gui.screens.options.controls.ControlsScreen"
            };
            for (String name : candidates) {
                try {
                    Class<?> screenClass = Class.forName(name);
                    for (java.lang.reflect.Constructor<?> ctor : screenClass.getDeclaredConstructors()) {
                        Class<?>[] p = ctor.getParameterTypes();
                        if (p.length == 2 && p[0].isAssignableFrom(MenuScreen.class)
                                && p[1].isInstance(mc.options)) {
                            ctor.setAccessible(true);
                            Object screen = ctor.newInstance(MenuScreen.current, mc.options);
                            Ui.setScreen(mc, (net.minecraft.client.gui.screens.Screen) screen);
                            scrollToPvPMacroCategory(screen);
                            return;
                        }
                    }
                } catch (ClassNotFoundException ignored) {
                    // Try the next known vanilla class name.
                }
            }
            // Fallback: at least open vanilla Options; the user can select Controls there.
            Class<?> optionsScreen = Class.forName("net.minecraft.client.gui.screens.options.OptionsScreen");
            for (java.lang.reflect.Constructor<?> ctor : optionsScreen.getDeclaredConstructors()) {
                Class<?>[] p = ctor.getParameterTypes();
                if (p.length == 2 && p[0].isAssignableFrom(MenuScreen.class)
                        && p[1].isInstance(mc.options)) {
                    ctor.setAccessible(true);
                    Object screen = ctor.newInstance(MenuScreen.current, mc.options);
                    Ui.setScreen(mc, (net.minecraft.client.gui.screens.Screen) screen);
                    return;
                }
            }
            throw new NoSuchMethodException("Could not find the vanilla keybind/options screen constructor");
        } catch (ReflectiveOperationException | RuntimeException e) {
            PvpLog.info("could not open vanilla keybind screen: " + e);
            status = "Could not open Minecraft Controls (see latest.log)";
            rebuild();
        }
    }

    /** The PvP Macro category is alphabetically near the bottom of the native Controls list. */
    private static void scrollToPvPMacroCategory(Object screen) {
        for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
            for (java.lang.reflect.Field field : type.getDeclaredFields()) {
                if (!field.getType().getSimpleName().toLowerCase().contains("keybind")
                        && !field.getType().getSimpleName().toLowerCase().contains("keylist")) continue;
                try {
                    field.setAccessible(true);
                    Object list = field.get(screen);
                    if (list == null) continue;
                    for (java.lang.reflect.Method method : list.getClass().getMethods()) {
                        if (method.getName().equals("setScrollAmount") && method.getParameterCount() == 1
                                && (method.getParameterTypes()[0] == double.class || method.getParameterTypes()[0] == float.class)) {
                            if (method.getParameterTypes()[0] == float.class) method.invoke(list, Float.MAX_VALUE);
                            else method.invoke(list, Double.MAX_VALUE);
                            PvpLog.info("keybinds: scrolled native Controls to the PvP Macro category");
                            return;
                        }
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    PvpLog.info("keybinds: could not scroll native Controls to PvP Macro: " + e);
                }
            }
        }
    }

    /** "! Stun Slam / Sword Swap: Z", at most two lines (+ a count). Each clashing key is listed once. */
    private static List<String> conflictLines(List<KeyBinds.Entry> entries, Map<KeyBinds.Entry, List<String>> clashes) {
        List<String> lines = new ArrayList<>();
        if (clashes.isEmpty()) return lines;
        Map<String, List<String>> byKey = new LinkedHashMap<>();       // key name -> everything on it
        for (KeyBinds.Entry e : entries) {
            List<String> with = clashes.get(e);
            if (with == null) continue;
            List<String> group = byKey.computeIfAbsent(KeyBinds.display(e), k -> new ArrayList<>());
            if (!group.contains(e.label)) group.add(e.label);
            for (String other : with) if (!group.contains(other)) group.add(other);
        }
        int shown = 0;
        for (Map.Entry<String, List<String>> g : byKey.entrySet()) {
            if (shown++ == 2) { lines.add("§c+" + (byKey.size() - 2) + " more shared key(s)"); break; }
            lines.add("§c! " + String.join(" / ", g.getValue()) + ": " + g.getKey());
        }
        return lines;
    }

    private static void toggleCapture(int index) {
        if (capturing == index) { capturing = -1; status = ""; rebuild(); return; }
        Minecraft mc = Minecraft.getInstance();
        long w = window(mc);
        if (w == 0L) { status = "Cannot read the keyboard (see the log)"; rebuild(); return; }
        for (int k = GLFW.GLFW_KEY_SPACE; k <= GLFW.GLFW_KEY_LAST; k++) prevKey[k] = GLFW.glfwGetKey(w, k) == GLFW.GLFW_PRESS;     // keys already down do not count
        for (int b = 0; b <= GLFW.GLFW_MOUSE_BUTTON_LAST; b++) prevMouse[b] = GLFW.glfwGetMouseButton(w, b) == GLFW.GLFW_PRESS;
        capturing = index;
        status = "";
        rebuild();
    }

    /** Called every client tick while the menu is open (MenuScreen.tickFallback). Binds the first new key or mouse button pressed. */
    static void tick(Minecraft mc) {
        if (capturing < 0) return;
        List<KeyBinds.Entry> entries = KeyBinds.entries();
        if (capturing >= entries.size()) { capturing = -1; return; }
        long w = window(mc);
        if (w == 0L) { capturing = -1; status = "Cannot read the keyboard (see the log)"; rebuild(); return; }

        int key = -1, button = -1;
        for (int k = GLFW.GLFW_KEY_SPACE; k <= GLFW.GLFW_KEY_LAST; k++) {
            boolean down = GLFW.glfwGetKey(w, k) == GLFW.GLFW_PRESS;
            if (down && !prevKey[k] && key < 0 && k != GLFW.GLFW_KEY_ESCAPE && k != GLFW.GLFW_KEY_TAB) key = k;   // Esc closes the menu, Tab moves the focus
            prevKey[k] = down;
        }
        for (int b = 2; b <= GLFW.GLFW_MOUSE_BUTTON_LAST; b++) {      // buttons 0 and 1 (left / right) are the menu's own
            boolean down = GLFW.glfwGetMouseButton(w, b) == GLFW.GLFW_PRESS;
            if (down && !prevMouse[b] && button < 0) button = b;
            prevMouse[b] = down;
        }
        if (key < 0 && button < 0) return;

        KeyBinds.Entry e = entries.get(capturing);
        boolean ok;
        if (key == GLFW.GLFW_KEY_DELETE) ok = KeyBinds.setKeyboardKey(e, GLFW.GLFW_KEY_UNKNOWN);
        else if (key >= 0) ok = KeyBinds.setKeyboardKey(e, key);
        else ok = KeyBinds.setMouseButton(e, button);
        ok &= KeyBinds.commit(mc);
        capturing = -1;
        status = ok ? e.label + " = " + KeyBinds.display(e) : "Could not change the key (see the log)";
        rebuild();
    }

    private static long window(Minecraft mc) {
        if (windowHandle != 0L) return windowHandle;
        try {
            Object win = Reflect.invokeAny(mc, new String[]{"getWindow"});
            windowHandle = ((Number) Reflect.invokeAny(win, new String[]{"handle", "getWindow", "window"})).longValue();
        } catch (ReflectiveOperationException | RuntimeException x) {
            PvpLog.info("keybinds: cannot get the window handle: " + x);
        }
        return windowHandle;
    }

    // ================================================================== Presets tab
    static List<MenuScreen.Row> presetRows() {
        if (naming != Naming.NONE) return namingRows();
        PresetStore store = PresetStore.get();
        List<MenuScreen.Row> rows = new ArrayList<>();
        String active = store.active();
        boolean modified = !KeyBinds.matches(keysOf(store, active));
        rows.add(MenuScreen.info("Active preset: " + active + (modified ? " (edited)" : "")));
        if (!status.isEmpty()) rows.add(MenuScreen.info(status));
        rows.add(MenuScreen.action("+ Create preset from current keybinds", () -> startNaming(Naming.NEW, null)));
        rows.add(MenuScreen.info("Built-in layouts"));
        for (String name : KeyBinds.builtInNames()) {
            final String n = name;
            rows.add((screen, x, y) -> {
                boolean on = n.equalsIgnoreCase(active);
                Ui.button(screen, (on ? "> " : "") + n, x, y, 144, 20, () -> load(n, keysOf(store, n)));
                Ui.button(screen, "Apply", x + 148, y, 52, 20, () -> load(n, keysOf(store, n)));
            });
        }
        rows.add(MenuScreen.info("Your saved presets"));
        if (store.userNames().isEmpty()) rows.add(MenuScreen.info("(none yet — create one above)"));
        for (String name : store.userNames()) {
            final String n = name;
            rows.add((screen, x, y) -> {
                boolean on = n.equalsIgnoreCase(active);
                Ui.button(screen, (on ? "> " : "") + n, x, y, 76, 20, () -> load(n, store.userKeys(n)));
                Ui.button(screen, "Apply", x + 78, y, 42, 20, () -> load(n, store.userKeys(n)));
                Ui.button(screen, "Rename", x + 122, y, 42, 20, () -> startNaming(Naming.RENAME, n));
                boolean confirm = n.equals(pendingDelete);
                Ui.button(screen, confirm ? "Sure?" : "Del", x + 166, y, 34, 20, () -> {
                    if (!confirm) { pendingDelete = n; status = "Click Del again to delete " + n; rebuild(); return; }
                    boolean wasActive = n.equalsIgnoreCase(store.active());
                    String err = store.delete(n);
                    if (err == null && wasActive) {
                        int failed = KeyBinds.apply(Minecraft.getInstance(), KeyBinds.builtInKeys(PresetStore.DEFAULT));
                        if (failed > 0) err = "Deleted, but Default keys could not be fully applied";
                    }
                    pendingDelete = null; status = err != null ? err : "Deleted " + n; rebuild();
                });
            });
        }
        return rows;
    }

    private static Map<String, String> keysOf(PresetStore store, String name) {
        Map<String, String> keys = KeyBinds.builtInKeys(name);
        return keys != null ? keys : store.userKeys(name);
    }

    private static void load(String name, Map<String, String> keys) {
        pendingDelete = null;
        capturing = -1;
        if (keys == null) { status = "Preset " + name + " has no keys"; rebuild(); return; }
        Minecraft mc = Minecraft.getInstance();
        String snapshotError = PresetStore.get().snapshotActive(KeyBinds.snapshot());
        if (snapshotError != null) { status = "Could not save current preset: " + snapshotError; rebuild(); return; }
        int failed = KeyBinds.apply(mc, keys);
        if (failed > 0) {
            status = "Could not fully apply " + name + " (" + failed + " problem(s)); previous active preset kept";
        } else {
            String err = PresetStore.get().setActive(name);
            status = err != null ? err : "Applied " + name;
        }
        rebuild();
    }

    private static void startNaming(Naming mode, String from) {
        pendingDelete = null; capturing = -1; status = "";
        naming = mode; renameFrom = from; boxFailed = false; nameBox = null; nameInfo = null;
        rebuild();
    }

    private static List<MenuScreen.Row> namingRows() {
        List<MenuScreen.Row> rows = new ArrayList<>();
        final boolean isNew = naming == Naming.NEW;
        rows.add(MenuScreen.info(isNew
                ? "Name this preset (saves your current macro keys)"
                : "Rename preset"));
        rows.add((s, x, y) -> {
            nameBox = Ui.editBox(s, x, y, 200, 20, isNew ? suggestName() : renameFrom, PresetStore.MAX_NAME);
            boxFailed = nameBox == null;
        });
        rows.add((s, x, y) -> {
            nameInfo = Ui.button(s, boxFailed ? "No text box: will auto-name" : "Type a name", x, y + 2, 200, 20, () -> { });
            Ui.setActive(nameInfo, false);
        });
        rows.add((s, x, y) -> {
            Ui.button(s, isNew ? "Save preset" : "Rename", x, y + 4, 98, 20, KeybindPanel::confirmNaming);
            Ui.button(s, "Cancel", x + 102, y + 4, 98, 20, () -> { naming = Naming.NONE; status = ""; rebuild(); });
        });
        return rows;
    }

    private static String suggestName() {
        PresetStore store = PresetStore.get();
        for (int n = 1; n < 100; n++) {
            String name = "Preset " + n;
            if (!store.hasUser(name) && !store.isBuiltIn(name)) return name;
        }
        return "Preset";
    }

    private static void confirmNaming() {
        PresetStore store = PresetStore.get();
        boolean isNew = naming == Naming.NEW;
        String text = nameBox != null ? Ui.getText(nameBox) : (isNew ? suggestName() : null);
        if (text == null) { Ui.setLabel(nameInfo, "§cNo text box"); return; }
        String clean = PresetStore.cleanName(text);
        boolean overwrite = isNew && store.hasUser(clean);
        String snapshotError = isNew ? store.snapshotActive(KeyBinds.snapshot()) : null;
        if (snapshotError != null) { Ui.setLabel(nameInfo, "§c" + snapshotError); return; }
        String err = isNew ? store.save(text, KeyBinds.snapshot()) : store.rename(renameFrom, text);
        if (err != null) { Ui.setLabel(nameInfo, "§c" + err); return; }
        status = isNew ? (overwrite ? "Overwrote " : "Saved ") + clean : "Renamed to " + clean;
        naming = Naming.NONE;
        rebuild();
    }
}
