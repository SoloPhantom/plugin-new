package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class SmpPlugin extends JavaPlugin {
    public State state;
    public Hearts hearts;
    public CycleManager cycle;
    public Jail jail;
    public Punishments punishments;
    public Combat combat;
    public Notifier notifier;
    public EggManager eggs;
    public PackHost packs;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Items.init(this);
        state = new State(getDataFolder());
        state.load();
        hearts = new Hearts(this);
        Items.registerBeaconRecipe();
        punishments = new Punishments(this);
        combat = new Combat(this);
        notifier = new Notifier(this);
        eggs = new EggManager(this);
        jail = new Jail(this);
        jail.init();
        cycle = new CycleManager(this);

        getServer().getPluginManager().registerEvents(new CoreListener(this), this);
        getServer().getPluginManager().registerEvents(new BeaconListener(this), this);
        getServer().getPluginManager().registerEvents(new RevivalGui.Events(this), this);
        getServer().getPluginManager().registerEvents(new EndLock(this), this);
        getServer().getPluginManager().registerEvents(new EnderChestGuard(this), this);
        getServer().getPluginManager().registerEvents(punishments, this);
        getServer().getPluginManager().registerEvents(combat, this);
        getServer().getPluginManager().registerEvents(notifier, this);
        getServer().getPluginManager().registerEvents(eggs, this);
        getServer().getPluginManager().registerEvents(new Jail.Events(this), this);
        getServer().getPluginManager().registerEvents(new AdminGuard(this), this);
        getServer().getPluginManager().registerEvents(new HeartsCheckGui.Events(), this);

        Commands cmds = new Commands(this);
        for (String n : new String[]{"rules", "rulebook", "heart", "hearts", "jail", "rulebreak", "offhand"}) {
            getCommand(n).setExecutor(cmds);
            getCommand(n).setTabCompleter(cmds);
        }

        packs = new PackHost(this);
        packs.start();
        cycle.start();
        new ActionBars().start(this);
    }

    @Override
    public void onDisable() {
        if (state != null) state.save();
        if (jail != null) jail.save();
        if (packs != null) packs.stop();
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 0 || a[0].equalsIgnoreCase("status")) {
            if (s instanceof Player p) cycle.tell(p);
            else s.sendMessage("Mode " + state.mode + ", phase " + state.phase + ", " + state.remaining + "s left");
            return true;
        }
        if (a[0].equalsIgnoreCase("unlockend")) { cycle.unlockEnd(); return true; }
        if (a[0].equalsIgnoreCase("skip")) { cycle.advance(); return true; }
        if (a[0].equalsIgnoreCase("mode") && a.length > 1) {
            try { cycle.forceMode(Mode.valueOf(a[1].toUpperCase())); }
            catch (IllegalArgumentException ex) { s.sendMessage(Component.text("survival | hardcore | lifesteal", NamedTextColor.RED)); }
            return true;
        }
        return false;
    }
}
