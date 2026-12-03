package com.pvpmacro;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;

/** Saved to config/pvpmacro.json. Edit and restart (or rejoin) to apply. Keybinds are NOT stored here: see KeyBinds / PresetStore. */
public class Config {
    public boolean restoreSlot = true;           // go back to the slot you started on after a combo
    public int bowMinChargeTicks = 5;            // insta cart: ticks the bow is drawn before release (was 3, too short to fire reliably)
    public int stunSlamGapTicks = 0;             // extra ticks between axe hit and mace hit (0 = mace hit on the very next tick)
    public boolean expoUseLava = false;          // Xbow: false = flint and steel placed in front of the cart (default), true = lava bucket
    public int expoAheadBlocks = 1;              // Xbow: how many blocks in front of the rail to place the fire/lava
    public boolean lungeSwapPrefersWindCharge = true; // else food first
    public boolean elytraGuard = true;           // swap back to chestplate before elytra durability ticks when low
    public double lowElytraFraction = 0.10;      // "low" = under this fraction of durability left
    public int elytraGuardTick = 17;             // swap before 20 ticks (1 second) of gliding

    // ---- added in 1.0.1 (existing config files keep working; missing keys take these defaults) ----
    public int attributeSettleTicks = 1;         // sword/breach swap: extra ticks to wait after selecting the base weapon so the server has ticked with it
    public int lungeClickWaitTicks = 0;          // lunge swap: EXTRA ticks to keep the spear after the click tick (raise to 1 if the lunge fires with the wrong item)
    public boolean explicitSlotPackets = true;  // send the hotbar change to the server immediately (what Attribute Swap does)
    public boolean attributeSwapCompat = true;   // pause the Attribute Swap mod while a macro runs so it cannot re-route macro hits

    // ---- added in 1.0.2 ----
    public boolean logSteps = true;              // write every macro step to logs/latest.log
    public int expoGapTicks = 1;                 // Xbow: ticks between each placement / use
    public int pearlCatchDelayTicks = 6;         // pearl catch: ticks between the pearl and the wind charge (6 = about a third of a second)

    // ---- added in 1.0.4 ----
    public String elytraMaceMode = "packet";    // legacy compatibility; kept in sync with manualElytraMace
    public boolean manualElytraMace = false;     // General toggle: ON = manual chest-equipment sequence; OFF = packet glide-toggle method

    // ---- added in 1.0.5 ----
    public int configVersion = 0;                 // used once to move old saved values to new defaults
    public String pearlCatchMode = "aim";       // "aim" = look at the thrown pearl and throw the wind charge at where it is going (any direction); "straight" = old: wind charge along the same look direction
    public int pearlFindTicks = 6;               // aim mode: how long to wait for the pearl to show up before throwing straight
    public boolean progressInChat = false;      // also print the progress line in the chat window (the action bar disappears after a few seconds)
    public boolean showProgress = false;         // action-bar line after Xbow showing which steps ran (rail > cart > fire > ...)
    public int chainQueueSize = 2;               // key presses queued while a macro runs (0 = ignore presses like before); slot restore only after the last one
    public int aimSyncTicks = 2;                 // after turning the camera, ticks to wait so the server has the new angle
    public boolean autoTotemReplaceOffhand = false; // auto totem: false = only fill an EMPTY offhand (keeps a shield)
    public int autoTotemDelayTicks = 2;          // auto totem: ticks to wait before moving a totem

    // ---- added in 1.0.12 ----
    public int lungeSwitchWaitTicks = 3;         // lunge swap: ticks to wait after it had to SELECT the wind charge (skipped when it is already held)
    public boolean flightMaceMacros = true;      // stun slam / sword swap / breach swap while gliding in an elytra: leave the glide by packet, hit, resume it (same trick as elytra mace)

    // ---- added in 1.1.0 ----
    public boolean autoTotemEnabled = false;     // auto totem on/off (also toggled by its key or the menu)
    public boolean restockEnabled = false;       // restock on/off
    public int restockBelowPercent = 50;         // restock when a stackable hotbar/offhand stack is below this percent of its max stack (50 = below half)
    public boolean restockHotbar = true;         // restock hotbar stacks
    public boolean restockOffhand = true;        // restock the offhand stack
    public boolean restockUnstackable = true;    // refill emptied hotbar slots with matching max-stack-size-1 items
    public int restockDelayTicks = 6;            // pause after each top-up
    public int restockCheckTicks = 10;           // how often the hotbar is scanned
    public java.util.List<String> restockIgnore = new java.util.ArrayList<>();   // item ids never restocked, e.g. "minecraft:cobblestone" or "cobblestone"
    public java.util.Map<String, Boolean> macroEnabled = new java.util.HashMap<>(); // menu: macro id -> on/off (missing = on)

    // ---- added in 1.2.0 ----
    public int lungeMinHoldTicks = 10;           // fixed 10-tick wind-charge hold after the lunge hit
    public int riptideArmTicks = 100;            // riptide mace: after pressing the key, how long to wait for a riptide to start (100 = 5 seconds)

    // ---- added in 1.2.1 ----
    public boolean autoToolEnabled = false;      // auto tool on/off (also toggled by its key or the menu)
    public int autoToolReturnTicks = 5;          // auto tool: ticks after you stop mining before the previous slot comes back

    public int lungeHoldMaxTicks = 10;           // fixed 10-tick wind-charge hold after the lunge hit

