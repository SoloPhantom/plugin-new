package dev.phantom.cycle;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Everything that must survive a restart. Stored in plugins/ErrorSMPspecial/data.yml */
public final class State {
    private final File file;

    public boolean initialized;
    public Phase phase = Phase.BORDER;
    public int remaining;
    public Mode mode = Mode.SURVIVAL;
    /** real-world time (ms) of the very first start; the End unlocks relative to this */
    public long startMillis;
    public boolean endUnlocked;
    /** Dragon Eggs taken from an Ender Chest that had nobody to go to yet */
    public int pendingEggs;
    /** End portal frames that got an Eye of Ender while the End was locked: "world;x;y;z" */
    public final List<String> lockedFrames = new ArrayList<>();

    /** players banned by death / losing all hearts: uuid -> last known name */
    public final Map<UUID, String> banned = new LinkedHashMap<>();
    public final Map<UUID, Integer> hearts = new HashMap<>();
    /** revival beacons: key "world;x;y;z" -> true if a Dragon Egg is stored inside */
    public final Map<String, Boolean> beacons = new HashMap<>();
    /** revived players that have not rejoined yet: uuid -> beacon key */
    public final Map<UUID, String> pending = new HashMap<>();

    public State(File dataFolder) {
        dataFolder.mkdirs();
        this.file = new File(dataFolder, "data.yml");
    }

    public boolean fileExists() { return file.exists(); }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        initialized = y.getBoolean("initialized", false);
        try { phase = Phase.valueOf(y.getString("phase", "BORDER")); } catch (Exception ignored) {}
        try { mode = Mode.valueOf(y.getString("mode", "SURVIVAL")); } catch (Exception ignored) {}
        remaining = y.getInt("remaining", 0);
        startMillis = y.getLong("startMillis", 0);
        endUnlocked = y.getBoolean("endUnlocked", false);
        pendingEggs = y.getInt("pendingEggs", 0);
        lockedFrames.addAll(y.getStringList("lockedFrames"));

        read(y.getConfigurationSection("banned"), (k, v) -> banned.put(UUID.fromString(k), String.valueOf(v)));
        read(y.getConfigurationSection("hearts"), (k, v) -> hearts.put(UUID.fromString(k), ((Number) v).intValue()));
        read(y.getConfigurationSection("pending"), (k, v) -> pending.put(UUID.fromString(k), String.valueOf(v)));
        for (String s : y.getStringList("beacons")) {
            int i = s.lastIndexOf(';');
            beacons.put(s.substring(0, i), Boolean.parseBoolean(s.substring(i + 1)));
        }
    }

    private void read(ConfigurationSection sec, java.util.function.BiConsumer<String, Object> f) {
        if (sec == null) return;
        for (String k : sec.getKeys(false)) {
            try { f.accept(k, sec.get(k)); } catch (Exception ignored) {}
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("initialized", initialized);
        y.set("phase", phase.name());
        y.set("mode", mode.name());
        y.set("remaining", remaining);
        y.set("startMillis", startMillis);
        y.set("endUnlocked", endUnlocked);
        y.set("pendingEggs", pendingEggs);
        y.set("lockedFrames", lockedFrames);
        banned.forEach((u, n) -> y.set("banned." + u, n));
        hearts.forEach((u, h) -> y.set("hearts." + u, h));
        pending.forEach((u, k) -> y.set("pending." + u, k));
        List<String> b = new ArrayList<>();
        beacons.forEach((k, egg) -> b.add(k + ";" + egg));
        y.set("beacons", b);
        try { y.save(file); } catch (IOException e) { e.printStackTrace(); }
    }
}
