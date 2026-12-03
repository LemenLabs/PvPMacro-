package com.pvpmacro;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * NEW (1.1.0). Restock: any STACKABLE item in the hotbar (and offhand) that drops below restockBelowPercent of its max stack
 * (default 50 = below half) is topped up from the biggest matching stack in the main inventory. Empty hotbar slots can also be refilled
 * with the same unstackable item (for example TNT minecarts) from the main inventory. One top-up per scan.
 * Done with three clicks in the player's inventory menu: pick up the source stack, put it on the low stack (that merges up
 * to the max), put whatever is left back where it came from. Toggle with the Restock key or the menu (config restockEnabled).
 * 1.2.1: it never worked because every inventory click failed (see Containers); the logic itself was fine and is unchanged.
 */
final class Restock {
    private static int cooldown = 0;
    private static int lastSrcMenu = 0;
    private static final ItemStack[] lastHotbar = new ItemStack[9];
    private static boolean hotbarSnapshotReady = false;
    private static Object trackedPlayer = null;

    private Restock() {}

    static void toggle(Minecraft mc) {
        Config c = Config.get();
        c.restockEnabled = !c.restockEnabled;
        Config.save();
        cooldown = 0;
        hotbarSnapshotReady = false;
        Steps.msg(mc, "PvP Macro: restock " + (c.restockEnabled ? "ON" : "OFF"));
    }

    static void tick(Minecraft mc, boolean macroRunning) {
        Config c = Config.get();
        if (mc.player != trackedPlayer) {
            trackedPlayer = mc.player;
            hotbarSnapshotReady = false;
            lastSrcMenu = 0;
            cooldown = 0;
        }
        if (!c.restockEnabled || macroRunning || mc.player == null || mc.gameMode == null || AutoTotem.screenOpen(mc) || !Containers.playerMenuActive(mc)) return;
        if (cooldown > 0) { cooldown--; return; }
        cooldown = Math.max(1, c.restockCheckTicks);
        if (!hotbarSnapshotReady) {
            for (int i = 0; i < 9; i++) lastHotbar[i] = mc.player.getInventory().getItem(i).copy();
            hotbarSnapshotReady = true;
        }
        if (!Containers.cursorEmpty(mc)) {
            if (lastSrcMenu > 0) {      // a previous top-up left a stack on the cursor: put it back
                Containers.click(mc, lastSrcMenu, 0, "PICKUP");
                PvpLog.info("restock: put a leftover cursor stack back");
                lastSrcMenu = 0;
            }
            return;
        }
        if (c.restockHotbar) {
            for (int i = 0; i < 9; i++) {
                ItemStack current = mc.player.getInventory().getItem(i);
                ItemStack previous = lastHotbar[i];
                if (c.restockUnstackable && current.isEmpty() && previous != null && !previous.isEmpty()
                        && previous.getMaxStackSize() == 1) {
                    if (tryRestockUnstackable(mc, previous, i)) return;
                }
                if (!current.isEmpty()) lastHotbar[i] = current.copy();
                if (tryRestock(mc, current, 36 + i)) return;
            }
        }
        if (c.restockOffhand) {
            tryRestock(mc, mc.player.getItemInHand(InteractionHand.OFF_HAND), Containers.OFFHAND_MENU_SLOT);
        }
    }

    private static boolean tryRestock(Minecraft mc, ItemStack target, int dstMenu) {
        Config c = Config.get();
        if (target.isEmpty()) return false;
        int max = target.getMaxStackSize();
        if (max <= 1) return false;                                              // not stackable
        if (target.getCount() * 100 >= max * c.restockBelowPercent) return false; // not low enough
        if (ignored(target)) return false;

        int src = -1, best = 0;                                                  // biggest matching stack in the main inventory
        for (int i = 9; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (!s.isEmpty() && s.getCount() > best && same(s, target)) { best = s.getCount(); src = i; }
        }
        if (src < 0) return false;

        int srcMenu = Containers.menuSlotOfInventoryIndex(src);
        PvpLog.info("restock: " + target + " (" + target.getCount() + "/" + max + ") from inventory slot " + src);
        if (!Containers.click(mc, srcMenu, 0, "PICKUP")) return false;           // 1) pick up the whole source stack
        lastSrcMenu = srcMenu;
        Containers.click(mc, dstMenu, 0, "PICKUP");                              // 2) drop it on the low stack: merges up to the max
        Containers.click(mc, srcMenu, 0, "PICKUP");                              // 3) put the remainder back (no-op if nothing is left)
        if (Containers.cursorEmpty(mc)) lastSrcMenu = 0;
        cooldown = Math.max(cooldown, c.restockDelayTicks);
        return true;
    }

    /** Refill an emptied hotbar slot with the same unstackable item (e.g. TNT minecart). */
    private static boolean tryRestockUnstackable(Minecraft mc, ItemStack previous, int hotbarIndex) {
        if (ignored(previous)) return false;
        for (int i = 9; i < 36; i++) {
            ItemStack candidate = mc.player.getInventory().getItem(i);
            if (!candidate.isEmpty() && candidate.getMaxStackSize() == 1 && same(candidate, previous)) {
                int sourceMenu = Containers.menuSlotOfInventoryIndex(i);
                // SWAP with button 0..8 exchanges the source inventory slot with this exact hotbar slot.
                if (Containers.click(mc, sourceMenu, hotbarIndex, "SWAP")) {
                    lastHotbar[hotbarIndex] = candidate.copy();
                    PvpLog.info("restock: replenished unstackable " + previous + " into hotbar slot " + hotbarIndex);
                    cooldown = Math.max(cooldown, Config.get().restockDelayTicks);
                    return true;
                }
                return false;
            }
        }
        return false;
    }

    private static boolean ignored(ItemStack stack) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        for (String s : Config.get().restockIgnore) {
            if (s == null) continue;
            if (s.equalsIgnoreCase(id) || ("minecraft:" + s).equalsIgnoreCase(id)) return true;
        }
        return false;
    }

    /** Same item AND same components (so different tipped arrows or enchanted books are not mixed). */
    private static boolean same(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(a, b);
    }
}
