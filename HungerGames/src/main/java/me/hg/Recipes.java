package me.hg;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The custom recipes: defaults here, edits saved in config.yml. A grid is 9 slots, null = empty. */
final class Recipes {
    private final JavaPlugin plugin;

    Recipes(JavaPlugin plugin) { this.plugin = plugin; }

    /** 0 is the Smelter's Pickaxe, the rest are the legendaries. */
    int size() { return Legendary.values().length + 1; }

    private NamespacedKey key(int i) {
        return i == 0 ? SmeltersPickaxe.key(plugin) : Legendary.values()[i - 1].key(plugin);
    }

    ItemStack result(int i) {
        return i == 0 ? SmeltersPickaxe.create(plugin) : Legendary.values()[i - 1].create(plugin);
    }

    private Material[] defaults(int i) {
        String[] shape;
        java.util.Map<Character, Material> with;
        if (i == 0) {
            shape = new String[]{"CCC", "RSR", " S "};
            with = java.util.Map.of('C', Material.COAL, 'R', Material.RAW_IRON, 'S', Material.STICK);
        } else {
            shape = Legendary.values()[i - 1].shape;
            with = Legendary.values()[i - 1].ingredients;
        }
        Material[] grid = new Material[9];
        for (int row = 0; row < shape.length; row++)
            for (int col = 0; col < 3; col++) grid[row * 3 + col] = with.get(shape[row].charAt(col));
        return grid;
    }

    Material[] grid(int i) {
        List<String> saved = plugin.getConfig().getStringList("recipes." + key(i).getKey());
        if (saved.size() != 9) return defaults(i);
        Material[] grid = new Material[9];
        for (int slot = 0; slot < 9; slot++) grid[slot] = Material.getMaterial(saved.get(slot)); // "" = empty
        return grid;
    }

    /** Returns false if the grid is empty. */
    boolean save(int i, Material[] grid) {
        if (Arrays.stream(grid).allMatch(m -> m == null)) return false;
        List<String> names = new ArrayList<>();
        for (Material m : grid) names.add(m == null ? "" : m.name());
        plugin.getConfig().set("recipes." + key(i).getKey(), names);
        plugin.saveConfig();
        register(i);
        return true;
    }

    void reset(int i) {
        plugin.getConfig().set("recipes." + key(i).getKey(), null);
        plugin.saveConfig();
        register(i);
    }

    void registerAll() {
        for (int i = 0; i < size(); i++) register(i);
    }

    private void register(int i) {
        Material[] grid = grid(i);
        String[] shape = {"", "", ""};
        for (int slot = 0; slot < 9; slot++)
            shape[slot / 3] += grid[slot] == null ? ' ' : (char) ('a' + slot);
        ShapedRecipe recipe = new ShapedRecipe(key(i), result(i));
        recipe.shape(shape);
        for (int slot = 0; slot < 9; slot++)
            if (grid[slot] != null) recipe.setIngredient((char) ('a' + slot), grid[slot]);
        Bukkit.removeRecipe(key(i), true);
        Bukkit.addRecipe(recipe, true);
    }
}
