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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** The /hg gui settings screen and the /recipe viewer. */
final class Menus implements Listener {
    private static final class Holder implements InventoryHolder {
        final int page; // -2 settings, -1 recipe list, 0+ one recipe
        Inventory inventory;
        Holder(int page) { this.page = page; }
        @Override public Inventory getInventory() { return inventory; }
    }

    private record Setting(int slot, Material icon, String key, String label, int step, int min, int max) {}

    private static final List<Setting> SETTINGS = List.of(
            new Setting(10, Material.CLOCK, "countdown-seconds", "Countdown (s)", 5, 5, 60),
            new Setting(11, Material.SHIELD, "grace-seconds", "Grace period (s)", 15, 0, 300),
            new Setting(12, Material.CHEST, "refill-after-seconds", "Chest refill at (s)", 60, 60, 1800),
            new Setting(13, Material.MAP, "border-start", "Border start size", 50, 100, 1000),
            new Setting(14, Material.IRON_BARS, "border-end", "Border end size", 5, 65, 150),
            new Setting(15, Material.COMPASS, "border-shrink-seconds", "Deathmatch at (s)", 60, 60, 3600),
            new Setting(22, Material.DIAMOND_ORE, "ore-multiplier", "Ore drop multiplier", 1, 1, 10),
            new Setting(21, Material.ENDER_CHEST, "supply-drop-seconds", "Supply drop every (s), 0 = off", 30, 0, 900),
            new Setting(4, Material.NETHER_STAR, "twist-seconds", "Twist every (s), 0 = off", 30, 0, 900),
            new Setting(41, Material.NETHERRACK, "br-nether-minutes", "BR nether time (min)", 1, 5, 30),
            new Setting(42, Material.WHITE_BED, "br-grace-minutes", "BR grace (min)", 1, 1, 30),
            new Setting(43, Material.FILLED_MAP, "br-border-size", "BR border size", 100, 500, 2000),
            new Setting(44, Material.PISTON, "br-shrink-seconds", "BR shrink time (s)", 60, 120, 1800));

    private record Toggle(int slot, Material icon, String key, String label, String about) {}

    private static final List<Toggle> TOGGLES = List.of(
            new Toggle(36, Material.COMPASS, "compass", "Tracker compass", "Points at the closest enemy during PvP"),
            new Toggle(37, Material.GOLDEN_CARROT, "natural-regen", "Natural regen", "Turn off for UHC style"),
            new Toggle(38, Material.FEATHER, "fall-damage", "Fall damage", "Whether falling hurts"),
            new Toggle(39, Material.GOLDEN_APPLE, "kill-reward", "Kill reward", "Golden apple for each kill"));

    private final HungerGames plugin;
    private final BooleanSupplier idle;

    Menus(HungerGames plugin, BooleanSupplier idle) { this.plugin = plugin; this.idle = idle; }

    void openSettings(Player p) {
        Holder h = new Holder(-2);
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
        for (Toggle t : TOGGLES)
            inv.setItem(t.slot(), icon(t.icon(),
                    t.label() + ": " + (plugin.getConfig().getBoolean(t.key()) ? "ON" : "OFF"), t.about(), "Click to toggle"));
        int size = plugin.getConfig().getInt("team-size");
        inv.setItem(16, icon(Material.PLAYER_HEAD, "Default mode: " + HungerGames.modeName(size), "Click to switch"));
    }

    private record Recipe(ItemStack result, String[] shape, Map<Character, Material> ingredients) {}

    private List<Recipe> recipes() {
        List<Recipe> all = new ArrayList<>();
        all.add(new Recipe(SmeltersPickaxe.create(plugin), new String[]{"CCC", "RSR", " S "},
                Map.of('C', Material.COAL, 'R', Material.RAW_IRON, 'S', Material.STICK)));
        for (Legendary l : Legendary.values()) all.add(new Recipe(l.create(plugin), l.shape, l.ingredients));
        return all;
    }

    void openRecipe(Player p) { openRecipe(p, -1); }

    /** Minecraft has its own /recipe command, so catch ours first to be sure the menu opens. */
    @EventHandler
    public void onRecipeCommand(org.bukkit.event.player.PlayerCommandPreprocessEvent e) {
        if (!e.getMessage().trim().equalsIgnoreCase("/recipe")) return;
        e.setCancelled(true);
        openRecipe(e.getPlayer());
    }

    private void openRecipe(Player p, int page) {
        Holder h = new Holder(page);
        h.inventory = Bukkit.createInventory(h, 27, Component.text("Custom recipes"));
        ItemStack filler = icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) h.inventory.setItem(i, filler);
        List<Recipe> all = recipes();
        if (page < 0) {
            for (int i = 0; i < all.size(); i++) {
                ItemStack item = all.get(i).result();
                ItemMeta meta = item.getItemMeta();
                List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
                lore.add(Component.text("Click to see the recipe", NamedTextColor.YELLOW));
                meta.lore(lore);
                item.setItemMeta(meta);
                h.inventory.setItem(11 + i, item);
            }
        } else {
            Recipe recipe = all.get(page);
            for (int i = 0; i < 9; i++) {
                int row = i / 3;
                char c = row < recipe.shape().length ? recipe.shape()[row].charAt(i % 3) : ' ';
                Material m = recipe.ingredients().get(c);
                h.inventory.setItem(2 + i % 3 + 9 * row, m == null ? null : new ItemStack(m));
            }
            h.inventory.setItem(15, recipe.result());
            h.inventory.setItem(18, icon(Material.ARROW, "Back"));
        }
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
        if (e.getClickedInventory() != h.inventory) return;
        if (h.page != -2) {
            if (!(e.getWhoClicked() instanceof Player viewer)) return;
            int next = h.page == -1 && e.getSlot() >= 11 && e.getSlot() < 11 + recipes().size() ? e.getSlot() - 11
                    : h.page >= 0 && e.getSlot() == 18 ? -1 : -2;
            if (next != -2) Bukkit.getScheduler().runTask(plugin, () -> openRecipe(viewer, next));
            return;
        }
        if (!(e.getWhoClicked() instanceof Player p) || !p.hasPermission("hg.admin")) return;
        if (!e.isLeftClick() && !e.isRightClick()) return;
        if (!idle.getAsBoolean()) {
            p.sendMessage(Component.text("Stop the game first.", NamedTextColor.RED));
            return;
        }
        if (e.getSlot() == 16) {
            plugin.setTeamSize(plugin.getConfig().getInt("team-size") % 3 + 1);
        } else if (TOGGLES.stream().anyMatch(t -> t.slot() == e.getSlot())) {
            String key = TOGGLES.stream().filter(t -> t.slot() == e.getSlot()).findFirst().orElseThrow().key();
            plugin.getConfig().set(key, !plugin.getConfig().getBoolean(key));
            plugin.saveConfig();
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
