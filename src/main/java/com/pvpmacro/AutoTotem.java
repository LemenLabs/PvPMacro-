package com.pvpmacro;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * NEW (1.0.5). Keeps a totem of undying in the offhand while switched on (keybind, off by default).
 * 1.2.1: inventory totems work now. The cause of "hotbar only" was in Containers (26.2 renamed ClickType to ContainerInput, so no click was ever sent).
 *   1) the offhand is checked first, then the hotbar, then the main inventory (first match in that order)
 *   2) one inventory click "swap with offhand" (ContainerInput.SWAP, button 40) moves the totem from ANY of those slots, no screen needed
 *   3) fallback, hotbar totems only: select the slot, send the swap-hands packet (same packet Auto Totem 1.1.0 uses), select the old slot again
 * After a move the code waits a few ticks and checks the offhand; after 3 failed moves in a row it stops trying until you toggle it
 * or the offhand changes, so it can never spam inventory clicks.
 */
final class AutoTotem {
    private static int waited = 0;
    private static boolean warned = false;
    private static int cooldown = 0;       // ticks to leave the inventory alone after a move
    private static int failStreak = 0;     // moves in a row that did not end with a totem in the offhand

    private AutoTotem() {}

    static void toggle(Minecraft mc) {
        Config c = Config.get();
        c.autoTotemEnabled = !c.autoTotemEnabled;
        Config.save();
        waited = 0; cooldown = 0; failStreak = 0; warned = false;
        Steps.msg(mc, "PvP Macro: auto totem " + (c.autoTotemEnabled ? "ON" : "OFF"));
    }

    private static int check = 0;
    private static boolean reportedNone = false;

    static void tick(Minecraft mc, boolean macroRunning) {
        if (mc.player == null || mc.gameMode == null) return;
        if (check > 0 && --check == 0) {   // a few ticks after a move: tell the player what happened
            boolean ok = mc.player.getItemInHand(InteractionHand.OFF_HAND).is(Items.TOTEM_OF_UNDYING);
            failStreak = ok ? 0 : failStreak + 1;
            Steps.msg(mc, ok ? "PvP Macro: auto totem equipped" : "PvP Macro: auto totem sent a swap but the offhand is still not a totem");
        }
        if (!Config.get().autoTotemEnabled || macroRunning || screenOpen(mc) || !Containers.playerMenuActive(mc)) return;
        if (cooldown > 0) { cooldown--; return; }
        ItemStack off = mc.player.getItemInHand(InteractionHand.OFF_HAND);
        if (off.is(Items.TOTEM_OF_UNDYING)) { waited = 0; reportedNone = false; failStreak = 0; return; }
        if (failStreak >= 3) return;      // gave up after 3 failed moves (toggle auto totem off and on to try again)
        if (!off.isEmpty() && !Config.get().autoTotemReplaceOffhand) { waited = 0; return; }
        int slot = findTotem(mc);
        if (slot < 0) {
            waited = 0;
            if (!reportedNone) { reportedNone = true; Steps.msg(mc, "PvP Macro: auto totem on, but no totem in your inventory"); }
            return;
        }
        reportedNone = false;
        if (++waited <= Config.get().autoTotemDelayTicks) return;
        waited = 0;
        moveToOffhand(mc, slot);
        cooldown = 6;                     // one move at a time: wait for the result before looking again
        check = 4;
    }

    static boolean screenOpen(Minecraft mc) {
        return mc.gui.screen() != null;   // 26.2: the open screen lives on Minecraft.gui (Gui.screen()), not on Minecraft
    }

    /** Inventory index 0-8 = hotbar, 9-35 = main inventory. The hotbar is searched first. */
    private static int findTotem(Minecraft mc) {
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getItem(i).is(Items.TOTEM_OF_UNDYING)) return i;
        }
        return -1;
    }

    /**
     * 1.1.0: inventory totems work too. First choice for ANY slot (hotbar or main inventory): one click in the inventory menu,
     * ClickType.SWAP with button 40 (= swap with the offhand), through Containers. Fallback for hotbar totems only: select the slot,
     * send the swap-hands packet, select the old slot again.
     */
    private static void moveToOffhand(Minecraft mc, int invSlot) {
        int menuSlot = Containers.menuSlotOfInventoryIndex(invSlot);
        if (Containers.click(mc, menuSlot, Containers.SWAP_WITH_OFFHAND, "SWAP")) {
            PvpLog.info("auto totem: swapped inventory slot " + invSlot + " (menu slot " + menuSlot + ") with the offhand");
            return;
        }
        if (invSlot < 9) {
            int prev = mc.player.getInventory().getSelectedSlot();
            SlotSync.select(mc, invSlot);
            boolean sent = sendSwapHands(mc);
            SlotSync.select(mc, prev);
            PvpLog.info("auto totem: swap-hands packet " + (sent ? "sent" : "NOT sent"));
            if (!sent && !warned) { warned = true; Steps.msg(mc, "PvP Macro: auto totem cannot move items on this version (see the log)"); }
        } else {
            PvpLog.info("auto totem: the inventory click failed for an inventory totem (see the log lines above)");
            if (!warned) { warned = true; Steps.msg(mc, "PvP Macro: auto totem could not move a totem out of your inventory (see the log)"); }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean sendSwapHands(Minecraft mc) {
        try {
            Class<?> packetClass = Class.forName("net.minecraft.network.protocol.game.ServerboundPlayerActionPacket");
            Class<?> action = Class.forName("net.minecraft.network.protocol.game.ServerboundPlayerActionPacket$Action");
            Object swap = Enum.valueOf((Class<Enum>) action, "SWAP_ITEM_WITH_OFFHAND");
            Object packet = null;
            for (Constructor<?> c : packetClass.getConstructors()) {
                Class<?>[] t = c.getParameterTypes();
                if (t.length == 3 && t[0] == action && t[1] == BlockPos.class && t[2] == Direction.class) {
                    packet = c.newInstance(swap, BlockPos.ZERO, Direction.DOWN);
                    break;
                }
                if (t.length == 4 && t[0] == action && t[1] == BlockPos.class && t[2] == Direction.class && t[3] == int.class) {
                    packet = c.newInstance(swap, BlockPos.ZERO, Direction.DOWN, 0);
                    break;
                }
            }
            var conn = mc.getConnection();
            if (packet == null || conn == null) return false;
            conn.send((Packet<?>) packet);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            PvpLog.info("auto totem: swap-hands packet failed: " + e);
            return false;
        }
    }
}
