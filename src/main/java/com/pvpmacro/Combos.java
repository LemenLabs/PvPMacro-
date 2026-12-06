package com.pvpmacro;

import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import java.util.List;
import java.util.function.Predicate;
import static com.pvpmacro.Steps.*;

public final class Combos {
    private static final Predicate<ItemStack> MACE = item(Items.MACE);
    private static final Predicate<ItemStack> SWORD = s -> s.is(ItemTags.SWORDS);
    private static final Predicate<ItemStack> AXE = s -> s.is(ItemTags.AXES);
    private static final Predicate<ItemStack> SPEAR = s -> s.is(ItemTags.SPEARS);
    private static Config c() { return Config.get(); }

    /**
     * 1.0.12: true when you are gliding in an elytra. Then the mace macros (stun slam, sword swap, breach swap) do the elytra mace
     * trick around their hits: leave the glide by packet right before the first hit, resume it right after the last one, because the
     * server refuses mace smash hits while you glide. Switch off with flightMaceMacros=false. This setting is independent of the
     * Manual Elytra Mace toggle, which only changes the Elytra Mace macro itself.
     */
    private static boolean manualMode() {
        return c().manualElytraMace || "chestplate".equalsIgnoreCase(c().elytraMaceMode) || "manual".equalsIgnoreCase(c().elytraMaceMode);
    }

    /** Gliding + Manual Elytra Mace ON: the chestplate goes on FIRST, together with the first slot switch of the macro (same tick), so the server has ticked the glide off by the time of the hit. */
    private static void beginGlideLeave(java.util.List<Step> steps) {
        if (manualMode()) {
            steps.add(rememberOrigSlot());
            steps.add(equipChestItem("chestplate", chestplate()));
            steps.add(armElytraRestore());
        }
    }

    /** Right before the first hit: manual = wait until a tick has passed since the chestplate went on (usually already true), otherwise the packet glide exit. */
    private static void finishGlideLeave(java.util.List<Step> steps, GlideMemo glide) {
        if (manualMode()) steps.add(waitSinceArm(() -> c().elytraManualGapTicks));
        else steps.add(exitGlide(glide));
    }

    /** After the last hit: elytra back on and glide restarted in the same tick (manual), or the packet resume. */
    private static void returnToGlide(java.util.List<Step> steps, GlideMemo glide) {
        if (manualMode()) {
            steps.add(restoreOrigSlot());          // your item is back in hand right after the hit, before the glide restart settles
            steps.add(equipChestItem("elytra", item(Items.ELYTRA)));
            steps.add(elytraRestored());
            steps.add(startFallFlying());
        } else {
            steps.add(resumeGlide(glide));
        }
    }

    private static boolean flying() {
        Minecraft mc = Minecraft.getInstance();
        return c().flightMaceMacros && mc != null && mc.player != null && mc.player.isFallFlying()
                && mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
    }

    /** Axe swap + click on one tick, mace swap + click on the next tick (stunSlamGapTicks adds extra ticks between). While gliding: with the glide exit/resume. */
    public static List<Step> stunSlam() {
        boolean fly = flying();
        GlideMemo glide = new GlideMemo();
        java.util.ArrayList<Step> steps = new java.util.ArrayList<>();
        if (fly) beginGlideLeave(steps);
        steps.add(slot("axe", AXE));
        if (fly) finishGlideLeave(steps, glide);
        steps.add(attack());
        steps.add(waitTicks(() -> 1 + c().stunSlamGapTicks));
        steps.add(slot("mace", MACE));
        steps.add(attack());
        if (fly) returnToGlide(steps, glide);
        return steps;
    }

    /**
     * Attribute swap: sword hit damage, Density mace enchants.
     * CHANGED: now follows the same order as the Attribute Swap mod: hold the base weapon (sword), then in ONE tick
     * select the enchant weapon (mace) -> attack -> select the base weapon again. The old order was
     * sword -> attack -> mace, which hit with the sword and only picked the mace up afterwards.
     */
    public static List<Step> swordSwap() {
        Steps.SlotMemo base = new Steps.SlotMemo();
        boolean fly = flying();
        GlideMemo glide = new GlideMemo();
        java.util.ArrayList<Step> steps = new java.util.ArrayList<>();
        if (fly) beginGlideLeave(steps);
        steps.add(baseSlot("sword", base, () -> c().attributeSettleTicks, SWORD));
        if (fly) finishGlideLeave(steps, glide);
        steps.add(slot("mace", withEnchant(MACE, Enchantments.DENSITY), MACE));
        steps.add(attack());
        steps.add(backToBase(base));
        if (fly) returnToGlide(steps, glide);
        return steps;
    }

