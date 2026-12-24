package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Rule 9 consequences, Dragon Egg announcements and the private "The Next Generation" advancement. */
public final class EggManager implements Listener {
    private final SmpPlugin plugin;

    public EggManager(SmpPlugin plugin) { this.plugin = plugin; }

    private boolean eligible(Player p, UUID excluded, boolean allowAdmins) {
        return !p.getUniqueId().equals(excluded)
                && p.isOp() == allowAdmins
                && !plugin.combat.isInCombat(p.getUniqueId())
                && !plugin.jail.isJailed(p.getUniqueId())
                && p.getGameMode() != org.bukkit.GameMode.SPECTATOR;
    }

    /**
     * Moves the Dragon Egg to a random online non-admin who is not in combat;
     * if there is none, to an admin; if no admin is online it waits until someone joins.
     */
    public void transfer(int count, UUID offender) {
        Player target = pick(offender, false);
        if (target == null) target = pick(offender, true);
        if (target == null) {
            plugin.state.pendingEggs += count;
            plugin.state.save();
            return;
        }
        give(target, count);
    }

    private Player pick(UUID offender, boolean admins) {
        List<Player> pool = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) if (eligible(p, offender, admins)) pool.add(p);
        return pool.isEmpty() ? null : pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    private void give(Player p, int count) {
        for (int i = 0; i < count; i++) {
            p.getInventory().addItem(new ItemStack(Material.DRAGON_EGG))
                    .values().forEach(l -> p.getWorld().dropItemNaturally(p.getLocation(), l));
        }
        // make sure the advancement is unlocked (it is normally granted by the inventory change itself)
        Advancement adv = Bukkit.getAdvancement(NamespacedKey.minecraft("end/dragon_egg"));
        if (adv != null) {
            AdvancementProgress pr = p.getAdvancementProgress(adv);
            for (String c : new ArrayList<>(pr.getRemainingCriteria())) pr.awardCriteria(c);
        }
        announce(p);
    }

    /** Title in the centre of the screen AND a chat message, for everyone. */
    public void announce(Player holder) {
        boolean admin = holder.isOp();
        for (Player q : Bukkit.getOnlinePlayers()) {
            String msg;
            if (q.equals(holder)) msg = admin ? "Congrats Bud having the Dragon Egg" : "You have the Mighty Dragon Egg";
            else msg = admin ? "The Mighty Dragon Egg rests with the Admin" : "The Mighty Dragon Egg rests with a random player";
            q.showTitle(Title.title(Component.text(msg, NamedTextColor.GOLD), Component.empty()));
            q.sendMessage(Component.text(msg, NamedTextColor.GOLD));
        }
    }

    /** Picking the egg up normally (e.g. after killing the dragon) gets the same announcement. */
    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && e.getItem().getItemStack().getType() == Material.DRAGON_EGG) announce(p);
    }

    /** Only the player who unlocks it sees the advancement message. */
    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent e) {
        if (!e.getAdvancement().getKey().equals(NamespacedKey.minecraft("end/dragon_egg"))) return;
        Component original = e.message();
        e.message(null); // no chat broadcast to anyone else
        if (original != null) e.getPlayer().sendMessage(original);
    }

    /** An egg that had nowhere to go is handed out as soon as someone suitable is online. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (plugin.state.pendingEggs <= 0) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int n = plugin.state.pendingEggs;
            if (n <= 0) return;
            Player target = pick(null, false);
            if (target == null) target = pick(null, true);
            if (target == null) return;
            plugin.state.pendingEggs = 0;
            plugin.state.save();
            give(target, n);
        }, 100L);
    }
}
