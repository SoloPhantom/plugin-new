package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.EndPortalFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;

/**
 * No End until the configured number of REAL days has passed since the first start.
 * While locked, Eyes of Ender are placed into frames by this plugin instead of vanilla, so the
 * frames fill up but the black portal surface never appears. When the lock ends, every complete
 * ring of eyes lights up at once.
 */
public final class EndLock implements Listener {
    private final SmpPlugin plugin;

    public EndLock(SmpPlugin plugin) { this.plugin = plugin; }

    @EventHandler
    public void onEye(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || !plugin.cycle.endLocked()) return;
        Block frame = e.getClickedBlock();
        ItemStack item = e.getItem();
        if (frame == null || frame.getType() != Material.END_PORTAL_FRAME) return;
        if (item == null || item.getType() != Material.ENDER_EYE) return;
        if (!(frame.getBlockData() instanceof EndPortalFrame data) || data.hasEye()) return;

        e.setCancelled(true); // stops vanilla, which would form the portal
        data.setEye(true);
        frame.setBlockData(data);
        frame.getWorld().playSound(frame.getLocation().add(0.5, 0.5, 0.5), Sound.BLOCK_END_PORTAL_FRAME_FILL, 1f, 1f);

        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.CREATIVE) item.setAmount(item.getAmount() - 1);

        String k = BeaconListener.key(frame);
        if (!plugin.state.lockedFrames.contains(k)) plugin.state.lockedFrames.add(k);
        plugin.state.save();
    }

    /** Safety net: nobody can enter the End while locked. */
    @EventHandler
    public void onPortal(PlayerPortalEvent e) {
        if (e.getCause() == PlayerTeleportEvent.TeleportCause.END_PORTAL && plugin.cycle.endLocked()) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityPortal(EntityPortalEvent e) {
        if (e.getTo() != null && e.getTo().getWorld() != null
                && e.getTo().getWorld().getEnvironment() == org.bukkit.World.Environment.THE_END
                && plugin.cycle.endLocked()) {
            e.setCancelled(true);
        }
    }

    // ---------- unlock: light up every completed ring ----------
    public static void formPortals(SmpPlugin plugin) {
        Set<String> done = new HashSet<>();
        for (String k : plugin.state.lockedFrames) {
            Block f = BeaconListener.blockOf(k);
            if (f == null) continue;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    Block c = f.getRelative(dx, 0, dz);
                    if (!done.add(BeaconListener.key(c))) continue;
                    if (ringComplete(c)) {
                        for (int x = -1; x <= 1; x++)
                            for (int z = -1; z <= 1; z++) c.getRelative(x, 0, z).setType(Material.END_PORTAL);
                    }
                }
            }
        }
    }

    /** 12 frames around a 3x3 centre, all with eyes, all facing inward (same rules as vanilla). */
    private static boolean ringComplete(Block c) {
        for (int i = -1; i <= 1; i++) {
            if (!ok(c.getRelative(-2, 0, i), BlockFace.EAST)) return false;
            if (!ok(c.getRelative(2, 0, i), BlockFace.WEST)) return false;
            if (!ok(c.getRelative(i, 0, -2), BlockFace.SOUTH)) return false;
            if (!ok(c.getRelative(i, 0, 2), BlockFace.NORTH)) return false;
        }
        return true;
    }

    private static boolean ok(Block b, BlockFace facing) {
        return b.getType() == Material.END_PORTAL_FRAME
                && b.getBlockData() instanceof EndPortalFrame d && d.hasEye() && d.getFacing() == facing;
    }
}
