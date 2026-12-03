package com.pvpmacro;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Keybinds are registered through KeyBinds (so the menu's Keybinds / Presets tabs can manage them) and can also be rebound in
 * Options > Controls > PvP Macro. Auto totem and restock are unbound by default.
 */
public class PvpMacroMod implements ClientModInitializer {
    private final MacroRunner runner = new MacroRunner();
    private final List<KeyMapping> keys = new ArrayList<>();
    /** The action gets the macro's own key mapping, so a macro can look at whether its key is still held (Lunge Swap). */
    private final List<BiFunction<Minecraft, KeyMapping, List<Step>>> actions = new ArrayList<>();
    private KeyMapping cancelKey;
    private KeyMapping autoTotemKey;
    private KeyMapping restockKey;
    private KeyMapping menuKey;
    private KeyMapping presetKey;
    private KeyMapping autoToolKey;
    private final List<String> ids = new ArrayList<>();
    private KeyMapping.Category category;
    private int glideTicks = 0;

    private void add(String id, String label, int defaultKey, BiFunction<Minecraft, KeyMapping, List<Step>> action) {
        keys.add(KeyBinds.register(id, label, defaultKey, category));
        actions.add(action);
        ids.add(id);
    }

    @Override
    public void onInitializeClient() {
        Config.load();
        KeyBinds.init();
        category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("pvpmacro", "main"));

        add("stun_slam",    "Stun Slam",    GLFW.GLFW_KEY_Z, (mc, key) -> Combos.stunSlam());
        add("sword_swap",   "Sword Swap",   GLFW.GLFW_KEY_X, (mc, key) -> Combos.swordSwap());
        add("breach_swap",  "Breach Swap",  GLFW.GLFW_KEY_B, (mc, key) -> Combos.breachSwap());
        add("lunge_swap",   "Lunge Swap",   GLFW.GLFW_KEY_N, (mc, key) -> Combos.lungeSwap(key::isDown));   // held key keeps the wind charge selected
        add("elytra_mace",  "Elytra Mace",  GLFW.GLFW_KEY_G, (mc, key) -> Combos.elytraMace(mc));
        add("insta_cart",   "Insta Cart",   GLFW.GLFW_KEY_C, (mc, key) -> Combos.instaCart());
        add("expo",         "Xbow Cart",    GLFW.GLFW_KEY_V, (mc, key) -> Combos.expo());
        add("pearl_catch",  "Pearl Catch",  GLFW.GLFW_KEY_J, (mc, key) -> Combos.pearlCatch());
        add("riptide_mace", "Riptide Mace", GLFW.GLFW_KEY_K, (mc, key) -> Combos.riptideMace());
        add("spear_mace", "Spear Mace", GLFW.GLFW_KEY_L, (mc, key) -> Combos.spearMace());
        cancelKey = KeyBinds.register("cancel", "Cancel Macro", GLFW.GLFW_KEY_BACKSPACE, category);

        // Auto totem toggle and restock toggle: unbound by default (bind them in the menu's Keybinds tab or in Controls). Menu key: Right Shift.
        autoTotemKey = KeyBinds.register("auto_totem", "Auto Totem", GLFW.GLFW_KEY_UNKNOWN, category);
        restockKey = KeyBinds.register("restock", "Restock", GLFW.GLFW_KEY_UNKNOWN, category);
        autoToolKey = KeyBinds.register("auto_tool", "Auto Tool", GLFW.GLFW_KEY_UNKNOWN, category);
        presetKey = KeyBinds.register("preset_cycle", "Next Preset", GLFW.GLFW_KEY_UNKNOWN, category);
        menuKey = KeyBinds.register("open_menu", "Open Menu", GLFW.GLFW_KEY_RIGHT_SHIFT, category);

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        if (mc.player == null) { runner.reset(); glideTicks = 0;  return; }   // left the world: drop any half-run macro

        if (cancelKey.consumeClick()) runner.cancel(mc);
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i).consumeClick()) {
                final int idx = i;
                if (Config.get().isMacroEnabled(ids.get(i))) runner.press(mc, m -> actions.get(idx).apply(m, keys.get(idx)));
                else Steps.msg(mc, "PvP Macro: " + KeyBinds.byId(ids.get(i)).label + " is switched off in the menu");
            }
        }
        Diagnostics.runOnce(mc);
        runner.tick(mc);
        if (autoTotemKey.consumeClick()) AutoTotem.toggle(mc);
        if (autoToolKey.consumeClick()) AutoToolSwitch.toggle(mc);
        if (presetKey.consumeClick()) {
            if (runner.running()) Steps.msg(mc, "PvP Macro: finish the running macro before switching presets");
            else Steps.msg(mc, "PvP Macro: " + KeyBinds.cyclePreset(mc));
        }
        boolean busy = runner.running();
        AutoTotem.tick(mc, busy);
        if (restockKey.consumeClick()) Restock.toggle(mc);
        Restock.tick(mc, busy);
        AutoToolSwitch.tick(mc, runner.running());
        if (menuKey.consumeClick() && !AutoTotem.screenOpen(mc)) Ui.setScreen(mc, new MenuScreen());
        MenuScreen.tickFallback(mc);

        // Elytra guard: when low, swap back to the chestplate before the 1 second durability tick.
        Config cfg = Config.get();
        ItemStack chest = mc.player.getItemBySlot(EquipmentSlot.CHEST);
        if (cfg.elytraGuard && mc.player.isFallFlying() && chest.is(Items.ELYTRA)) {
            glideTicks++;
            double left = 1.0 - (double) chest.getDamageValue() / Math.max(1, chest.getMaxDamage());
            if (left < cfg.lowElytraFraction && glideTicks >= cfg.elytraGuardTick && !runner.running()) {
                runner.start(mc, Combos.elytraGuard());
                glideTicks = 0;
            }
        } else {
            glideTicks = 0;
        }
    }
}