    /** Attribute swap: sword hit that applies the Breach mace's armour bypass. CHANGED: same order fix as swordSwap. */
    public static List<Step> breachSwap() {
        Steps.SlotMemo base = new Steps.SlotMemo();
        boolean fly = flying();
        GlideMemo glide = new GlideMemo();
        java.util.ArrayList<Step> steps = new java.util.ArrayList<>();
        if (fly) beginGlideLeave(steps);
        steps.add(baseSlot("sword", base, () -> c().attributeSettleTicks, SWORD));
        if (fly) finishGlideLeave(steps, glide);
        steps.add(slot("Breach mace", withEnchant(MACE, Enchantments.BREACH)));
        steps.add(attack());
        steps.add(backToBase(base));
        if (fly) returnToGlide(steps, glide);
        return steps;
    }

    /**
     * Lunge swap (1.2.0: held key). Attribute swap like Sword Swap: select the wind charge (food if configured / no wind charge) as the
     * base item, then in ONE tick swap to the Lunge spear, click, and swap back to the base item. NEW: the base item then STAYS selected
     * for as long as the activation key is held (holdBase), instead of the old previous-slot restore right after the click. When the key
     * is released (or after a 60 second safety limit, or a screen opens, or you pick another slot yourself) the macro ends and the
     * runner puts the item you started with back. A quick tap therefore behaves like the old single attack: swap, click, swap back, restore.
     * If the wind charge is not already held it is selected and the macro waits lungeSwitchWaitTicks (default 3) so the server really
     * has it in hand before the spear swap. After the hit there is NO fixed hold any more (1.4.0): the item stays selected only while the key is held. (If the game's startAttack() cannot be called, the click is queued and the swap back
     * happens on the next tick; see Steps.clickAttack.)
     *
     * @param keyDown true while the activation key is physically held
     */
    public static List<Step> lungeSwap(java.util.function.BooleanSupplier keyDown) {
        Predicate<ItemStack> wind = item(Items.WIND_CHARGE);
        Steps.SlotMemo base = new Steps.SlotMemo();
        Step hold = c().lungeSwapPrefersWindCharge
                ? baseSlot("wind charge / food", base, () -> Steps.ticksToDelay(c().lungeSwitchWaitTicks), wind, food())
                : baseSlot("food / wind charge", base, () -> Steps.ticksToDelay(c().lungeSwitchWaitTicks), food(), wind);
        return List.of(requireHunger(6, "Lunge"), hold,
                       slot("spear", withEnchant(SPEAR, Enchantments.LUNGE), SPEAR), clickAttack(),
                       waitTicks(() -> c().lungeClickWaitTicks),
                       backToBase(base),
                       holdBase(keyDown, base, () -> 0, () -> Steps.HOLD_HARD_CAP_TICKS));
    }

    /**
     * Riptide Mace (1.4.3): nothing else. Press the key while the riptide is carrying you into someone: it selects the mace, hits what is under
     * the crosshair, and your starting item is put back in the same tick. Only a mace in the hotbar is needed.
     */
    public static List<Step> riptideMace() {
        return List.of(slot("mace", MACE), attack());
    }

    /**
     * Reach Swap (1.4.7), done exactly like you do it by hand: select the spear and let the game pick the target with the SPEAR's reach
     * (that needs one game tick, the crosshair target is only refreshed once per tick); then, in ONE tick, switch to the mace and left-click
     * (the click runs after the switch, so it is a mace hit on the target the spear reach found), and switch back to the item you had before.
     */
    public static List<Step> spearToMace() {
        return List.of(rememberOrigSlot(), slot("spear", SPEAR), waitTicks(() -> Math.max(1, c().reachSwapWaitTicks)),
                slot("mace", MACE), clickAttack(), restoreOrigSlot());
    }

