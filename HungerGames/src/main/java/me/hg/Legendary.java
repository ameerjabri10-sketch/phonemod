package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;

enum Legendary {
    VAMPIRE("Vampire Blade", "Heals you on hit, 15% chance to make them bleed", Material.DIAMOND_SWORD,
            new String[]{" D ", "RGR", " S "},
            Map.of('D', Material.DIAMOND, 'R', Material.REDSTONE_BLOCK, 'G', Material.GOLDEN_APPLE, 'S', Material.STICK)),
    THOR("Thor's Axe", "Lightning strike with extra damage (configurable cooldown)", Material.DIAMOND_AXE,
            new String[]{"DID", "DS ", " S "},
            Map.of('D', Material.DIAMOND, 'I', Material.IRON_BLOCK, 'S', Material.STICK)),
    ENDER_BOW("Ender Bow", "Teleport to where your arrow lands (configurable cooldown)", Material.BOW,
            new String[]{" TS", "E S", " TS"},
            Map.of('T', Material.STICK, 'S', Material.STRING, 'E', Material.ENDER_PEARL)),
    HERMES("Hermes Boots", "Speed II while worn", Material.DIAMOND_BOOTS,
            new String[]{"F F", "D D"},
            Map.of('F', Material.FEATHER, 'D', Material.DIAMOND));

    final String title, description;
    final Material base;
    final String[] shape;
    final Map<Character, Material> ingredients;

    Legendary(String title, String description, Material base, String[] shape, Map<Character, Material> ingredients) {
        this.title = title;
        this.description = description;
        this.base = base;
        this.shape = shape;
        this.ingredients = ingredients;
    }

    NamespacedKey key(Plugin plugin) { return new NamespacedKey(plugin, name().toLowerCase()); }

    ItemStack create(Plugin plugin) {
        ItemStack item = new ItemStack(base);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(title, NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text(description, NamedTextColor.GRAY)));
        meta.setItemModel(new NamespacedKey("hg", // texture from the resource pack
                name().toLowerCase()));
        meta.getPersistentDataContainer().set(key(plugin), PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    boolean is(Plugin plugin, ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key(plugin), PersistentDataType.BYTE);
    }

    ShapedRecipe recipe(Plugin plugin) {
        ShapedRecipe r = new ShapedRecipe(key(plugin), create(plugin));
        r.shape(shape);
        ingredients.forEach(r::setIngredient);
        return r;
    }
}
