# PvPMacro 1.3.0 changes

## Elytra Mace
- The macro remains named **Elytra Mace** and keeps its existing keybind.
- The **Manual Elytra Mace** toggle remains in General. ON now swaps the chest equipment through the player inventory (Elytra off, chestplate on), performs the mace strike, restores the Elytra, and requests a normal vanilla glide start only when vanilla's glide precondition passes.
- OFF keeps the existing packet-based glide-toggle method. The toggle no longer disables packet handling for the separate Stun Slam / Sword Swap / Breach Swap flight behaviour.

## Combat macros
- Lunge Wind Charge hold is fixed at 10 ticks after the spear hit.
- Riptide Mace uses the existing spin-aware hit-swap step and only searches for a mace; it does not require a trident in the hotbar.
- Added **Spear Mace** (spear hit followed by a mace hit), default key L.
- Pearl Catch now snapshots existing pearls, tracks the newly spawned local pearl, and uses a discrete moving-intercept calculation with pearl drag/gravity and player movement. This is an independent implementation informed by the behaviour visible in MaceHelper; no MaceHelper classes or proprietary code are included.

## Inventory and keybinds
- Restock can replenish an emptied hotbar slot with the same unstackable item from the main inventory, including TNT minecarts.
- Removed the unused inventory-sort configuration and unregistered sorting prototype.
- Presets now include the built-in layouts and named user layouts. The current active layout is snapshotted before switching; applying a preset updates key mappings, rebuilds Minecraft's key lookup tables, and saves options. Failed applications roll back to the previous key assignments.
- The Keybinds button opens Minecraft's native Controls screen and attempts to scroll to the PvP Macro category.
- Added keybind category translations and the new Spear Mace mapping.

## Verification
- Java syntax parsing completed without syntax diagnostics.
- A full Gradle build could not be run here: the Gradle 9.8.2 distribution is not cached and network access to `services.gradle.org` is unavailable. The build still requires Java 25, as configured by the project.
