package dev.phantom.cycle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

public final class Items {
    private static NamespacedKey HEART, BEACON, HEART_RECIPE, BEACON_RECIPE;

    public static void init(SmpPlugin p) {
        HEART = new NamespacedKey(p, "heart_item");
        BEACON = new NamespacedKey(p, "revival_beacon_item");
        HEART_RECIPE = new NamespacedKey(p, "heart_recipe");
        BEACON_RECIPE = new NamespacedKey(p, "revival_beacon_recipe");
    }

    public static NamespacedKey heartRecipeKey() { return HEART_RECIPE; }
    public static NamespacedKey beaconRecipeKey() { return BEACON_RECIPE; }

    private static Component name(String s, NamedTextColor c) {
        return Component.text(s, c).decoration(TextDecoration.ITALIC, false);
    }

    private static Component lore(String s) {
        return Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    public static ItemStack heart() {
        ItemStack it = new ItemStack(Material.RED_DYE);
        ItemMeta m = it.getItemMeta();
        m.displayName(name("Heart", NamedTextColor.RED));
        m.lore(List.of(lore("Right-click to gain one heart."), lore("Only works during Lifesteal. Max 20 hearts.")));
        m.getPersistentDataContainer().set(HEART, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    public static ItemStack revivalBeacon() {
        ItemStack it = new ItemStack(Material.BEACON);
        ItemMeta m = it.getItemMeta();
        m.displayName(name("Revival Beacon", NamedTextColor.RED));
        m.lore(List.of(lore("Place on a 3x3 of iron, gold, diamond,"), lore("emerald or netherite blocks."),
                lore("Right-click with a Dragon Egg to revive someone.")));
        m.getPersistentDataContainer().set(BEACON, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    public static boolean isHeart(ItemStack it) { return has(it, HEART); }

    public static boolean isRevivalBeacon(ItemStack it) { return has(it, BEACON); }

    private static boolean has(ItemStack it, NamespacedKey k) {
        return it != null && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(k, PersistentDataType.BYTE);
    }

    /** Heart recipe is only registered while the server is in Lifesteal mode. */
    public static void setHeartRecipe(boolean enabled) {
        Bukkit.removeRecipe(HEART_RECIPE);
        if (!enabled) return;
        ShapedRecipe r = new ShapedRecipe(HEART_RECIPE, heart());
        r.shape("DGD", "GND", "DGD");
        r.setIngredient('D', Material.DIAMOND_BLOCK);
        r.setIngredient('G', Material.GHAST_TEAR);
        r.setIngredient('N', Material.NETHER_STAR);
        Bukkit.addRecipe(r);
    }

    public static void registerBeaconRecipe() {
        Bukkit.removeRecipe(BEACON_RECIPE);
        ShapedRecipe r = new ShapedRecipe(BEACON_RECIPE, revivalBeacon());
        r.shape("DGD", "XBX", "DGD");
        r.setIngredient('D', Material.DIAMOND_BLOCK);
        r.setIngredient('G', Material.GHAST_TEAR);
        r.setIngredient('X', new RecipeChoice.MaterialChoice(Material.END_STONE, Material.NETHERRACK));
        r.setIngredient('B', Material.BEACON);
        Bukkit.addRecipe(r);
    }
}
