package com.pvpmacro;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * NEW (1.2.1). Auto tool: while you hold the attack button on a block, the best hotbar tool for that block is selected, and your previous slot comes
 * back when you stop mining. Off by default (config autoToolEnabled, menu Inventory tab, or the Auto Tool key).
 * Written from scratch; the behaviour (skip in creative and while sneaking, best destroy speed, prefer tools that drop the block) follows Inventory Plus.
 *
 * Rules:
 *  - never while a macro runs, while a screen is open, in creative, or while sneaking (sneak = "use what I hold")
 *  - candidates are the 9 hotbar slots; a tool that is about to break (3 or less durability left) is skipped
 *  - a tool that is the correct tool for the block's drops beats one that is not; then the higher destroy speed wins; the held slot wins ties
 *  - if the player changes the hotbar slot themselves while a tool is auto-selected, nothing is forced back
 */
final class AutoToolSwitch {
    private static int autoSlot = -1;        // slot this class selected, -1 = none
    private static int returnSlot = -1;      // slot to go back to
    private static int idleTicks = 0;

    private AutoToolSwitch() {}

    static void toggle(Minecraft mc) {
        Config c = Config.get();
        c.autoToolEnabled = !c.autoToolEnabled;
        Config.save();
        if (!c.autoToolEnabled) forget();
        Steps.msg(mc, "PvP Macro: auto tool " + (c.autoToolEnabled ? "ON" : "OFF"));
    }

    private static void forget() { autoSlot = -1; returnSlot = -1; idleTicks = 0; }

    static void tick(Minecraft mc, boolean macroRunning) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) { forget(); return; }
        Config cfg = Config.get();
        if (!cfg.autoToolEnabled || macroRunning || AutoTotem.screenOpen(mc) || mc.player.isCreative() || mc.player.isShiftKeyDown()) {
            giveBack(mc);
            return;
        }
        int held = mc.player.getInventory().getSelectedSlot();
        if (autoSlot >= 0 && held != autoSlot) forget();        // the player picked another slot: leave it alone

        BlockState state = null;
        if (mc.options.keyAttack.isDown() && mc.hitResult instanceof BlockHitResult hit) {
            BlockPos pos = hit.getBlockPos();
            state = mc.level.getBlockState(pos);
            if (state.isAir()) state = null;
        }
        if (state == null) {
            if (autoSlot >= 0 && ++idleTicks > Math.max(0, cfg.autoToolReturnTicks)) giveBack(mc);
            return;
        }
        idleTicks = 0;

        int best = bestSlot(mc, state, held);
        if (best < 0 || best == held) return;
        if (autoSlot < 0) returnSlot = held;                    // remember where we came from only on the first switch of a mining run
        SlotSync.select(mc, best);
        autoSlot = best;
        PvpLog.info("auto tool: slot " + best + " for " + state.getBlock());
    }

    private static void giveBack(Minecraft mc) {
        if (autoSlot >= 0 && returnSlot >= 0 && mc.player != null
                && mc.player.getInventory().getSelectedSlot() == autoSlot && returnSlot != autoSlot) {
            SlotSync.select(mc, returnSlot);
            PvpLog.info("auto tool: back to slot " + returnSlot);
        }
        forget();
    }

    /** Best hotbar slot for the block, or -1 when nothing beats bare-hand speed. */
    private static int bestSlot(Minecraft mc, BlockState state, int held) {
        int best = -1;
        boolean bestCorrect = false;
        float bestSpeed = 1.0f;                                  // bare hand
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.isEmpty()) continue;
            if (s.getMaxDamage() > 0 && s.getMaxDamage() - s.getDamageValue() <= 3) continue;     // about to break
            float speed = s.getDestroySpeed(state);
            boolean correct = s.isCorrectToolForDrops(state);
            boolean better = best < 0
                    ? (speed > 1.0f || correct)
                    : (correct != bestCorrect ? correct : (speed > bestSpeed + 0.001f || (Math.abs(speed - bestSpeed) <= 0.001f && i == held)));
            if (better) { best = i; bestSpeed = speed; bestCorrect = correct; }
        }
        // when the held item is just as good, keep it (no needless switching)
        if (best >= 0 && best != held) {
            ItemStack h = mc.player.getInventory().getItem(held);
            if (!h.isEmpty() && !(h.getMaxDamage() > 0 && h.getMaxDamage() - h.getDamageValue() <= 3)
                    && h.isCorrectToolForDrops(state) == bestCorrect && Math.abs(h.getDestroySpeed(state) - bestSpeed) <= 0.001f) return held;
        }
        return best;
    }
}
