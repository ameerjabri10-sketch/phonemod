package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;

/** Iron pickaxe that smelts ore drops as you mine. */
final class SmeltersPickaxe implements Listener {
    private static final Map<Material, Material> SMELT = Map.of(
            Material.RAW_IRON, Material.IRON_INGOT,
            Material.RAW_GOLD, Material.GOLD_INGOT,
            Material.RAW_COPPER, Material.COPPER_INGOT,
            Material.ANCIENT_DEBRIS, Material.NETHERITE_SCRAP);

    private final Plugin plugin;

    SmeltersPickaxe(Plugin plugin) { this.plugin = plugin; }

    static NamespacedKey key(Plugin plugin) { return new NamespacedKey(plugin, "smelters_pickaxe"); }

    static ItemStack create(Plugin plugin) {
        ItemStack item = new ItemStack(Material.IRON_PICKAXE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Smelter's Pickaxe", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Smelts ores as you mine", NamedTextColor.GRAY)));
        meta.setItemModel(new NamespacedKey("hg", "smelter")); // texture from the resource pack
        meta.getPersistentDataContainer().set(key(plugin), PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    static ShapedRecipe recipe(Plugin plugin) {
        ShapedRecipe r = new ShapedRecipe(key(plugin), create(plugin));
        r.shape("CCC", "RSR", " S ");
        r.setIngredient('C', Material.COAL);
        r.setIngredient('R', Material.RAW_IRON);
        r.setIngredient('S', Material.STICK);
        return r;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        ItemStack tool = e.getPlayer().getInventory().getItemInMainHand();
        if (!tool.hasItemMeta()
                || !tool.getItemMeta().getPersistentDataContainer().has(key(plugin), PersistentDataType.BYTE)) return;
        for (Item drop : e.getItems()) {
            ItemStack stack = drop.getItemStack();
            Material result = SMELT.get(stack.getType());
            if (result != null) drop.setItemStack(new ItemStack(result, stack.getAmount()));
        }
    }
}
