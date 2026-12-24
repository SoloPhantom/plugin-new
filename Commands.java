package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.util.ArrayList;
import java.util.List;

public final class Commands implements CommandExecutor, TabCompleter {
    private static final String CANNOT_DEDUCT = "The amount cannot be deducted or you are banned";

    private final SmpPlugin plugin;

    public Commands(SmpPlugin plugin) { this.plugin = plugin; }

    private static void err(CommandSender s, String msg) { s.sendMessage(Component.text(msg, NamedTextColor.RED)); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        switch (c.getName().toLowerCase()) {
            case "rules" -> rules(s);
            case "rulebook" -> rulebook(s);
            case "heart" -> heart(s, a);
            case "hearts" -> hearts(s, a);
            case "jail" -> jail(s, a);
            case "rulebreak" -> rulebreak(s, a);
            case "offhand" -> offhand(s);
        }
        return true;
    }

    // ---------------- /rules, /rulebook ----------------
    private void rules(CommandSender s) {
        s.sendMessage(Component.text("===== Server Rules =====", NamedTextColor.GOLD));
        for (int i = 0; i < Rules.LIST.size(); i++) {
            s.sendMessage(Component.text((i + 1) + ". ", NamedTextColor.YELLOW)
                    .append(Component.text(Rules.LIST.get(i), NamedTextColor.WHITE)));
        }
    }

