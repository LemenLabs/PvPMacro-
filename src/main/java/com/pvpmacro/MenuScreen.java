package com.pvpmacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * NEW (1.1.0). In-game menu (key: Open Menu, default Right Shift). Plain vanilla buttons only, no custom drawing.
 * Every click saves config/pvpmacro.json and takes effect straight away. Tabs: Macros, Timing, Keybinds, Presets, Inventory, General.
 * 1.4.0: the Keybinds tab edits the keys directly (click a key button, press a key / mouse button; Escape unbinds; red = shares a key with another
 * keybind; Reset per row). The Presets tab has a name box + "Add New Preset" and a list of saved presets (Apply / Overwrite / Delete), stored by KeybindPresetManager.
 * Only the Screen class itself is used directly; the buttons are built in Ui.java through reflection.
 */
public class MenuScreen extends Screen {
    static MenuScreen current;

    boolean built = false;
    int age = 0;
    /** The keybind row that is waiting for a key (null = none). */
    private KeyBinds.Entry selectedKey = null;
    private Map<KeyBinds.Entry, List<String>> conflicts = new HashMap<>();
    private final List<Runnable> refreshers = new ArrayList<>();
    private Object nameBox = null;
    private String presetName = "";
    private String presetStatus = "";
    private String keyStatus = "";
    private int tab = 0, page = 0;
    private static final String[] TABS = {"Macros", "Timing", "Keybinds", "Presets", "Inventory", "General"};
    private static final int TAB_MACROS = 0, TAB_TIMING = 1, TAB_KEYBINDS = 2, TAB_PRESETS = 3, TAB_INVENTORY = 4;

    interface Row { void add(MenuScreen screen, int x, int y); }

    public MenuScreen() {
        super(Component.literal("PvP Macro"));
        current = this;
        presetName = ""; presetStatus = "";
    }

    /** Normally called by the game when the screen opens. If that name changed, tickFallback() builds the menu instead. */
    protected void init() { build(); }

    static void tickFallback(Minecraft mc) {
        if (current == null) return;
        Object shown;
        shown = mc.gui.screen();
        if (shown != current) { current = null; return; }
        if (!current.built && ++current.age > 2) current.build();
    }

    void build() {
        built = true;
        try {
            if (nameBox != null) presetName = Ui.getText(nameBox);
            nameBox = null;
            refreshers.clear();
            Ui.clear(this);
            int cx = this.width / 2;
            int tw = 64, gap = 2, total = TABS.length * tw + (TABS.length - 1) * gap, tx = cx - total / 2;
            for (int i = 0; i < TABS.length; i++) {
                final int idx = i;
                Object b = Ui.button(this, TABS[i], tx + i * (tw + gap), 8, tw, 20, () -> { selectedKey = null; presetStatus = ""; tab = idx; page = 0; build(); });
                if (i == tab) Ui.setActive(b, false);
            }
            List<Row> rows = rowsFor(tab);
            boolean presets = tab == TAB_PRESETS;
            int top = presets ? 66 : 40;
            if (presets) addPresetTopBar(cx);
            int perPage = Math.max(3, (this.height - top - 40 - (tab == TAB_KEYBINDS || presets ? 22 : 0)) / 24);
            int pages = Math.max(1, (rows.size() + perPage - 1) / perPage);
            page = Math.min(page, pages - 1);
            int y = top;
            for (int i = page * perPage; i < Math.min(rows.size(), (page + 1) * perPage); i++) {
                rows.get(i).add(this, cx - 100, y);
                y += 24;
            }
            int fy = this.height - 26;
            if (tab == TAB_KEYBINDS || presets) {
                String text = presets ? presetStatus : keyStatus;
                if (!text.isEmpty()) Ui.setActive(Ui.button(this, text, cx - 150, fy - 24, 300, 20, () -> { }), false);
            }
            if (tab == TAB_KEYBINDS) refreshLabels();
            Ui.button(this, "Done", cx - 40, fy, 80, 20, () -> Ui.setScreen(Minecraft.getInstance(), null));
            if (pages > 1) {
                Object prev = Ui.button(this, "< Prev", cx - 130, fy, 80, 20, () -> { page--; build(); });
                Ui.setActive(prev, page > 0);
                Object next = Ui.button(this, "Next >", cx + 50, fy, 80, 20, () -> { page++; build(); });
                Ui.setActive(next, page < pages - 1);
            }
        } catch (RuntimeException e) {
            PvpLog.info("menu build failed: " + e);
        }
    }

