package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Sub-world "phantomcycle_jail": a void containing one sealed bedrock cell with a 1x2x1 hollow inside.
 * Jailing saves location, inventory, hearts, health and food to jail.yml and restores them on release.
 */
public final class Jail {
    public static final String WORLD_NAME = "phantomcycle_jail";
    public static final int STAND_Y = 65; // floor is y=64, the player stands at y=65

    private static final class Record {
        String world, inv;
        double x, y, z, health;
        float yaw, pitch;
        int hearts, food;
        boolean released; // released while offline -> restored on next join
    }

    private final SmpPlugin plugin;
    private final File file;
    private final Map<UUID, Record> jailed = new HashMap<>();
    private World world;

    public Jail(SmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "jail.yml");
    }

    public static boolean isJailWorld(World w) { return w != null && w.getName().equals(WORLD_NAME); }

    public boolean isJailed(UUID id) { return jailed.containsKey(id); }

    // ---------- world ----------
    public void init() {
        world = Bukkit.createWorld(new WorldCreator(WORLD_NAME)
                .environment(World.Environment.NORMAL)
                .generator(new VoidGenerator())
                .generateStructures(false));
        if (world == null) { plugin.getLogger().severe("Could not create the jail world!"); return; }
        world.setSpawnLocation(0, STAND_Y, 0);
        world.setSpawnFlags(false, false);
        buildCell();
        load();
    }

    /**
     * A sealed bedrock box with a 1x2x1 hollow inside (the only free space): floor at y=64,
     * the player stands at y=65, head space at y=66, ceiling at y=67. No room to jump or move.
     */
    private void buildCell() {
        for (int x = -1; x <= 1; x++)
            for (int y = STAND_Y - 1; y <= STAND_Y + 2; y++)
                for (int z = -1; z <= 1; z++)
                    world.getBlockAt(x, y, z).setType(Material.BEDROCK);
        world.getBlockAt(0, STAND_Y, 0).setType(Material.AIR);
        world.getBlockAt(0, STAND_Y + 1, 0).setType(Material.AIR);
    }

    public Location cell() { return new Location(world, 0.5, STAND_Y, 0.5, 0f, 0f); }

    // ---------- jail / release ----------
    public String jail(Player p) {
        if (world == null) return "The jail world is not available.";
        UUID id = p.getUniqueId();
        if (jailed.containsKey(id)) return p.getName() + " is already jailed.";

        Record r = new Record();
        Location l = p.getLocation();
        r.world = l.getWorld().getName();
        r.x = l.getX(); r.y = l.getY(); r.z = l.getZ(); r.yaw = l.getYaw(); r.pitch = l.getPitch();
        r.hearts = plugin.hearts.get(id);
        r.health = p.getHealth();
        r.food = p.getFoodLevel();
        r.inv = encode(p.getInventory().getContents());
        jailed.put(id, r);
        save(); // written BEFORE anything is cleared, so nothing can be lost

        p.getInventory().clear();
        plugin.hearts.set(id, 10);
        p.teleport(cell());
        p.setFallDistance(0);
        p.setHealth(p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue());
        p.sendMessage(Component.text("You have been jailed.", NamedTextColor.RED));
        return null;
    }

    /** Returns a message for the command sender. */
    public String release(UUID id, String name) {
        Record r = jailed.get(id);
        if (r == null) return name + " is not in jail.";
        Player p = Bukkit.getPlayer(id);
        if (p == null) {
            r.released = true;
            save();
            return name + " is offline. They will be released as soon as they join.";
        }
        restore(p, r);
        return name + " has been released.";
    }

    private void restore(Player p, Record r) {
        World w = Bukkit.getWorld(r.world);
        Location back = w != null ? new Location(w, r.x, r.y, r.z, r.yaw, r.pitch)
                : Bukkit.getWorlds().get(0).getSpawnLocation();
        p.teleport(back);
        p.setFallDistance(0);

        PlayerInventory inv = p.getInventory();
        inv.clear();
        ItemStack[] items = decode(r.inv);
        for (int i = 0; i < Math.min(items.length, inv.getSize()); i++) {
            if (items[i] != null && !items[i].getType().isAir()) inv.setItem(i, items[i]);
        }
        plugin.hearts.set(p.getUniqueId(), r.hearts);
        double max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
        p.setHealth(Math.max(1, Math.min(r.health, max)));
        p.setFoodLevel(r.food);
        jailed.remove(p.getUniqueId());
        save();
        p.sendMessage(Component.text("You have been released.", NamedTextColor.GREEN));
    }

    // ---------- persistence ----------
    private static String encode(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) copy[i] = items[i] == null ? new ItemStack(Material.AIR) : items[i];
        return Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(copy));
    }

    private static ItemStack[] decode(String s) {
        return ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(s));
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = y.getConfigurationSection("jailed");
        if (sec == null) return;
        for (String k : sec.getKeys(false)) {
            ConfigurationSection c = sec.getConfigurationSection(k);
            Record r = new Record();
            r.world = c.getString("world");
            r.x = c.getDouble("x"); r.y = c.getDouble("y"); r.z = c.getDouble("z");
            r.yaw = (float) c.getDouble("yaw"); r.pitch = (float) c.getDouble("pitch");
            r.hearts = c.getInt("hearts"); r.health = c.getDouble("health"); r.food = c.getInt("food");
            r.inv = c.getString("inv"); r.released = c.getBoolean("released");
            jailed.put(UUID.fromString(k), r);
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        jailed.forEach((id, r) -> {
            String p = "jailed." + id + ".";
            y.set(p + "world", r.world);
            y.set(p + "x", r.x); y.set(p + "y", r.y); y.set(p + "z", r.z);
            y.set(p + "yaw", r.yaw); y.set(p + "pitch", r.pitch);
            y.set(p + "hearts", r.hearts); y.set(p + "health", r.health); y.set(p + "food", r.food);
            y.set(p + "inv", r.inv); y.set(p + "released", r.released);
        });
        try { y.save(file); } catch (IOException e) { e.printStackTrace(); }
    }

    // ---------- events ----------
    public static final class Events implements Listener {
        private final SmpPlugin plugin;

        public Events(SmpPlugin plugin) { this.plugin = plugin; }

        /** Falling off the pillar puts you back on it. */
        @EventHandler
        public void onMove(PlayerMoveEvent e) {
            if (!isJailWorld(e.getTo().getWorld()) || e.getTo().getY() >= STAND_Y - 8) return;
            e.setTo(plugin.jail.cell());
            e.getPlayer().setFallDistance(0);
        }

        @EventHandler
        public void onRespawn(PlayerRespawnEvent e) {
            if (plugin.jail.isJailed(e.getPlayer().getUniqueId()) && plugin.jail.world != null) {
                e.setRespawnLocation(plugin.jail.cell());
            }
        }

        /** Released while offline -> restore when they come back. */
        @EventHandler
        public void onJoin(PlayerJoinEvent e) {
            Player p = e.getPlayer();
            Record r = plugin.jail.jailed.get(p.getUniqueId());
            if (r != null && r.released) Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.jail.restore(p, r), 5L);
        }
    }
}
