package com.pvpmacro;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ContainerInput;

/**
 * Clicks in the player's own inventory (menu id 0, only used while no screen is open), shared by Auto Totem and Restock.
 *
 * 1.2.1 FIX (the reason Auto Totem could only use the hotbar and Restock did nothing): Minecraft 26.2 renamed ClickType to
 * net.minecraft.world.inventory.ContainerInput and the click method to MultiPlayerGameMode.handleContainerInput(int, int, int, ContainerInput, Player).
 * The old code looked for a method whose parameter type was called "ClickType", never found one, and every inventory click silently failed.
 * Both names are confirmed from the bytecode of Inventory Plus 1.9.0+26.2 and Auto Totem 1.1.0, so the call is made directly now.
 *
 * Menu slots of the player inventory menu: 0-8 crafting/armor area, 9-35 main inventory, 36-44 hotbar, 45 offhand.
 */
final class Containers {
    static final int OFFHAND_MENU_SLOT = 45;
    static final int SWAP_WITH_OFFHAND = 40;     // button value of a SWAP click that means "swap with the offhand" (vanilla)

    private Containers() {}

    /** Inventory index (0-8 hotbar, 9-35 main) to menu slot number. */
    static int menuSlotOfInventoryIndex(int invIndex) { return invIndex < 9 ? 36 + invIndex : invIndex; }

    /** One click: type is a ContainerInput name (PICKUP, SWAP, QUICK_MOVE ...), button as in vanilla (SWAP with 40 = swap with the offhand). */
    static boolean click(Minecraft mc, int menuSlot, int button, String type) {
        if (mc.player == null || mc.gameMode == null) return false;
        try {
            ContainerInput input = ContainerInput.valueOf(type);
            mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, menuSlot, button, input, mc.player);
            return true;
        } catch (RuntimeException e) {
            PvpLog.info("container click failed (" + type + " slot " + menuSlot + "): " + e);
            return false;
        }
    }

    /** True when nothing is held on the mouse cursor (or it cannot be read). */
    static boolean cursorEmpty(Minecraft mc) {
        try {
            return mc.player.containerMenu.getCarried().isEmpty();
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** True when the player's own inventory menu is the open one (no chest / crafting table / villager screen is open). */
    static boolean playerMenuActive(Minecraft mc) {
        return mc.player != null && mc.player.containerMenu == mc.player.inventoryMenu;
    }
}
