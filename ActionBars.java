package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** One action-bar line above the hotbar: "Combat: 7.67 s" and/or "Mode switching in 11 seconds." */
public final class ActionBars {
    private final Set<UUID> showing = new HashSet<>();

    public void start(SmpPlugin plugin) {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int sw = plugin.cycle.secondsToSwitch();
            for (Player p : Bukkit.getOnlinePlayers()) {
                List<Component> parts = new ArrayList<>();
                long ms = plugin.combat.remainingMs(p.getUniqueId());
                if (ms > 0) parts.add(Component.text("Combat: " + Combat.fmt(ms) + " s", NamedTextColor.RED));
                if (sw > 0) parts.add(Component.text("Mode switching in " + sw + (sw == 1 ? " second." : " seconds."),
                        NamedTextColor.GOLD));
                if (!parts.isEmpty()) {
                    p.sendActionBar(Component.join(net.kyori.adventure.text.JoinConfiguration.separator(
                            Component.text(" | ", NamedTextColor.GRAY)), parts));
                    showing.add(p.getUniqueId());
                } else if (showing.remove(p.getUniqueId())) {
                    p.sendActionBar(Component.empty());
                }
            }
        }, 2L, 2L);
    }
}
