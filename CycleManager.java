package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

public final class CycleManager {
    /** Largest legal vanilla border: 29,999,984 blocks each way from the centre. */
    private static final double NORMAL_BORDER = 59_999_968;

    private final SmpPlugin plugin;
    private final State state;
    private int ticks;

    public CycleManager(SmpPlugin plugin) {
        this.plugin = plugin;
        this.state = plugin.state;
    }

    public void start() {
        if (!state.initialized) { // very first start of the server with this plugin
            state.initialized = true;
            state.phase = Phase.BORDER;
            state.mode = Mode.SURVIVAL;
            state.remaining = plugin.getConfig().getInt("border-seconds", 600);
            state.startMillis = System.currentTimeMillis();
            state.save();
        }
        if (state.startMillis == 0) { state.startMillis = System.currentTimeMillis(); state.save(); }
        apply(false);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private void tick() {
        if (--state.remaining <= 0) advance();
        if (!state.endUnlocked && endUnlockAt() <= System.currentTimeMillis()) unlockEnd();
        if (++ticks % 30 == 0) state.save();
    }

    public void advance() {
        var cfg = plugin.getConfig();
        switch (state.phase) {
            case BORDER -> { state.phase = Phase.SAFE; state.remaining = cfg.getInt("safe-seconds", 1800); }
            case SAFE -> { state.phase = Phase.PVP; state.remaining = cfg.getInt("pvp-seconds", 1800); }
            case PVP -> {
                state.phase = Phase.CYCLE;
                state.mode = roll(true);
                state.remaining = randomInterval();
            }
            case CYCLE -> {
                state.mode = roll(false);
                state.remaining = randomInterval();
            }
        }
        apply(true);
        state.save();
    }

    public void forceMode(Mode m) {
        state.phase = Phase.CYCLE;
        state.mode = m;
        state.remaining = randomInterval();
        apply(true);
        state.save();
    }

    private int randomInterval() {
        int min = plugin.getConfig().getInt("cycle-min-minutes", 20);
        int max = Math.max(min, plugin.getConfig().getInt("cycle-max-minutes", 60));
        return ThreadLocalRandom.current().nextInt(min * 60, max * 60 + 1);
    }

    /** First switch is Hardcore OR Lifesteal only (20:40). Afterwards Hardcore 20 / Lifesteal 40 / Survival 40. */
    private Mode roll(boolean firstSwitch) {
        double total = firstSwitch ? 60 : 100;
        double r = ThreadLocalRandom.current().nextDouble() * total;
        if (r < 20) return Mode.HARDCORE;
        if (r < 60) return Mode.LIFESTEAL;
        return Mode.SURVIVAL;
    }

    public long endUnlockAt() {
        return state.startMillis + (long) (plugin.getConfig().getDouble("end-unlock-days", 5) * 86_400_000L);
    }

    public boolean endLocked() { return !state.endUnlocked && System.currentTimeMillis() < endUnlockAt(); }

    /** Lock ends: portals that were already filled simply start working. */
    public void unlockEnd() {
        state.endUnlocked = true;
        EndLock.formPortals(plugin);
        state.lockedFrames.clear();
        state.save();
        Bukkit.broadcast(Component.text("[Error SMP] The End is now open!", NamedTextColor.LIGHT_PURPLE));
    }

    public Mode mode() { return state.mode; }

    public boolean pvpOn() { return state.phase == Phase.PVP || state.phase == Phase.CYCLE; }

    /** Applies border, difficulty, PvP, recipes. */
    public void apply(boolean announce) {
        for (World w : Bukkit.getWorlds()) {
            if (Jail.isJailWorld(w)) continue;
            w.setDifficulty(Difficulty.NORMAL);
            w.setPVP(pvpOn());
            WorldBorder b = w.getWorldBorder();
            if (state.phase == Phase.BORDER) {
                Location s = w.getSpawnLocation();
                b.setCenter((s.getBlockX() >> 4) * 16 + 8, (s.getBlockZ() >> 4) * 16 + 8);
                b.setSize(16);
            } else if (b.getSize() < NORMAL_BORDER) {
                b.setCenter(0, 0);
                b.setSize(NORMAL_BORDER);
            }
        }
        Bukkit.setDefaultGameMode(GameMode.SURVIVAL);
        Items.setHeartRecipe(state.mode == Mode.LIFESTEAL);
        if (announce) announce();
    }

    private void announce() {
        String msg = switch (state.phase) {
            case BORDER -> "The world is one chunk wide.";
            case SAFE -> "The border has expanded! PvP is OFF.";
            case PVP -> "PvP is now ON!";
            case CYCLE -> "Gamemode is now " + state.mode.pretty().toUpperCase() + "!";
        };
        NamedTextColor c = state.mode == Mode.HARDCORE ? NamedTextColor.DARK_RED
                : state.mode == Mode.LIFESTEAL ? NamedTextColor.RED : NamedTextColor.GREEN;
        Bukkit.broadcast(Component.text("[Error SMP] " + msg, c));
        Bukkit.getOnlinePlayers().forEach(p -> p.showTitle(Title.title(Component.text(msg, c), Component.empty())));
    }

    /** Seconds until the next mode switch while inside the warning window, otherwise -1. */
    public int secondsToSwitch() {
        int warn = plugin.getConfig().getInt("switch-warning-seconds", 15);
        boolean switching = state.phase == Phase.PVP || state.phase == Phase.CYCLE;
        return switching && state.remaining > 0 && state.remaining <= warn ? state.remaining : -1;
    }

    /** Shown to every player when they join: centre of the screen and chat. */
    public void joinNotice(Player p) {
        String msg = "The gamemode is " + state.mode.pretty();
        NamedTextColor c = state.mode == Mode.HARDCORE ? NamedTextColor.DARK_RED
                : state.mode == Mode.LIFESTEAL ? NamedTextColor.RED : NamedTextColor.GREEN;
        p.showTitle(Title.title(Component.text(msg, c), Component.text("PvP is " + (pvpOn() ? "ON" : "OFF"), NamedTextColor.GRAY)));
        p.sendMessage(Component.text(msg, c));
    }

    public void tell(Player p) {
        p.sendMessage(Component.text("Mode: " + state.mode.pretty() + " | PvP: " + (pvpOn() ? "ON" : "OFF")
                + " | Phase: " + state.phase + " (" + state.remaining / 60 + "m " + state.remaining % 60 + "s left)",
                NamedTextColor.YELLOW));
    }
}
