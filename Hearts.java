package dev.phantom.cycle;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

/** One shared heart count per player, used in every mode. */
public final class Hearts {
    private final SmpPlugin plugin;

    public Hearts(SmpPlugin plugin) { this.plugin = plugin; }

    public int max() { return plugin.getConfig().getInt("max-hearts", 20); }

    public int get(UUID id) {
        return plugin.state.hearts.getOrDefault(id, plugin.getConfig().getInt("start-hearts", 10));
    }

    public void set(UUID id, int value) {
        plugin.state.hearts.put(id, Math.max(0, Math.min(max(), value)));
        Player p = Bukkit.getPlayer(id);
        if (p != null) apply(p);
    }

    public void add(UUID id, int delta) { set(id, get(id) + delta); }

    /** Writes the stored hearts onto the player's max-health attribute. */
    public void apply(Player p) {
        int h = get(p.getUniqueId());
        if (h <= 0) return; // about to be banned
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        if (a == null) return;
        a.setBaseValue(h * 2.0);
        if (p.getHealth() > h * 2.0) p.setHealth(h * 2.0);
    }
}