    // ------------------------------------------------------------------ pages
    private List<Row> rowsFor(int tab) {
        Config c = Config.get();
        List<Row> r = new ArrayList<>();
        switch (tab) {
            case TAB_MACROS:  // Macros: on/off per macro (keys: Keybinds tab or Options > Controls)
                macro(r, "stun_slam", "Stun Slam"); macro(r, "sword_swap", "Sword Swap"); macro(r, "breach_swap", "Breach Swap");
                macro(r, "lunge_swap", "Lunge Swap"); macro(r, "elytra_mace", "Elytra Mace"); macro(r, "insta_cart", "Insta Cart");
                macro(r, "expo", "Xbow Cart"); macro(r, "pearl_catch", "Pearl Catch"); macro(r, "riptide_mace", "Riptide Mace");
                break;
            case TAB_TIMING:  // Timing
                r.add(ints("Swap settle (ticks)", () -> c.attributeSettleTicks, v -> c.attributeSettleTicks = v, 0, 5, 1));
                r.add(ints("Stun slam gap", () -> c.stunSlamGapTicks, v -> c.stunSlamGapTicks = v, 0, 10, 1));
                r.add(ints("Lunge select wait", () -> c.lungeSwitchWaitTicks, v -> c.lungeSwitchWaitTicks = v, 0, 10, 1));
                r.add(ints("Lunge click wait", () -> c.lungeClickWaitTicks, v -> c.lungeClickWaitTicks = v, 0, 5, 1));
                r.add(ints("Elytra mace gap (manual)", () -> c.elytraManualGapTicks, v -> c.elytraManualGapTicks = v, 0, 5, 1));
                r.add(ints("Riptide mace hold", () -> c.riptideHoldTicks, v -> c.riptideHoldTicks = v, 1, 10, 1));
                r.add(ints("Riptide wait (ticks)", () -> c.riptideArmTicks, v -> c.riptideArmTicks = v, 5, 600, 5));
                r.add(ints("Camera sync", () -> c.aimSyncTicks, v -> c.aimSyncTicks = v, 1, 10, 1));
                r.add(ints("Xbow step gap", () -> c.expoGapTicks, v -> c.expoGapTicks = v, 0, 10, 1));
                r.add(ints("Xbow fire distance", () -> c.expoAheadBlocks, v -> c.expoAheadBlocks = v, 1, 4, 1));
                r.add(toggle("Xbow uses lava", () -> c.expoUseLava, v -> c.expoUseLava = v));
                r.add(ints("Insta cart draw", () -> c.bowMinChargeTicks, v -> c.bowMinChargeTicks = v, 3, 20, 1));
                r.add(cycle("Pearl mode", () -> c.pearlCatchMode, v -> c.pearlCatchMode = v, "aim", "straight"));
                r.add(ints("Pearl delay (straight)", () -> c.pearlCatchDelayTicks, v -> c.pearlCatchDelayTicks = v, 0, 40, 1));
                r.add(ints("Pearl find wait", () -> c.pearlFindTicks, v -> c.pearlFindTicks = v, 1, 20, 1));
                break;
            case TAB_KEYBINDS:
                r.addAll(keybindRows());
                break;
            case TAB_PRESETS:
                r.addAll(presetRows());
                break;
            case TAB_INVENTORY:  // Inventory: auto totem + restock
                r.add(toggle("Auto totem", () -> c.autoTotemEnabled, v -> c.autoTotemEnabled = v));
                r.add(toggle("Totem replaces offhand", () -> c.autoTotemReplaceOffhand, v -> c.autoTotemReplaceOffhand = v));
                r.add(ints("Totem delay (ticks)", () -> c.autoTotemDelayTicks, v -> c.autoTotemDelayTicks = v, 0, 20, 1));
                r.add(toggle("Restock", () -> c.restockEnabled, v -> c.restockEnabled = v));
                r.add(ints("Restock below (%)", () -> c.restockBelowPercent, v -> c.restockBelowPercent = v, 5, 95, 5));
                r.add(toggle("Restock hotbar", () -> c.restockHotbar, v -> c.restockHotbar = v));
                r.add(toggle("Restock offhand", () -> c.restockOffhand, v -> c.restockOffhand = v));
                r.add(toggle("Restock unstackable items", () -> c.restockUnstackable, v -> c.restockUnstackable = v));
                r.add(ints("Restock delay (ticks)", () -> c.restockDelayTicks, v -> c.restockDelayTicks = v, 1, 40, 1));
                r.add(ints("Restock scan (ticks)", () -> c.restockCheckTicks, v -> c.restockCheckTicks = v, 2, 60, 2));
                break;
            default: // General
                r.add(toggle("Restore hotbar slot", () -> c.restoreSlot, v -> c.restoreSlot = v));
                r.add(ints("Queued key presses", () -> c.chainQueueSize, v -> c.chainQueueSize = v, 0, 5, 1));
                r.add(toggle("Elytra guard", () -> c.elytraGuard, v -> c.elytraGuard = v));
                r.add(toggle("Mace macros in flight", () -> c.flightMaceMacros, v -> c.flightMaceMacros = v));
                r.add(toggle("Manual Elytra Mace", () -> c.manualElytraMace, v -> {
                    c.manualElytraMace = v;
                    c.elytraMaceMode = v ? "chestplate" : "packet";
                }));
                r.add(toggle("Pause Attribute Swap", () -> c.attributeSwapCompat, v -> c.attributeSwapCompat = v));
                r.add(toggle("Log every step", () -> c.logSteps, v -> c.logSteps = v));
                r.add(toggle("Progress line", () -> c.showProgress, v -> c.showProgress = v));
                r.add(action("Reset ALL settings (not keys)", () -> { Config.resetToDefaults(); if (current != null) current.build(); }));
                break;
        }
        return r;
    }

