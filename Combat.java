package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Combat tag: attacked by a mob/player, or hitting a player -> in combat for 8 s (refreshes on every hit).
 * Leaving the server while tagged costs 1 heart in every mode.
 */
public final class Combat implements Listener {
    private final SmpPlugin plugin;
    private final Map<UUID, Long> until = new HashMap<>();

    public Combat(SmpPlugin plugin) { this.plugin = plugin; }

    private long durationMs() { return (long) (plugin.getConfig().getDouble("combat-seconds", 8) * 1000); }

    public long remainingMs(UUID id) {
        Long u = until.get(id);
        return u == null ? 0 : Math.max(0, u - System.currentTimeMillis());
    }

    public boolean isInCombat(UUID id) { return remainingMs(id) > 0; }

    private void tag(Player p) {
        if (Jail.isJailWorld(p.getWorld())) return;
        until.put(p.getUniqueId(), System.currentTimeMillis() + durationMs());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Entity d = e.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) d = shooter;
        if (d.equals(victim)) return;
        if (d instanceof Player attacker) { tag(attacker); tag(victim); }
        else if (d instanceof LivingEntity) tag(victim); // any mob
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) { until.remove(e.getEntity().getUniqueId()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        boolean tagged = isInCombat(id);
        until.remove(id);
        if (!tagged) return;
        if (e.getReason() != PlayerQuitEvent.QuitReason.DISCONNECTED
                && e.getReason() != PlayerQuitEvent.QuitReason.TIMED_OUT) return; // kicks / bans don't count

        plugin.hearts.add(id, -1);
        plugin.notifier.send(id, "You lost 1 heart for leaving during combat.", NamedTextColor.RED);
        Bukkit.broadcast(Component.text(p.getName() + " left during combat and lost a heart!", NamedTextColor.RED));
        if (plugin.hearts.get(id) <= 0) { // same rule as everywhere: no hearts left = banned until revived
            plugin.state.banned.put(id, p.getName());
            plugin.state.save();
        }
    }

    /** Action bar text for one player, or null if nothing to show. */
    public static String fmt(long ms) { return String.format(Locale.US, "%.2f", ms / 1000.0); }
}
