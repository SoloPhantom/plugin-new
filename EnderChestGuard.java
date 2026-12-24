package dev.phantom.cycle;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Rule 9: a Dragon Egg (loose, in a Shulker Box, or in a Bundle) found in an Ender Chest is removed,
 * the player is banned on the rule-9 ladder, and the egg goes to someone else.
 */
public final class EnderChestGuard implements Listener {
    private final SmpPlugin plugin;

    public EnderChestGuard(SmpPlugin plugin) { this.plugin = plugin; }

    public static boolean containsEgg(ItemStack it) {
        if (it == null || it.getType().isAir()) return false;
        if (it.getType() == Material.DRAGON_EGG) return true;
        if (!it.hasItemMeta()) return false;
        ItemMeta m = it.getItemMeta();
        if (m instanceof BundleMeta b) for (ItemStack i : b.getItems()) if (containsEgg(i)) return true;
        if (m instanceof BlockStateMeta bs && bs.hasBlockState() && bs.getBlockState() instanceof ShulkerBox sb)
            for (ItemStack i : sb.getInventory().getContents()) if (containsEgg(i)) return true;
        return false;
    }

    /** Removes every Dragon Egg from INSIDE this container item (not the item itself). Returns how many. */
    static int strip(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return 0;
        ItemMeta m = it.getItemMeta();
        int removed = 0;
        if (m instanceof BundleMeta b) {
            List<ItemStack> keep = new ArrayList<>();
            for (ItemStack i : b.getItems()) {
                if (i.getType() == Material.DRAGON_EGG) removed += i.getAmount();
                else { removed += strip(i); keep.add(i); }
            }
            if (removed > 0) { b.setItems(keep); it.setItemMeta(b); }
        } else if (m instanceof BlockStateMeta bs && bs.hasBlockState() && bs.getBlockState() instanceof ShulkerBox sb) {
            Inventory inv = sb.getInventory();
            for (int s = 0; s < inv.getSize(); s++) {
                ItemStack i = inv.getItem(s);
                if (i == null) continue;
                if (i.getType() == Material.DRAGON_EGG) { removed += i.getAmount(); inv.setItem(s, null); }
                else { int r = strip(i); if (r > 0) { removed += r; inv.setItem(s, i); } }
            }
            if (removed > 0) { bs.setBlockState(sb); it.setItemMeta(bs); }
        }
        return removed;
    }

    private void scanSoon(Player p) {
        Bukkit.getScheduler().runTask(plugin, () -> scan(p, true));
    }

    private void scan(Player p, boolean punish) {
        if (!p.isOnline()) return;
        Inventory ec = p.getEnderChest();
        int found = 0;
        for (int i = 0; i < ec.getSize(); i++) {
            ItemStack it = ec.getItem(i);
            if (it == null || it.getType().isAir()) continue;
            if (it.getType() == Material.DRAGON_EGG) { found += it.getAmount(); ec.setItem(i, null); }
            else {
                int r = strip(it);
                if (r > 0) { found += r; ec.setItem(i, it); }
            }
        }
        if (found == 0) return;
        plugin.eggs.transfer(found, p.getUniqueId());                       // egg moves to someone else
        if (punish) plugin.punishments.punish(p.getUniqueId(), p.getName(), 9); // rule 9 ladder (kicks them)
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getType() == InventoryType.ENDER_CHEST && e.getWhoClicked() instanceof Player p)
            scanSoon(p);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getType() == InventoryType.ENDER_CHEST && e.getWhoClicked() instanceof Player p)
            scanSoon(p);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getType() == InventoryType.ENDER_CHEST && e.getPlayer() instanceof Player p) scanSoon(p);
    }

    /** An egg that was already in the chest before this plugin: moved on, but not punished. */
    @EventHandler
    public void onOpen(InventoryOpenEvent e) {
        if (e.getInventory().getType() == InventoryType.ENDER_CHEST && e.getPlayer() instanceof Player p)
            Bukkit.getScheduler().runTask(plugin, () -> scan(p, false));
    }
}