    // ------------------------------------------------------------------ Keybinds tab
    private List<Row> keybindRows() {
        List<Row> rows = new ArrayList<>();
        for (KeyBinds.Entry e : KeyBinds.entries()) {
            rows.add((s, x, y) -> {
                int cx = s.width / 2;
                Ui.setActive(Ui.button(s, KeyBinds.actionName(e), cx - 135, y, 105, 20, () -> { }), false);        // action name
                Object keyButton = Ui.button(s, KeyBinds.display(e), cx - 28, y, 100, 20, () -> {
                    selectedKey = selectedKey == e ? null : e;                                                       // listening state
                    keyStatus = selectedKey == null ? "" : "Press a key or mouse button for " + KeyBinds.actionName(e) + " (Esc unbinds)";
                    refreshLabels(); rebuildStatus();
                });
                Object resetButton = Ui.button(s, "Reset", cx + 75, y, 55, 20, () -> {
                    KeyBinds.resetToDefault(e);
                    KeyBinds.commit(Minecraft.getInstance());
                    if (selectedKey == e) selectedKey = null;
                    keyStatus = "";
                    refreshLabels(); rebuildStatus();
                });
                refreshers.add(() -> {
                    Ui.setLabel(keyButton, keyLabel(e));
                    Ui.setActive(resetButton, !KeyBinds.isDefault(e));                                               // disabled at its default
                });
            });
        }
        rows.add(action("Reset ALL PvP Macro keys", () -> {
            KeyBinds.resetAll(Minecraft.getInstance());
            selectedKey = null; keyStatus = "All PvP Macro keys reset to their defaults";
            build();
        }));
        return rows;
    }

    private net.minecraft.network.chat.Component keyLabel(KeyBinds.Entry e) {
        String k = KeyBinds.display(e);
        if (e == selectedKey) return Component.literal("> " + k + " <").withStyle(ChatFormatting.YELLOW);
        if (conflicts.containsKey(e)) return Component.literal(k).withStyle(ChatFormatting.RED);
        return Component.literal(k);
    }

    /** Re-reads every key from the game (so labels always show what options.txt will contain) and recomputes the red conflict marks. */
    private void refreshLabels() {
        conflicts = KeyBinds.allConflicts(Minecraft.getInstance());
        for (Runnable r : refreshers) {
            try { r.run(); } catch (RuntimeException ex) { PvpLog.info("menu: label refresh failed: " + ex); }
        }
    }

    /** The status line is a widget, so changing its text means rebuilding the page (the page and listening state are kept). */
    private void rebuildStatus() { build(); }

    private void bindCaptured(InputConstants.Key key) {
        KeyBinds.Entry e = selectedKey;
        if (e == null) return;
        if (key == null) KeyBinds.unbind(e); else KeyBinds.setKey(e, key);
        KeyBinds.commit(Minecraft.getInstance());                    // KeyMapping.resetMapping() + options.save()
        selectedKey = null;
        conflicts = KeyBinds.allConflicts(Minecraft.getInstance());
        List<String> clash = conflicts.get(e);
        keyStatus = clash == null ? "" : KeyBinds.actionName(e) + " shares its key with: " + String.join(", ", clash);
        build();
    }

    /** While a key button is listening: Escape unbinds (the screen stays open), any other key binds. Otherwise normal screen behaviour. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (selectedKey != null && tab == TAB_KEYBINDS) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) bindCaptured(null);
            else bindCaptured(InputConstants.getKey(event));
            return true;
        }
        if (tab == TAB_PRESETS && nameBox != null && (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
            addPreset();
            return true;
        }
        return super.keyPressed(event);
    }

    /** While a key button is listening any mouse button binds. The click that starts listening is handled by the button itself. */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (selectedKey != null && tab == TAB_KEYBINDS) {
            bindCaptured(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Mouse wheel scrolls the list (page by page). Not an @Override on purpose: if the game's wheel signature differs this is simply unused. */
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0) return false;
        page = Math.max(0, page + (scrollY < 0 ? 1 : -1));
        build();                       // build() clamps the page to the last one
        return true;
    }

