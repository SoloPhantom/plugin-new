package dev.phantom.cycle;

import io.papermc.paper.event.block.BeaconEffectEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Set;

public final class BeaconListener implements Listener {
    private static final Set<Material> BASE = Set.of(Material.IRON_BLOCK, Material.DIAMOND_BLOCK,
            Material.EMERALD_BLOCK, Material.GOLD_BLOCK, Material.NETHERITE_BLOCK);

    private final SmpPlugin plugin;

    public BeaconListener(SmpPlugin plugin) { this.plugin = plugin; }

    public static String key(Block b) {
        return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ();
    }

    public static Block blockOf(String key) {
        String[] p = key.split(";");
        World w = Bukkit.getWorld(p[0]);
        if (w == null) return null;
        return w.getBlockAt(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
    }

    private boolean isRevival(Block b) {
        return b.getType() == Material.BEACON && plugin.state.beacons.containsKey(key(b));
    }

    /** The red glass that tints the beam, sitting directly above the beacon. */
    private boolean isBeamGlass(Block b) {
        return b.getType() == Material.RED_STAINED_GLASS && isRevival(b.getRelative(BlockFace.DOWN));
    }

    // ---------- placing ----------
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!Items.isRevivalBeacon(e.getItemInHand())) return;
        Block b = e.getBlockPlaced();
        Player p = e.getPlayer();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!BASE.contains(b.getRelative(dx, -1, dz).getType())) {
                    e.setCancelled(true);
                    p.sendMessage(Component.text("A Revival Beacon needs a 3x3 base of iron, gold, diamond, emerald or netherite blocks.", NamedTextColor.RED));
                    return;
                }
            }
        }
        if (!b.getRelative(BlockFace.UP).getType().isAir()) {
            e.setCancelled(true);
            p.sendMessage(Component.text("There must be free space above the Revival Beacon.", NamedTextColor.RED));
            return;
        }
        plugin.state.beacons.put(key(b), false);
        plugin.state.save();
        // red glass on top -> red beam; more glass above it mixes colours like vanilla
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (b.getType() == Material.BEACON) b.getRelative(BlockFace.UP).setType(Material.RED_STAINED_GLASS);
        });
    }

    // ---------- breaking ----------
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (isBeamGlass(b)) { e.setCancelled(true); return; }
        if (!isRevival(b)) return;

        e.setDropItems(false); // obsidian-like: only drops with a good pickaxe, and we handle it manually
        Material tool = e.getPlayer().getInventory().getItemInMainHand().getType();
        boolean good = tool == Material.DIAMOND_PICKAXE || tool == Material.NETHERITE_PICKAXE;
        Location at = b.getLocation().add(0.5, 0.5, 0.5);
        if (good) b.getWorld().dropItemNaturally(at, Items.revivalBeacon());
        remove(b, plugin.state.beacons.get(key(b)), true);
        // a pending revival that used this beacon is already unbanned; nothing else to undo
        plugin.state.pending.values().removeIf(k -> k.equals(key(b)));
        plugin.state.beacons.remove(key(b));
        plugin.state.save();
    }

    private void remove(Block b, Boolean egg, boolean dropEgg) {
        Block above = b.getRelative(BlockFace.UP);
        if (above.getType() == Material.RED_STAINED_GLASS) above.setType(Material.AIR);
        if (dropEgg && Boolean.TRUE.equals(egg)) {
            b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5), new ItemStack(Material.DRAGON_EGG));
        }
    }

    /** Called when the revived player rejoins: beacon breaks, Dragon Egg drops instead of the beacon. */
    public static void completeRevival(SmpPlugin plugin, String key, Player revived) {
        Block b = blockOf(key);
        if (b == null || !plugin.state.beacons.containsKey(key)) return;
        boolean egg = plugin.state.beacons.get(key);
        Location at = b.getLocation().add(0.5, 0.5, 0.5);
        Block above = b.getRelative(BlockFace.UP);
        if (above.getType() == Material.RED_STAINED_GLASS) above.setType(Material.AIR);
        b.setType(Material.AIR);
        if (egg) b.getWorld().dropItemNaturally(at, new ItemStack(Material.DRAGON_EGG));
        b.getWorld().playSound(at, Sound.BLOCK_BEACON_DEACTIVATE, 1f, 1f);
        b.getWorld().spawnParticle(Particle.EXPLOSION, at, 1);
        plugin.state.beacons.remove(key);
        plugin.state.save();
        Bukkit.broadcast(Component.text(revived.getName() + " has been revived!", NamedTextColor.GREEN));
    }

    // ---------- opening the GUI ----------
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return;
        Block b = e.getClickedBlock();
        if (b == null || !isRevival(b)) return;
        Player p = e.getPlayer();
        boolean placingBlock = p.isSneaking() && p.getInventory().getItemInMainHand().getType().isBlock();
        if (placingBlock) return; // allow sneak-placing blocks against it
        e.setCancelled(true);
        RevivalGui.open(plugin, p, key(b));
    }

    // ---------- keep it a "dumb" beacon: no vanilla effects ----------
    @EventHandler
    public void onEffect(BeaconEffectEvent e) {
        if (isRevival(e.getBlock())) e.setCancelled(true);
    }

    // ---------- protection ----------
    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) { e.blockList().removeIf(b -> isRevival(b) || isBeamGlass(b)); }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) { e.blockList().removeIf(b -> isRevival(b) || isBeamGlass(b)); }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) { if (touches(e.getBlocks())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) { if (touches(e.getBlocks())) e.setCancelled(true); }

    private boolean touches(List<Block> blocks) {
        for (Block b : blocks) if (isRevival(b) || isBeamGlass(b)) return true;
        return false;
    }
}
