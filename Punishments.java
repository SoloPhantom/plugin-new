package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Escalating bans per rule (rule 4 excluded):
 * 1st offence of a rule = 3 days, 2nd offence of the SAME rule = 5 days, 3rd = permanent.
 * Stored in offenses.yml and enforced at login, so it also works for offline players.
 */
public final class Punishments implements Listener {
    public static final long PERMANENT = -1;

    private static final class Entry {
        String name = "?";
        final int[] counts = new int[Rules.LIST.size() + 1]; // index = rule number
        volatile long until; // 0 = not banned, -1 = permanent, otherwise epoch millis
        volatile int rule;
    }

    private final SmpPlugin plugin;
    private final File file;
    private final Map<UUID, Entry> map = new ConcurrentHashMap<>();

    public Punishments(SmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "offenses.yml");
        load();
    }

    public static boolean punishable(int rule) { return rule >= 1 && rule <= Rules.LIST.size() && rule != 4; }

    /** Applies the next ban level for this rule and kicks the player if online. Returns a summary. */
    public String punish(UUID id, String name, int rule) {
        Entry e = map.computeIfAbsent(id, k -> new Entry());
        e.name = name;
        int n = ++e.counts[rule];
        long now = System.currentTimeMillis();
        String length;
        if (n == 1) {
            long d = plugin.getConfig().getLong("rule-punishment.first-days", 3);
            e.until = now + d * 86_400_000L; length = d + " days";
        } else if (n == 2) {
            long d = plugin.getConfig().getLong("rule-punishment.second-days", 5);
            e.until = now + d * 86_400_000L; length = d + " days";
        } else {
            e.until = PERMANENT; length = "permanently";
        }
        e.rule = rule;
        save();
        Player p = Bukkit.getPlayer(id);
        if (p != null) p.kick(banMessage(e));
        return name + " banned " + length + " for rule " + rule + " (offence #" + n + " of that rule).";
    }

    public String pardon(UUID id, String name) {
        Entry e = map.get(id);
        if (e == null || e.until == 0) return name + " has no active rule ban.";
        e.until = 0;
        save();
        return name + " was unbanned (offence counts are kept).";
    }

    public String history(UUID id, String name) {
        Entry e = map.get(id);
        if (e == null) return name + " has no recorded offences.";
        StringBuilder sb = new StringBuilder(name + " offences: ");
        boolean any = false;
        for (int r = 1; r < e.counts.length; r++) {
            if (e.counts[r] > 0) { sb.append("rule ").append(r).append(" x").append(e.counts[r]).append("  "); any = true; }
        }
        return any ? sb.toString().trim() : name + " has no recorded offences.";
    }

    private Component banMessage(Entry e) {
        String left;
        if (e.until == PERMANENT) left = "permanently";
        else {
            long ms = Math.max(0, e.until - System.currentTimeMillis());
            left = "for another " + ms / 86_400_000L + "d " + (ms / 3_600_000L) % 24 + "h";
        }
        return Component.text("You are banned " + left + " for breaking rule " + e.rule + ":\n"
                + Rules.LIST.get(e.rule - 1), NamedTextColor.RED);
    }

    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent ev) {
        Entry e = map.get(ev.getUniqueId());
        if (e == null || e.until == 0) return;
        if (e.until != PERMANENT && System.currentTimeMillis() >= e.until) { e.until = 0; return; }
        ev.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, banMessage(e));
    }

    // ---------- persistence ----------
    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = y.getConfigurationSection("players");
        if (sec == null) return;
        for (String k : sec.getKeys(false)) {
            ConfigurationSection c = sec.getConfigurationSection(k);
            Entry e = new Entry();
            e.name = c.getString("name", "?");
            e.until = c.getLong("until", 0);
            e.rule = c.getInt("rule", 1);
            for (int r = 1; r < e.counts.length; r++) e.counts[r] = c.getInt("counts." + r, 0);
            map.put(UUID.fromString(k), e);
        }
    }

    public synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        map.forEach((id, e) -> {
            String p = "players." + id + ".";
            y.set(p + "name", e.name);
            y.set(p + "until", e.until);
            y.set(p + "rule", e.rule);
            for (int r = 1; r < e.counts.length; r++) if (e.counts[r] > 0) y.set(p + "counts." + r, e.counts[r]);
        });
        try { y.save(file); } catch (IOException ex) { ex.printStackTrace(); }
    }
}
