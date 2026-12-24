package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The /hg gui settings screen and the /recipe viewer. */
final class Menus implements Listener {
    private static final class Holder implements InventoryHolder {
        final boolean settings;
        Inventory inventory;
        Holder(boolean settings) { this.settings = settings; }
        @Override public Inventory getInventory() { return inventory; }
    }

    private record Setting(int slot, Material icon, String key, String label, int step, int min, int max) {}

    private static final List<Setting> SETTINGS = List.of(
            new Setting(10, Material.CLOCK, "countdown-seconds", "Countdown (s)", 5, 5, 60),
            new Setting(11, Material.SHIELD, "grace-seconds", "Grace period (s)", 15, 0, 300),
            new Setting(12, Material.CHEST, "refill-after-seconds", "Chest refill at (s)", 60, 60, 1800),
            new Setting(13, Material.MAP, "border-start", "Border start size", 50, 100, 1000),
            new Setting(14, Material.IRON_BARS, "border-end", "Border end size", 5, 20, 100),
            new Setting(15, Material.COMPASS, "border-shrink-seconds", "Deathmatch at (s)", 60, 60, 3600),
            new Setting(22, Material.DIAMOND_ORE, "ore-multiplier", "Ore drop multiplier", 1, 1, 10),
            new Setting(21, Material.ENDER_CHEST, "supply-drop-seconds", "Supply drop every (s), 0 = off", 30, 0, 900),
            new Setting(4, Material.NETHER_STAR, "twist-seconds", "Twist every (s), 0 = off", 30, 0, 900));

    private final HungerGames plugin;
    private final BooleanSupplier idle;

    Menus(HungerGames plugin, BooleanSupplier idle) { this.plugin = plugin; this.idle = idle; }

    void openSettings(Player p) {
        Holder h = new Holder(true);
        h.inventory = Bukkit.createInventory(h, 45, Component.text("Match settings"));
        draw(h.inventory);
        p.openInventory(h.inventory);
    }

    private void draw(Inventory inv) {
        for (Setting s : SETTINGS)
            inv.setItem(s.slot(), icon(s.icon(), s.label() + ": " + plugin.getConfig().getInt(s.key()),
                    "Left click +" + s.step(), "Right click -" + s.step()));
        for (Twist t : Twist.values())
            inv.setItem(29 + t.ordinal(), icon(t.icon,
                    t.title + ": " + (plugin.getConfig().getBoolean(t.key) ? "ON" : "OFF"),
                    t.description, "Click to toggle"));
        boolean duos = plugin.getConfig().getBoolean("duos");
        inv.setItem(16, icon(duos ? Material.PLAYER_HEAD : Material.IRON_SWORD,
                "Mode: " + (duos ? "Duos" : "Solo"), "Click to switch"));
    }

    void openRecipe(Player p) {
        Holder h = new Holder(false);
        h.inventory = Bukkit.createInventory(h, 27, Component.text("Custom recipes"));
        ItemStack coal = new ItemStack(Material.COAL), iron = new ItemStack(Material.RAW_IRON),
                stick = new ItemStack(Material.STICK);
        ItemStack[] grid = {coal, coal, coal, iron, stick, iron, null, stick, null};
        ItemStack filler = icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) h.inventory.setItem(i, filler);
        for (int i = 0; i < 9; i++) h.inventory.setItem(2 + i % 3 + 9 * (i / 3), grid[i]);
        h.inventory.setItem(15, SmeltersPickaxe.create(plugin));
        p.openInventory(h.inventory);
    }

    private ItemStack icon(Material m, String name, String... lore) {
        ItemStack item = new ItemStack(m);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
        meta.lore(Arrays.stream(lore).map(l -> (Component) Component.text(l, NamedTextColor.GRAY)).toList());
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Holder h)) return;
        e.setCancelled(true);
        if (!h.settings || e.getClickedInventory() != h.inventory) return;
        if (!(e.getWhoClicked() instanceof Player p) || !p.hasPermission("hg.admin")) return;
        if (!e.isLeftClick() && !e.isRightClick()) return;
        if (!idle.getAsBoolean()) {
            p.sendMessage(Component.text("Stop the game first.", NamedTextColor.RED));
            return;
        }
        if (e.getSlot() == 16) {
            plugin.setDuos(!plugin.getConfig().getBoolean("duos"));
        } else if (e.getSlot() >= 29 && e.getSlot() < 29 + Twist.values().length) {
            Twist t = Twist.values()[e.getSlot() - 29];
            plugin.getConfig().set(t.key, !plugin.getConfig().getBoolean(t.key));
            plugin.saveConfig();
        } else {
            Setting s = SETTINGS.stream().filter(x -> x.slot() == e.getSlot()).findFirst().orElse(null);
            if (s == null) return;
            int value = plugin.getConfig().getInt(s.key()) + (e.isRightClick() ? -s.step() : s.step());
            plugin.getConfig().set(s.key(), Math.max(s.min(), Math.min(s.max(), value)));
            plugin.saveConfig();
        }
        draw(h.inventory);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1f);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Holder) e.setCancelled(true);
    }
}