    // ---- added in 1.2.1 / Bow Boost ----
    public String bowBoostMode = "auto";         // "auto" = macro sprints, jumps, waits for the top of the jump, looks up, shoots, restores; "manual" = you jump and press the key at the top
    public int bowBoostDrawTicks = 4;            // auto mode: ticks the bow stays drawn (a bow only fires reliably from about 4 here)
    public int bowBoostChargeTicks = 5;          // bow boost: ticks the bow is drawn before release
    public double bowBoostPitch = -78.0;         // bow boost: camera pitch while shooting (negative = up; 78 is the Bow Boostin default)
    public boolean bowBoostRestoreLook = true;   // bow boost: put the camera back afterwards
    public int bowBoostSprintHoldTicks = 20;     // bow boost: keep the sprint key held this long after the shot so you keep pace with the falling arrow

    public boolean isMacroEnabled(String id) { return macroEnabled == null || macroEnabled.getOrDefault(id, true); }

    static final int CURRENT_VERSION = 112;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance;

    public static Config get() {
        if (instance == null) load();
        return instance;
    }

    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("pvpmacro.json"); }

    public static void load() {
        Path p = path();
        instance = null;
        if (Files.exists(p)) {
            try {
                instance = GSON.fromJson(Files.readString(p), Config.class);
            } catch (Exception e) {
                // 1.2.0 FIX: a config that cannot be read used to be silently replaced by defaults on the next save. Keep a copy first.
                // (PvpLog is not used here: it reads Config.get(), which would call load() again)
                org.slf4j.LoggerFactory.getLogger("PvpMacro").warn("config/pvpmacro.json could not be read ({}), keeping a copy as pvpmacro.json.bad and using defaults", e.toString());
                try { Files.copy(p, p.resolveSibling("pvpmacro.json.bad"), java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
            }
        }
        if (instance == null) instance = new Config();
        if (instance.configVersion < 105) {           // 1.0.5: faster pearl catch (an old saved 20 would otherwise stay)
            instance.pearlCatchDelayTicks = 6;
        }
        if (instance.configVersion < 109) {           // 1.0.11: no "sprint > done" progress lines unless you switch them on
            instance.showProgress = false;
            instance.progressInChat = false;
        }
        instance.configVersion = CURRENT_VERSION;   // 1.2.0: old bow boost keys in the file are simply dropped on the next save
        instance.restockBelowPercent = Math.max(5, Math.min(95, instance.restockBelowPercent));
        instance.restockDelayTicks = Math.max(1, instance.restockDelayTicks);
        instance.restockCheckTicks = Math.max(2, instance.restockCheckTicks);
        if (instance.restockIgnore == null) instance.restockIgnore = new java.util.ArrayList<>();
        if (instance.macroEnabled == null) instance.macroEnabled = new java.util.HashMap<>();
        instance.macroEnabled.remove("bow_boost");
        if (instance.pearlCatchMode == null || !instance.pearlCatchMode.equalsIgnoreCase("straight")) instance.pearlCatchMode = "aim";
        instance.pearlFindTicks = Math.max(1, instance.pearlFindTicks);
        instance.chainQueueSize = Math.max(0, instance.chainQueueSize);
        instance.aimSyncTicks = Math.max(1, instance.aimSyncTicks);
        instance.autoTotemDelayTicks = Math.max(0, instance.autoTotemDelayTicks);
        instance.lungeSwitchWaitTicks = Math.max(0, instance.lungeSwitchWaitTicks);
        instance.lungeClickWaitTicks = Math.max(0, instance.lungeClickWaitTicks);
        instance.lungeHoldMaxTicks = 10;
        instance.attributeSettleTicks = Math.max(0, instance.attributeSettleTicks);
        instance.lungeMinHoldTicks = 10;
        // keep mode string in sync with the General toggle
        if (instance.manualElytraMace) instance.elytraMaceMode = "chestplate";
        else if ("chestplate".equalsIgnoreCase(instance.elytraMaceMode)) instance.manualElytraMace = true;
        else instance.elytraMaceMode = "packet";
        instance.riptideArmTicks = Math.max(5, Math.min(600, instance.riptideArmTicks == 0 ? 100 : instance.riptideArmTicks));
        instance.autoToolReturnTicks = Math.max(0, Math.min(40, instance.autoToolReturnTicks));
        instance.expoGapTicks = Math.max(0, instance.expoGapTicks);
        instance.pearlCatchDelayTicks = Math.max(0, instance.pearlCatchDelayTicks);
        if (instance.elytraMaceMode == null || !instance.elytraMaceMode.equalsIgnoreCase("chestplate")) instance.elytraMaceMode = "packet";
        instance.bowBoostDrawTicks = Math.max(3, Math.min(20, instance.bowBoostDrawTicks));
        instance.bowBoostSprintHoldTicks = Math.max(0, instance.bowBoostSprintHoldTicks);
        instance.bowBoostChargeTicks = Math.max(1, instance.bowBoostChargeTicks);
        if (instance.bowBoostMode == null || !instance.bowBoostMode.equalsIgnoreCase("manual")) instance.bowBoostMode = "auto";
        instance.bowBoostPitch = Math.max(-90.0, Math.min(90.0, instance.bowBoostPitch));
        instance.save();
    }

    /** Writes the current settings to config/pvpmacro.json (the menu calls this after every change). Written to a temp file first so a crash cannot leave half a file. */
    public static void save() {
        try {
            Path p = path();
            Path tmp = p.resolveSibling("pvpmacro.json.tmp");
            Files.writeString(tmp, GSON.toJson(get()));
            try {
                Files.move(tmp, p, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, p, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            PvpLog.info("could not save config/pvpmacro.json: " + e);
        }
    }

    public static void resetToDefaults() {
        Config fresh = new Config();
        fresh.configVersion = CURRENT_VERSION;
        instance = fresh;
        save();
    }
}
