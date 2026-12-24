package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class RevivalGui implements InventoryHolder {
    static final int EGG = 24, PREV = 45, NEXT = 46, PER_PAGE = 20;

    private final SmpPlugin plugin;
    final String beaconKey;
    final Inventory inv;
    int page = 0;
    boolean consumed = false;
    final List<UUID> listed = new ArrayList<>();

    private RevivalGui(SmpPlugin plugin, String beaconKey) {
        this.plugin = plugin;
        this.beaconKey = beaconKey;
        this.inv = Bukkit.createInventory(this, 54, Component.text("Revival Beacon", NamedTextColor.DARK_RED));
        refresh();
    }

    @Override
    public Inventory getInventory() { return inv; }

    public static void open(SmpPlugin plugin, Player p, String beaconKey) {
        if (plugin.state.pending.containsValue(beaconKey)) {
            p.sendMessage(Component.text("This beacon is already reviving someone. It breaks when they rejoin.", NamedTextColor.RED));
            return;
        }
        p.openInventory(new RevivalGui(plugin, beaconKey).inv);
    }

    // heads live in columns 0-3 (left side), rows 0-4
    static int headSlot(int i) { return (i / 4) * 9 + (i % 4); }

    static int slotToIndex(int slot) {
        int row = slot / 9, col = slot % 9;
        if (row > 4 || col > 3) return -1;
        return row * 4 + col;
    }

    boolean hasEgg() {
        ItemStack it = inv.getItem(EGG);
        return it != null && it.getType() == Material.DRAGON_EGG;
    }

    private static ItemStack pane() {
        ItemStack it = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta m = it.getItemMeta();
        m.displayName(Component.text(" "));
        it.setItemMeta(m);
        return it;
    }

    private static ItemStack named(Material mat, String name, NamedTextColor c) {
        ItemStack it = new ItemStack(mat);
        ItemMeta m = it.getItemMeta();
        m.displayName(Component.text(name, c).decoration(TextDecoration.ITALIC, false));
        it.setItemMeta(m);
        return it;
    }

    void refresh() {
        ItemStack egg = inv.getItem(EGG);
        inv.clear();
        for (int i = 0; i < 54; i++) if (slotToIndex(i) < 0 && i != EGG) inv.setItem(i, pane());
        inv.setItem(EGG, egg);
        inv.setItem(15, named(Material.PAPER, "Place a Dragon Egg in the slot below", NamedTextColor.GOLD));

        listed.clear();
        if (!hasEgg()) return;

        for (Map.Entry<UUID, String> en : plugin.state.banned.entrySet()) listed.add(en.getKey());
        int pages = Math.max(1, (listed.size() + PER_PAGE - 1) / PER_PAGE);
        if (page >= pages) page = pages - 1;

        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= listed.size()) break;
            UUID id = listed.get(idx);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta m = (SkullMeta) head.getItemMeta();
            m.setOwningPlayer(Bukkit.getOfflinePlayer(id));
            m.displayName(Component.text(plugin.state.banned.get(id), NamedTextColor.RED).decoration(TextDecoration.ITALIC, false));
            m.lore(List.of(Component.text("Click to revive (costs you 2 hearts)", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
            head.setItemMeta(m);
            inv.setItem(headSlot(i), head);
        }
        if (page > 0) inv.setItem(PREV, named(Material.ARROW, "Previous page", NamedTextColor.YELLOW));
        if (page < pages - 1) inv.setItem(NEXT, named(Material.ARROW, "Next page", NamedTextColor.YELLOW));
    }

    // =====================================================================
    public static final class Events implements Listener {
        private final SmpPlugin plugin;

        public Events(SmpPlugin plugin) { this.plugin = plugin; }

        @EventHandler
        public void onClick(InventoryClickEvent e) {
            Inventory top = e.getView().getTopInventory();
            if (!(top.getHolder() instanceof RevivalGui g)) return;
            Player p = (Player) e.getWhoClicked();
            int raw = e.getRawSlot();

            if (raw >= top.getSize()) { // player's own inventory
                if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) e.setCancelled(true);
                if (e.isShiftClick()) {
                    e.setCancelled(true);
                    ItemStack it = e.getCurrentItem();
                    if (it != null && it.getType() == Material.DRAGON_EGG && !g.hasEgg()) {
                        ItemStack one = it.clone();
                        one.setAmount(1);
                        it.setAmount(it.getAmount() - 1);
                        top.setItem(EGG, one);
                        g.refresh();
                    }
                }
                return;
            }

            e.setCancelled(true);

            if (raw == EGG) {
                ItemStack cursor = e.getCursor();
                if (g.hasEgg()) {
                    if (e.isShiftClick()) {
                        p.getInventory().addItem(top.getItem(EGG)).values().forEach(l -> p.getWorld().dropItemNaturally(p.getLocation(), l));
                        top.setItem(EGG, null);
                    } else if (cursor == null || cursor.getType().isAir()) {
                        e.setCursor(top.getItem(EGG));
                        top.setItem(EGG, null);
                    }
                } else if (cursor != null && cursor.getType() == Material.DRAGON_EGG) {
                    ItemStack one = cursor.clone();
                    one.setAmount(1);
                    top.setItem(EGG, one);
                    cursor.setAmount(cursor.getAmount() - 1);
                    e.setCursor(cursor.getAmount() <= 0 ? null : cursor);
                }
                g.refresh();
                return;
            }

            if (raw == PREV && g.page > 0) { g.page--; g.refresh(); return; }
            if (raw == NEXT) { g.page++; g.refresh(); return; }

            int idx = slotToIndex(raw);
            if (idx < 0 || !g.hasEgg()) return;
            int listIdx = g.page * PER_PAGE + idx;
            if (listIdx >= g.listed.size()) return;
            revive(g, p, g.listed.get(listIdx));
        }

        private void revive(RevivalGui g, Player p, UUID target) {
            State s = plugin.state;
            if (!s.banned.containsKey(target)) { g.refresh(); return; }

            int h = plugin.hearts.get(p.getUniqueId());
            if (h <= 2) {
                p.sendMessage(Component.text("You need more hearts to revive someone (you must have more than 2).", NamedTextColor.RED));
                return;
            }
            String name = s.banned.remove(target);
            plugin.hearts.set(p.getUniqueId(), h - 2); // costs 2 hearts in ANY mode
            if (plugin.hearts.get(target) <= 0) plugin.hearts.set(target, plugin.getConfig().getInt("revive-hearts", 5));

            plugin.notifier.send(target, "You were revived by " + p.getName() + ". You can rejoin now!", NamedTextColor.GREEN);
            s.pending.put(target, g.beaconKey);
            s.beacons.put(g.beaconKey, true); // the Dragon Egg now sits inside the beacon
            g.consumed = true;
            g.inv.setItem(EGG, null);
            s.save();

            p.closeInventory();
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1f);
            p.sendMessage(Component.text(name + " can now rejoin. The beacon breaks when they do. You lost 2 hearts.", NamedTextColor.GREEN));
        }

        @EventHandler
        public void onDrag(InventoryDragEvent e) {
            Inventory top = e.getView().getTopInventory();
            if (!(top.getHolder() instanceof RevivalGui)) return;
            for (int slot : e.getRawSlots()) if (slot < top.getSize()) { e.setCancelled(true); return; }
        }

        @EventHandler
        public void onClose(InventoryCloseEvent e) {
            if (!(e.getInventory().getHolder() instanceof RevivalGui g) || g.consumed) return;
            ItemStack egg = g.inv.getItem(EGG);
            if (egg != null && egg.getType() == Material.DRAGON_EGG) {
                Player p = (Player) e.getPlayer();
                p.getInventory().addItem(egg).values().forEach(l -> p.getWorld().dropItemNaturally(p.getLocation(), l));
                g.inv.setItem(EGG, null);
            }
        }
    }
}
