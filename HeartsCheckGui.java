package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;

/** /hearts check : read-only list of every player who has ever joined. */
public final class HeartsCheckGui implements InventoryHolder {
    static final int PREV = 45, NEXT = 53, PER_PAGE = 45;

    private final SmpPlugin plugin;
    private final Inventory inv;
    private final List<OfflinePlayer> players = new ArrayList<>();
    private int page;

    private HeartsCheckGui(SmpPlugin plugin) {
        this.plugin = plugin;
        this.inv = Bukkit.createInventory(this, 54, Component.text("Hearts Check", NamedTextColor.DARK_RED));
        players.addAll(Arrays.asList(Bukkit.getOfflinePlayers()));
        players.removeIf(o -> o.getName() == null);
        players.sort(Comparator.comparing((OfflinePlayer o) -> !o.isOnline())
                .thenComparing(o -> o.getName().toLowerCase()));
        render();
    }

    @Override
    public Inventory getInventory() { return inv; }

    public static void open(SmpPlugin plugin, Player viewer) {
        viewer.openInventory(new HeartsCheckGui(plugin).inv);
    }

    private static Component line(String label, String value, NamedTextColor c) {
        return Component.text(label + ": ", NamedTextColor.GRAY).append(Component.text(value, c))
                .decoration(TextDecoration.ITALIC, false);
    }

    private void render() {
        inv.clear();
        int pages = Math.max(1, (players.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= players.size()) break;
            OfflinePlayer o = players.get(idx);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta m = (SkullMeta) head.getItemMeta();
            m.setOwningPlayer(o);
            m.displayName(Component.text(o.getName(), NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
            m.lore(List.of(
                    line("Player", o.getName(), NamedTextColor.WHITE),
                    line("Online", o.isOnline() ? "Yes" : "No", o.isOnline() ? NamedTextColor.GREEN : NamedTextColor.RED),
                    line("Hearts", String.valueOf(plugin.hearts.get(o.getUniqueId())), NamedTextColor.RED)));
            head.setItemMeta(m);
            inv.setItem(i, head);
        }
        if (page > 0) inv.setItem(PREV, arrow("Previous page"));
        if (page < pages - 1) inv.setItem(NEXT, arrow("Next page"));
    }

    private static ItemStack arrow(String name) {
        ItemStack it = new ItemStack(Material.ARROW);
        ItemMeta m = it.getItemMeta();
        m.displayName(Component.text(name, NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
        it.setItemMeta(m);
        return it;
    }

    public static final class Events implements Listener {
        @EventHandler
        public void onClick(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof HeartsCheckGui g)) return;
            e.setCancelled(true); // read-only
            if (e.getRawSlot() == PREV) { g.page--; g.render(); }
            else if (e.getRawSlot() == NEXT) { g.page++; g.render(); }
        }

        @EventHandler
        public void onDrag(InventoryDragEvent e) {
            if (e.getView().getTopInventory().getHolder() instanceof HeartsCheckGui) e.setCancelled(true);
        }
    }
}
