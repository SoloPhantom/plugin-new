package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Recipe;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.util.UUID;

public final class CoreListener implements Listener {
    private final SmpPlugin plugin;

    public CoreListener(SmpPlugin plugin) { this.plugin = plugin; }

    // ---------- banned until revived ----------
    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        if (plugin.state.banned.containsKey(e.getUniqueId())) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                    Component.text("You died and are banned.\nAnother player must revive you with a Revival Beacon.",
                            NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.hearts.apply(p);
        if (!p.isOp() && p.getGameMode() != GameMode.SURVIVAL) p.setGameMode(GameMode.SURVIVAL);
        plugin.cycle.joinNotice(p);
        sendPack(p);
        // revived player came back -> consume the beacon, drop the Dragon Egg
        String key = plugin.state.pending.remove(p.getUniqueId());
        if (key != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> BeaconListener.completeRevival(plugin, key, p), 40L);
        }
    }

    private void sendPack(Player p) {
        if (Platform.isBedrock(p)) return; // Bedrock cannot load a Java pack; Geyser offers them the Bedrock pack
        String url = plugin.packs.url();
        byte[] hash = plugin.packs.sha1();
        if (url == null || hash == null) return;
        p.addResourcePack(UUID.nameUUIDFromBytes("errorsmpspecial-pack".getBytes()), url, hash,
                Component.text("Error SMP Special textures"), plugin.getConfig().getBoolean("resource-pack.required", false));
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.hearts.apply(e.getPlayer()), 1L);
    }

    // ---------- deaths ----------
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (Jail.isJailWorld(p.getWorld())) return; // dying in jail has no consequences
        Mode m = plugin.cycle.mode();
        if (m == Mode.HARDCORE) {
            ban(p, "You died in Hardcore.");
        } else if (m == Mode.LIFESTEAL) {
            Player k = p.getKiller();
            boolean pk = k != null && !k.equals(p);
            if (pk || plugin.getConfig().getBoolean("lose-heart-on-natural-death", true)) {
                plugin.hearts.add(p.getUniqueId(), -1);
            }
            if (pk) {
                plugin.hearts.add(k.getUniqueId(), 1);
                k.sendMessage(Component.text("You stole a heart! (" + plugin.hearts.get(k.getUniqueId()) + ")", NamedTextColor.RED));
            }
            if (plugin.hearts.get(p.getUniqueId()) <= 0) ban(p, "You lost all your hearts.");
        }
    }

    private void ban(Player p, String reason) {
        UUID id = p.getUniqueId();
        plugin.state.banned.put(id, p.getName());
        plugin.state.save();
        Bukkit.getScheduler().runTaskLater(plugin, () -> p.kick(Component.text(
                reason + "\nAnother player must revive you with a Revival Beacon.", NamedTextColor.RED)), 2L);
    }

    // ---------- Heart item ----------
    @EventHandler
    public void onUseHeart(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        var item = e.getItem();
        if (!Items.isHeart(item)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (plugin.cycle.mode() != Mode.LIFESTEAL) {
            p.sendMessage(Component.text("Hearts only work during Lifesteal.", NamedTextColor.RED));
            return;
        }
        int h = plugin.hearts.get(p.getUniqueId());
        if (h >= plugin.hearts.max()) {
            p.sendMessage(Component.text("You already have the maximum of " + plugin.hearts.max() + " hearts.", NamedTextColor.RED));
            return;
        }
        item.setAmount(item.getAmount() - 1);
        plugin.hearts.add(p.getUniqueId(), 1);
        p.setHealth(Math.min(p.getHealth() + 2, p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
        p.sendMessage(Component.text("+1 heart! You now have " + plugin.hearts.get(p.getUniqueId()) + ".", NamedTextColor.RED));
    }

    @EventHandler
    public void onHeartOnEntity(PlayerInteractEntityEvent e) {
        // stop Hearts being used as dye on sheep, wolves, etc.
        if (Items.isHeart(e.getPlayer().getInventory().getItem(e.getHand()))) e.setCancelled(true);
    }

    // ---------- recipe gate (recipe book / leftovers) ----------
    @EventHandler
    public void onPrepare(PrepareItemCraftEvent e) {
        Recipe r = e.getRecipe();
        if (r instanceof ShapedRecipe s && s.getKey().equals(Items.heartRecipeKey())
                && plugin.cycle.mode() != Mode.LIFESTEAL) {
            e.getInventory().setResult(null);
        }
    }
}
