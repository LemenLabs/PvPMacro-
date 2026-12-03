package com.pvpmacro;
import java.nio.file.*; import java.util.*;
public class PresetStoreTest {
    static int fails = 0;
    static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }
    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory("ps"); Path f = dir.resolve("pvpmacro_presets.json");
        Set<String> res = new LinkedHashSet<>(List.of("Default", "Bottom Row", "Numpad", "Clean Slate"));
        PresetStore s = PresetStore.loadFrom(f, res);
        check(s.active().equals("Default"), "fresh store: active = Default");
        Map<String,String> keys = new LinkedHashMap<>(); keys.put("stun_slam", "key.keyboard.q"); keys.put("cancel", "key.mouse.4");
        check(s.save("  My   Setup ", keys) == null, "save new (name cleaned)");
        check(s.userNames().equals(List.of("My Setup")), "name trimmed + spaces collapsed: " + s.userNames());
        check(s.active().equals("My Setup"), "saving makes it active");
        check(s.save("default", keys) != null, "built-in name refused (case-insensitive)");
        check(s.save("", keys) != null && s.save("   ", keys) != null, "empty name refused");
        check(s.save("§cRed", keys) == null && s.userNames().contains("cRed"), "section sign stripped: " + s.userNames());
        check(s.save("my setup", Map.of("stun_slam","key.keyboard.w")) == null && s.userNames().size() == 2, "same name other case overwrites, no duplicate");
        check(s.userKeys("My Setup").equals(Map.of("stun_slam","key.keyboard.w")), "overwrite stored new keys");
        check(PresetStore.cleanName("12345678901234567890").length() == 16, "name capped at 16");
        // reload from disk
        PresetStore r = PresetStore.loadFrom(f, res);
        check(r.userNames().equals(s.userNames()) && r.active().equals("My Setup"), "persists across restart");
        check(r.userKeys("cRed").equals(keys), "keys persisted exactly");
        // rename
        check(r.rename("cRed", "My Setup") != null, "rename onto existing refused");
        check(r.rename("cRed", "Numpad") != null, "rename onto built-in refused");
        check(r.rename("cRed", "Red") == null && r.userNames().equals(List.of("My Setup","Red")), "rename keeps order: " + r.userNames());
        check(r.rename("nope", "X") != null, "rename missing preset errors");
        check(r.setActive("Red") == null && r.rename("Red", "Blue") == null && r.active().equals("Blue"), "renaming the active preset follows it");
        // delete
        check(r.delete("Blue") == null && r.active().equals("Default"), "deleting the active preset falls back to Default");
        check(r.delete("Blue") != null, "delete missing errors");
        check(r.setActive("Bottom Row") == null && r.active().equals("Bottom Row"), "built-in can be active");
        check(r.snapshotActive(keys) == null, "active built-in layout snapshots current edits");
        PresetStore builtInReload = PresetStore.loadFrom(f, res);
        check(builtInReload.builtInKeys("Bottom Row").equals(keys), "built-in snapshot persists across restart");
        check(r.setActive("bottom row") == null && r.active().equals("Bottom Row"), "built-in name canonicalised");
        check(r.setActive("ghost") != null, "unknown preset refused");
        PresetStore r2 = PresetStore.loadFrom(f, res);
        check(r2.userNames().equals(List.of("My Setup")) && r2.active().equals("Bottom Row"), "state after edits persists");
        // limits
        PresetStore lim = PresetStore.loadFrom(dir.resolve("lim.json"), res);
        for (int i = 0; i < PresetStore.MAX_PRESETS; i++) lim.save("P" + i, keys);
        check(lim.save("one too many", keys) != null, "preset count limit");
        check(lim.save("P3", keys) == null, "overwrite still allowed at the limit");
        // corrupt file
        Path bad = dir.resolve("bad.json"); Files.writeString(bad, "{ this is not json");
        PresetStore b = PresetStore.loadFrom(bad, res);
        check(b.userNames().isEmpty() && b.active().equals("Default") && Files.exists(dir.resolve("bad.json.bad")), "corrupt file: defaults + .bad backup kept");
        // hand-edited junk
        Path junk = dir.resolve("junk.json");
        Files.writeString(junk, "{\"active\":\"Gone\",\"user\":{\"Numpad\":{\"a\":\"b\"},\"Ok\":{\"stun_slam\":\"key.keyboard.z\"},\"Nul\":null}}");
        PresetStore j = PresetStore.loadFrom(junk, res);
        check(j.userNames().equals(List.of("Ok")) && j.active().equals("Default"), "junk repaired: " + j.userNames() + " active=" + j.active());
        check(!Files.exists(dir.resolve("pvpmacro_presets.json.tmp")), "no temp file left behind");
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