    // ------------------------------------------------------------------ Presets tab
    private void addPresetTopBar(int cx) {
        nameBox = Ui.editBox(this, cx - 135, 40, 160, 20, presetName, 32);
        Ui.button(this, "Add New Preset", cx + 29, 40, 106, 20, this::addPreset);
    }

    private void addPreset() {
        if (nameBox != null) presetName = Ui.getText(nameBox);
        String err = KeybindPresetManager.add(presetName, KeyBinds.snapshot());
        if (err == null) { presetStatus = "Saved preset \"" + presetName.trim() + "\""; presetName = ""; }
        else presetStatus = err;                                    // the typed name stays so it can be fixed
        build();
    }

    private List<Row> presetRows() {
        List<Row> rows = new ArrayList<>();
        List<KeybindPresetManager.Preset> all = KeybindPresetManager.list();
        if (all.isEmpty()) rows.add(info("No presets yet: type a name and press Add New Preset"));
        for (KeybindPresetManager.Preset p : new ArrayList<>(all)) {
            final String name = p.name;
            rows.add((s, x, y) -> {
                int cx = s.width / 2;
                String shown = (KeyBinds.matches(p.keys) ? "* " : "") + name;
                Ui.setActive(Ui.button(s, shown, cx - 135, y, 100, 20, () -> { }), false);
                Ui.button(s, "Apply", cx - 33, y, 48, 20, () -> {
                    int bad = KeyBinds.apply(Minecraft.getInstance(), p.keys);
                    presetStatus = bad == 0 ? "Applied \"" + name + "\"" : "Applied \"" + name + "\" but " + bad + " key(s) could not be read (see latest.log)";
                    build();
                });
                Ui.button(s, "Overwrite", cx + 17, y, 66, 20, () -> {
                    String err = KeybindPresetManager.overwrite(name, KeyBinds.snapshot());
                    presetStatus = err == null ? "Updated \"" + name + "\" with the current keys" : err;
                    build();
                });
                Ui.button(s, "Delete", cx + 85, y, 50, 20, () -> {
                    String err = KeybindPresetManager.delete(name);
                    presetStatus = err == null ? "Deleted \"" + name + "\"" : err;
                    build();
                });
            });
        }
        return rows;
    }

    private static void macro(List<Row> rows, String id, String label) {
        rows.add(toggle(label, () -> Config.get().isMacroEnabled(id), v -> Config.get().macroEnabled.put(id, v)));
    }

    // ------------------------------------------------------------------ row builders
    private static Row toggle(String name, BooleanSupplier get, Consumer<Boolean> set) {
        return (s, x, y) -> {
            Object[] ref = new Object[1];
            ref[0] = Ui.button(s, name + ": " + (get.getAsBoolean() ? "ON" : "OFF"), x, y, 200, 20, () -> {
                set.accept(!get.getAsBoolean());
                Config.save();
                Ui.setLabel(ref[0], name + ": " + (get.getAsBoolean() ? "ON" : "OFF"));
            });
        };
    }

    private static Row ints(String name, IntSupplier get, IntConsumer set, int min, int max, int step) {
        return (s, x, y) -> {
            Object[] ref = new Object[1];
            Runnable refresh = () -> Ui.setLabel(ref[0], name + ": " + get.getAsInt());
            Ui.button(s, "-", x, y, 24, 20, () -> { set.accept(Math.max(min, get.getAsInt() - step)); Config.save(); refresh.run(); });
            ref[0] = Ui.button(s, name + ": " + get.getAsInt(), x + 26, y, 148, 20, () -> { });
            Ui.button(s, "+", x + 176, y, 24, 20, () -> { set.accept(Math.min(max, get.getAsInt() + step)); Config.save(); refresh.run(); });
        };
    }

    private static Row cycle(String name, Supplier<String> get, Consumer<String> set, String... options) {
        return (s, x, y) -> {
            Object[] ref = new Object[1];
            ref[0] = Ui.button(s, name + ": " + get.get(), x, y, 200, 20, () -> {
                int at = 0;
                for (int i = 0; i < options.length; i++) if (options[i].equalsIgnoreCase(get.get())) at = i;
                set.accept(options[(at + 1) % options.length]);
                Config.save();
                Ui.setLabel(ref[0], name + ": " + get.get());
            });
        };
    }

    static Row action(String name, Runnable run) {
        return (s, x, y) -> Ui.button(s, name, x, y, 200, 20, run);
    }

    /** NEW (1.2.0). A greyed-out button used as a text line (the menu has no custom drawing). */
    static Row info(String text) {
        return (s, x, y) -> Ui.setActive(Ui.button(s, text, x, y, 200, 20, () -> { }), false);
    }
}
