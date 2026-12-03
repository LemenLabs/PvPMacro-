# PvPMacro

Client-side Fabric macros and inventory utilities for Minecraft Java Edition 26.2.

## Included

- Stun Slam, Sword Swap, Breach Swap, Lunge Swap, Elytra Mace, Spear Mace, Riptide Mace, Pearl Catch and cart macros.
- Manual Elytra Mace mode in **General**: swaps the chest equipment through the player inventory, attacks with the mace, re-equips the Elytra, then asks vanilla to resume gliding. OFF retains the existing packet-based glide toggle method.
- Riptide Mace waits for the Riptide spin and swaps to a mace only; it does not search for a trident in the hotbar.
- Lunge holds the selected Wind Charge for 10 ticks after the spear attack.
- Restock supports both stackable low-count items and replenishing an emptied hotbar slot with the same unstackable item (for example, TNT minecarts).
- Named keybind presets with built-in layouts, save/apply, rename and delete. Switching presets snapshots the current active layout before applying the next one.
- The Keybinds tab opens Minecraft's native Controls screen and attempts to scroll to the PvP Macro category.

## Build

Requires Java 25 and the Gradle wrapper distribution configured in `gradle/wrapper/gradle-wrapper.properties`.

```sh
./gradlew build
```

The build could not be run in the current offline environment because the configured Gradle distribution was not cached.
