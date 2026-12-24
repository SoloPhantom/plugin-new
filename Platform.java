package dev.phantom.cycle;

import org.bukkit.entity.Player;

/** Detects Bedrock players that joined through Geyser/Floodgate. */
public final class Platform {
    private Platform() {}

    public static boolean isBedrock(Player p) {
        // Floodgate API if it is installed (looked up by reflection so it is not a hard dependency)
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object inst = api.getMethod("getInstance").invoke(null);
            return (boolean) api.getMethod("isFloodgatePlayer", java.util.UUID.class).invoke(inst, p.getUniqueId());
        } catch (Throwable ignored) {
            // fall back to the default Floodgate UUID shape: 00000000-0000-0000-xxxx-xxxxxxxxxxxx
            return p.getUniqueId().getMostSignificantBits() == 0L;
        }
    }
}