    /**
     * Elytra mace. You equip the elytra and rocket down yourself, then press this key.
     * Manual mode (General toggle ON): swap the actual chest equipment to a chestplate, hit with the mace, restore the Elytra,
     * then request a normal glide start. OFF retains the packet-based glide-toggle path and does not change the chest equipment.
     */
    public static List<Step> elytraMace(Minecraft mc) {
        if (!mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            return List.of(abortWith("PvP Macro: elytra mace needs the elytra equipped"));
        }
        if (c().manualElytraMace || "chestplate".equalsIgnoreCase(c().elytraMaceMode)
                || "manual".equalsIgnoreCase(c().elytraMaceMode)) {
            // 1.4.0 quick manual sequence. Tick 1: chestplate on (so the glide flag drops). Tick 1 + gap (default 1 = the very next tick,
            // the minimum the server needs to tick the glide flag off): mace, hit, elytra back on and the glide restart ALL in the same tick,
            // nothing waits after the hit. Packets of one tick reach the server in order, so the hit lands while the chestplate is still worn.
            // 1.4.6: the mace is also selected in tick 1, so tick 2 is only: hit, your item back, elytra on, glide restart (the minimum possible).
            return List.of(
                    rememberOrigSlot(),
                    equipChestItem("chestplate", chestplate()),
                    armElytraRestore(),               // if the macro stops from here on (no mace, error, cancel) the runner puts the elytra back
                    slot("mace", MACE),
                    waitSinceArm(() -> c().elytraManualGapTicks),
                    attack(),
                    restoreOrigSlot(),
                    equipChestItem("elytra", item(Items.ELYTRA)),
                    elytraRestored(),
                    startFallFlying()
            );
        }
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("elytramaceattack")) {
            PvpLog.info("WARNING: the Elytra Mace Attack mod is installed; if its toggle is ON it also sends glide packets "
                    + "around this hit and they can cancel each other. Turn its toggle OFF (its default key is Z).");
        }
        GlideMemo glide = new GlideMemo();
        return List.of(slot("mace", MACE), exitGlide(glide), attack(), resumeGlide(glide));
    }

    /** Place the rail (ANY rail in the hotbar), place the TNT minecart, THEN draw the bow minimally and shoot it at the cart. */
    public static List<Step> instaCart() {
        return List.of(slot("rail", rails()), placeAtCrosshair(),
                       slot("TNT minecart", item(Items.TNT_MINECART)), useOnLastPlaced(),
                       slot("bow", item(Items.BOW)), useAndHold(), pause(() -> c().bowMinChargeTicks), release());
    }

    /**
     * Xbow (crossbow cart; internal id "expo"), reworked in 1.0.5:
     * rail, TNT minecart, flint and steel (or lava) on the ground between YOU and the cart, camera aimed at the cart,
     * loaded crossbow, camera back. expoAheadBlocks = how many blocks from the cart toward you the fire goes.
     */
    public static List<Step> expo() {
        Steps.LookMemo look = new Steps.LookMemo();
        Step gap = waitTicks(() -> c().expoGapTicks);
        Step aimWait = waitTicks(() -> Math.max(1, c().aimSyncTicks));
        java.util.ArrayList<Step> steps = new java.util.ArrayList<>();
        steps.add(optional(rememberLook(look, () -> true)));
        steps.add(slot("rail", rails())); steps.add(label("rail", placeAtCrosshair())); steps.add(gap);
        steps.add(slot("TNT minecart", item(Items.TNT_MINECART))); steps.add(label("cart", useOnLastPlaced())); steps.add(gap);
        // 1.0.11: use what is actually in the hotbar. The config only says which one you prefer.
        boolean lava = c().expoUseLava;
        boolean haveLava = hotbarHas(item(Items.LAVA_BUCKET)), haveFlint = hotbarHas(item(Items.FLINT_AND_STEEL));
        if (lava && !haveLava && haveFlint) lava = false;
        else if (!lava && !haveFlint && haveLava) lava = true;
        if (lava) {
            steps.add(slot("lava bucket", item(Items.LAVA_BUCKET)));
            steps.add(optional(lookAtFireSpot(() -> c().expoAheadBlocks))); steps.add(aimWait);
            steps.add(label("lava", use())); steps.add(gap);
        } else {
            steps.add(slot("flint and steel", item(Items.FLINT_AND_STEEL)));
            steps.add(optional(lookAtFireSpot(() -> c().expoAheadBlocks))); steps.add(aimWait);   // same aiming as the lava path
            steps.add(label("fire", useAtFireSpot(() -> c().expoAheadBlocks))); steps.add(gap);
        }
        steps.add(optional(label("aim", lookAtCart()))); steps.add(aimWait);
        steps.add(slot("loaded crossbow", item(Items.CROSSBOW))); steps.add(label("shot", use()));
        steps.add(optional(restoreLook(look)));
        return steps;
    }

    /** Pearl straight up (you aim), then the wind charge after pearlCatchDelayTicks (default 20 = one second). */
    public static List<Step> pearlCatch() {
        if ("straight".equalsIgnoreCase(c().pearlCatchMode)) {            // old behaviour: both thrown along your look direction
            return List.of(slot("ender pearl", item(Items.ENDER_PEARL)), use(),
                           waitTicks(() -> c().pearlCatchDelayTicks),
                           slot("wind charge", item(Items.WIND_CHARGE)), use());
        }
        // 1.0.9 default "aim": throw the pearl in ANY direction, wait for it to appear, aim at where it is going, throw the wind charge.
        Steps.LookMemo look = new Steps.LookMemo();
        Steps.PearlMemo pearl = new Steps.PearlMemo();
        Step aimWait = waitTicks(() -> Math.max(1, c().aimSyncTicks));
        return List.of(optional(rememberLook(look, () -> true)),
                       rememberPearls(pearl),
                       slot("ender pearl", item(Items.ENDER_PEARL)), label("pearl", use()),
                       findPearl(pearl, () -> c().pearlFindTicks),
                       optional(label("aim", lookAtPearl(pearl, () -> Math.max(1, c().aimSyncTicks)))), aimWait,
                       slot("wind charge", item(Items.WIND_CHARGE)), label("wind", use()),
                       optional(restoreLook(look)));
    }

    /** Auto elytra guard: back to the chestplate before the 1 second durability tick. */
    public static List<Step> elytraGuard() {
        return List.of(slot("chestplate", chestplate()), use());
    }
}
