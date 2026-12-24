package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Messages for players who are offline are kept and shown the moment they rejoin. */
public final class Notifier implements Listener {
    private final SmpPlugin plugin;
    private final File file;
    private final Map<UUID, List<String>> queue = new HashMap<>();

    public Notifier(SmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "notifications.yml");
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            var sec = y.getConfigurationSection("pending");
            if (sec != null) for (String k : sec.getKeys(false))
                queue.put(UUID.fromString(k), new ArrayList<>(y.getStringList("pending." + k)));
        }
    }

    /** Sends now if the player is online, otherwise stores it for their next join. */
    public void send(UUID id, String text, NamedTextColor color) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) { p.sendMessage(Component.text(text, color)); return; }
        queue.computeIfAbsent(id, k -> new ArrayList<>()).add(NamedTextColor.NAMES.key(color) + "|" + text);
        save();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            List<String> list = queue.remove(p.getUniqueId());
            if (list == null || !p.isOnline()) return;
            for (String s : list) {
                int i = s.indexOf('|');
                NamedTextColor c = NamedTextColor.NAMES.value(s.substring(0, i));
                p.sendMessage(Component.text(s.substring(i + 1), c == null ? NamedTextColor.YELLOW : c));
            }
            save();
        }, 40L);
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        queue.forEach((id, l) -> y.set("pending." + id, l));
        try { y.save(file); } catch (IOException ex) { ex.printStackTrace(); }
    }
}