    private void rulebook(CommandSender s) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta m = (BookMeta) book.getItemMeta();
        m.setTitle("Rule Book");
        m.setAuthor("Server");
        m.setGeneration(BookMeta.Generation.TATTERED); // signed + cannot be copied
        List<Component> pages = new ArrayList<>();
        pages.add(Component.text("Server Rules\n\nPlease read them all.\nBreaking them can get you banned.", NamedTextColor.DARK_RED));
        for (int i = 0; i < Rules.LIST.size(); i += 2) {
            Component pg = Component.empty();
            for (int j = i; j < Math.min(i + 2, Rules.LIST.size()); j++) {
                pg = pg.append(Component.text((j + 1) + ". " + Rules.LIST.get(j) + "\n\n", NamedTextColor.BLACK));
            }
            pages.add(pg);
        }
        m.addPages(pages.toArray(new Component[0]));
        book.setItemMeta(m);
        give(p, book);
        p.sendMessage(Component.text("You received the Rule Book.", NamedTextColor.GREEN));
    }

    // ---------------- /heart withdraw | give (Lifesteal only) ----------------
    private void heart(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (plugin.cycle.mode() != Mode.LIFESTEAL) { err(p, "These commands only work while the server is in Lifesteal."); return; }
        if (a.length == 0) { err(p, "Usage: /heart withdraw [amount] | /heart give <player> [amount]"); return; }

        int hearts = plugin.hearts.get(p.getUniqueId());

        if (a[0].equalsIgnoreCase("withdraw")) {
            int amt = amount(a, 1);
            if (amt <= 0) { err(p, "Usage: /heart withdraw [amount]"); return; }
            if (amt >= hearts) { err(p, CANNOT_DEDUCT); return; }
            plugin.hearts.set(p.getUniqueId(), hearts - amt);
            giveHearts(p, amt);
            p.sendMessage(Component.text("You withdrew " + amt + " heart(s).", NamedTextColor.RED));
            return;
        }

        if (a[0].equalsIgnoreCase("give")) {
            if (a.length < 2) { err(p, "Usage: /heart give <player> [amount]"); return; }
            Player t = Bukkit.getPlayerExact(a[1]);
            org.bukkit.OfflinePlayer off = t != null ? t : Bukkit.getOfflinePlayerIfCached(a[1]);
            if (off == null) { err(p, "Unknown player (they must have joined before)."); return; }
            java.util.UUID tid = off.getUniqueId();
            String tname = off.getName() != null ? off.getName() : a[1];
            if (tid.equals(p.getUniqueId())) { err(p, "You cannot give hearts to yourself."); return; }
            if (plugin.state.banned.containsKey(tid)) { err(p, tname + " is banned and cannot receive hearts."); return; }
            int amt = amount(a, 2);
            if (amt <= 0) { err(p, "Usage: /heart give <player> [amount]"); return; }
            if (amt >= hearts) { err(p, CANNOT_DEDUCT); return; }

            int room = Math.max(0, plugin.hearts.max() - plugin.hearts.get(tid));
            if (t == null && amt > room) { // offline players cannot receive items
                err(p, tname + " is offline and can only receive " + room + " more heart(s).");
                return;
            }
            plugin.hearts.set(p.getUniqueId(), hearts - amt);
            int direct = Math.min(amt, room);
            if (direct > 0) plugin.hearts.add(tid, direct);
            int overflow = amt - direct; // receiver is at the limit -> goes to their inventory
            if (overflow > 0) giveHearts(t, overflow);

            p.sendMessage(Component.text("You gave " + amt + " heart(s) to " + tname + ".", NamedTextColor.RED));
            plugin.notifier.send(tid, p.getName() + " gave you " + amt + " heart(s)"
                    + (overflow > 0 ? " (" + overflow + " as items, you are at the limit)." : "."), NamedTextColor.RED);
            return;
        }
        err(p, "Usage: /heart withdraw [amount] | /heart give <player> [amount]");
    }

    /** Parses the optional amount argument at index i (default 1). Returns -1 on bad input. */
    private int amount(String[] a, int i) {
        if (a.length <= i) return 1;
        try { return Integer.parseInt(a[i]); } catch (NumberFormatException e) { return -1; }
    }

    private void giveHearts(Player p, int amount) {
        int left = amount;
        while (left > 0) {
            ItemStack h = Items.heart();
            int n = Math.min(64, left);
            h.setAmount(n);
            give(p, h);
            left -= n;
        }
    }

    private void give(Player p, ItemStack it) {
        p.getInventory().addItem(it).values().forEach(l -> p.getWorld().dropItemNaturally(p.getLocation(), l));
    }

    // ---------------- /jail <player> | /jail release <player> (operators) ----------------
    private void jail(CommandSender s, String[] a) {
        if (!s.hasPermission("phantomcycle.admin")) { err(s, "You do not have permission."); return; }
        if (a.length == 0) { err(s, "Usage: /jail <player> | /jail release <player>"); return; }

        if (a[0].equalsIgnoreCase("release")) {
            if (a.length < 2) { err(s, "Usage: /jail release <player>"); return; }
            Player online = Bukkit.getPlayerExact(a[1]);
            java.util.UUID id = online != null ? online.getUniqueId() : Bukkit.getOfflinePlayer(a[1]).getUniqueId();
            s.sendMessage(Component.text(plugin.jail.release(id, a[1]), NamedTextColor.YELLOW));
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null) { err(s, "That player is not online."); return; }
        if (s instanceof Player sp && sp.equals(t)) { err(s, "You cannot jail yourself."); return; }
        String error = plugin.jail.jail(t);
        if (error != null) err(s, error);
        else s.sendMessage(Component.text(t.getName() + " has been jailed.", NamedTextColor.YELLOW));
    }

    // ---------------- /offhand (swap hands; handy for Bedrock players without an F key) ----------------
    private void offhand(CommandSender s) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        var inv = p.getInventory();
        ItemStack main = inv.getItemInMainHand(), off = inv.getItemInOffHand();
        inv.setItemInMainHand(off);
        inv.setItemInOffHand(main);
    }

    // ---------------- /rulebreak (operators) ----------------
    private void rulebreak(CommandSender s, String[] a) {
        if (!s.hasPermission("phantomcycle.admin")) { err(s, "You do not have permission."); return; }
        String usage = "Usage: /rulebreak <player> <rule 1-9, not 4> | /rulebreak history <player> | /rulebreak pardon <player>";
        if (a.length < 2) { err(s, usage); return; }

        boolean sub = a[0].equalsIgnoreCase("history") || a[0].equalsIgnoreCase("pardon");
        String name = sub ? a[1] : a[0];
        Player online = Bukkit.getPlayerExact(name);
        org.bukkit.OfflinePlayer off = online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
        if (off == null) { err(s, "Unknown player (they must have joined before)."); return; }
        String shown = off.getName() != null ? off.getName() : name;

        String result;
        if (a[0].equalsIgnoreCase("history")) result = plugin.punishments.history(off.getUniqueId(), shown);
        else if (a[0].equalsIgnoreCase("pardon")) result = plugin.punishments.pardon(off.getUniqueId(), shown);
        else {
            int rule;
            try { rule = Integer.parseInt(a[1]); } catch (NumberFormatException e) { err(s, usage); return; }
            if (!Punishments.punishable(rule)) { err(s, "Rule " + rule + " has no automatic ban (valid: 1-9 except 4)."); return; }
            result = plugin.punishments.punish(off.getUniqueId(), shown, rule);
        }
        s.sendMessage(Component.text(result, NamedTextColor.YELLOW));
    }

    // ---------------- /hearts check (operators) ----------------
    private void hearts(CommandSender s, String[] a) {
        if (!s.hasPermission("phantomcycle.admin")) { err(s, "You do not have permission."); return; }
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (a.length >= 1 && a[0].equalsIgnoreCase("check")) HeartsCheckGui.open(plugin, p);
        else err(p, "Usage: /hearts check");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String name = c.getName().toLowerCase();
        if (name.equals("heart")) {
            if (a.length == 1) out.addAll(List.of("withdraw", "give"));
            else if (a.length == 2 && a[0].equalsIgnoreCase("give"))
                Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        } else if (name.equals("hearts") && a.length == 1) {
            out.add("check");
        } else if (name.equals("rulebreak") && s.hasPermission("phantomcycle.admin")) {
            if (a.length == 1) { out.add("history"); out.add("pardon"); }
            if (a.length == 1 || (a.length == 2 && (a[0].equalsIgnoreCase("history") || a[0].equalsIgnoreCase("pardon"))))
                Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
            else if (a.length == 2) for (int r : new int[]{1, 2, 3, 5, 6, 7, 8, 9}) out.add(String.valueOf(r));
        } else if (name.equals("jail") && s.hasPermission("phantomcycle.admin")) {
            if (a.length == 1) out.add("release");
            if (a.length == 1 || (a.length == 2 && a[0].equalsIgnoreCase("release")))
                Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        }
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase();
        out.removeIf(x -> !x.toLowerCase().startsWith(last));
        return out;
    }
}
