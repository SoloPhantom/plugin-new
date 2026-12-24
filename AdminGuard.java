package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Operators who drop items, run /give or use operator-only items are banned for a day,
 * and the action itself is cancelled so it never happens.
 */
public final class AdminGuard implements Listener {
    private final SmpPlugin plugin;
    private final Set<String> commands = new HashSet<>();
    private final Set<Material> opItems = new HashSet<>();

    public AdminGuard(SmpPlugin plugin) {
        this.plugin = plugin;
        for (String c : plugin.getConfig().getStringList("admin-guard.commands")) commands.add(c.toLowerCase(Locale.ROOT));
        for (String m : plugin.getConfig().getStringList("admin-guard.operator-items")) {
            Material mat = Material.matchMaterial(m); // unknown names (other versions) are simply skipped
            if (mat != null) opItems.add(mat);
        }
    }

    private boolean guarded(Player p) {
        return plugin.getConfig().getBoolean("admin-guard.enabled", true) && p.isOp() && p.isOnline();
    }

    private void punish(Player p, Event e, String what) {
        if (e instanceof org.bukkit.event.Cancellable c) c.setCancelled(true);
        long hours = plugin.getConfig().getLong("admin-guard.ban-hours", 24);
        plugin.getLogger().warning(p.getName() + " (admin) " + what + " -> banned for " + hours + "h");
        p.ban("Admins may not " + what + ". Banned for " + hours + " hours.", Duration.ofHours(hours), "Error SMP Special");
    }

    private boolean isOpItem(ItemStack it) { return it != null && opItems.contains(it.getType()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent e) {
        if (guarded(e.getPlayer())) punish(e.getPlayer(), e, "drop or throw items");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (!guarded(p)) return;
        String[] t = e.getMessage().replaceFirst("^/", "").trim().toLowerCase(Locale.ROOT).split("\\s+");
        for (int i = 0; i < t.length; i++) {
            String w = t[i].contains(":") ? t[i].substring(t[i].indexOf(':') + 1) : t[i];
            // first word, or the word after "run" (e.g. /execute as @p run give ...)
            if ((i == 0 || t[i - 1].equals("run")) && commands.contains(w)) {
                punish(p, e, "use /" + w);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!guarded(p)) return;
        boolean item = e.getAction() != Action.PHYSICAL && isOpItem(e.getItem());
        boolean block = e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                && opItems.contains(e.getClickedBlock().getType());
        if (item || block) punish(p, e, "use operator items");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) {
        if (guarded(e.getPlayer()) && isOpItem(e.getItemInHand())) punish(e.getPlayer(), e, "use operator items");
    }

    /** Pulling an operator item out of the creative menu. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCreative(InventoryCreativeEvent e) {
        if (e.getWhoClicked() instanceof Player p && guarded(p) && isOpItem(e.getCursor()))
            punish(p, e, "use operator items");
    }
}
