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
        final int page; // -2 and below settings, -1 recipe list, 0+ one recipe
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
            new Setting(44, Material.PISTON, "br-shrink-seconds", "BR shrink time (s)", 60, 120, 1800),
            new Setting(45, Material.DIAMOND_AXE, "legendary-cooldowns.thor-seconds", "Thor cooldown (s)", 1, 1, 60),
            new Setting(46, Material.BOW, "legendary-cooldowns.ender-bow-seconds", "Ender Bow cooldown (s)", 1, 1, 60),
            new Setting(47, Material.REPEATER, "vote-seconds", "Voting time (s)", 5, 5, 120),
            new Setting(48, Material.IRON_SWORD, "br-opening-seconds", "BR opening PvP (s)", 15, 15, 300),
            new Setting(49, Material.BARRIER, "br-border-end", "BR final border size", 5, 5, 200),
            new Setting(50, Material.CHEST, "loot-rolls", "Min chest loot rolls", 1, 1, 10),
            new Setting(51, Material.MAGMA_BLOCK, "border-contact-damage", "Border contact damage", 1, 0, 20));

    private record Toggle(int slot, Material icon, String key, String label, String about) {}

    private static final List<Toggle> TOGGLES = List.of(
            new Toggle(36, Material.COMPASS, "compass", "Tracker compass", "Points at the closest enemy during PvP"),
            new Toggle(37, Material.GOLDEN_CARROT, "natural-regen", "Natural regen", "Turn off for UHC style"),
            new Toggle(38, Material.FEATHER, "fall-damage", "Fall damage", "Whether falling hurts"),
            new Toggle(39, Material.GOLDEN_APPLE, "kill-reward", "Kill reward", "Golden apple for each kill"),
            new Toggle(27, Material.IRON_SWORD, "friendly-fire", "Friendly fire", "Allow teammates to damage each other"),
            new Toggle(28, Material.NETHER_STAR, "deathmatch-enabled", "Deathmatch", "Teleport survivors to the arena"));

    private final HungerGames plugin;
    private final Recipes recipes;
    private final BooleanSupplier idle;

    Menus(HungerGames plugin, BooleanSupplier idle) {
        this.plugin = plugin;
        this.idle = idle;
        this.recipes = new Recipes(plugin);
    }

    Recipes recipes() { return recipes; }

    private static final int SETTINGS_HOME = -2, GAME_RULES = -3, BATTLE_ROYALE = -4, TWISTS = -5, EXTRAS = -6;
    private static final int[] MENU_SLOTS = {
            10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43
    };

    void openSettings(Player p) {
        openSettings(p, SETTINGS_HOME);
    }

    private void openSettings(Player p, int page) {
        Holder h = new Holder(page);
        String title = switch (page) {
            case GAME_RULES -> "Game rules";
            case BATTLE_ROYALE -> "Battle royale settings";
            case TWISTS -> "Twist settings";
            case EXTRAS -> "Extras";
            default -> "Match settings";
        };
        h.inventory = Bukkit.createInventory(h, 54, Component.text(title));
        draw(h);
        p.openInventory(h.inventory);
    }

    private List<Setting> settingsFor(int page) {
        return SETTINGS.stream().filter(s -> switch (page) {
            case GAME_RULES -> !s.key().startsWith("br-") && !s.key().equals("twist-seconds");
            case BATTLE_ROYALE -> s.key().startsWith("br-");
            case TWISTS -> s.key().equals("twist-seconds");
            default -> false;
        }).toList();
    }

    private void draw(Holder h) {
        Inventory inv = h.inventory;
        inv.clear();
        if (h.page == SETTINGS_HOME) {
            inv.setItem(20, icon(Material.COMPARATOR, "Game rules", "Match, loot, and weapon settings"));
            inv.setItem(22, icon(Material.FILLED_MAP, "Battle royale", "Border, PvP, and nether settings"));
            inv.setItem(24, icon(Material.NETHER_STAR, "Twists", "Choose which random events can happen"));
            inv.setItem(31, icon(Material.CHEST_MINECART, "Extras", "10 more match options"));
            boolean anonymous = plugin.getConfig().getBoolean("anonymous-mode", false);
            inv.setItem(39, icon(Material.PLAYER_HEAD, "Anonymous opponents: " + (anonymous ? "ON" : "OFF"),
                    "Opponents get random player skins", "Teammates see each other normally",
                    "Requires LibsDisguises and PacketEvents"));
            boolean legendaries = plugin.getConfig().getBoolean("legendaries-enabled");
            inv.setItem(40, icon(legendaries ? Material.LIME_DYE : Material.GRAY_DYE,
                    "Legendaries: " + (legendaries ? "ON" : "OFF"), "Legendary crafting and powers", "Click to toggle"));
            return;
        }
        inv.setItem(49, icon(Material.ARROW, "Back", "Return to match settings"));
        List<Setting> settings = settingsFor(h.page);
        int index = 0;
        for (Setting s : settings)
            inv.setItem(MENU_SLOTS[index++], icon(s.icon(), s.label() + ": " + settingValue(s),
                    "Left click +" + s.step(), "Right click -" + s.step()));
        if (h.page == EXTRAS) {
            for (Extra x : Extra.values())
                inv.setItem(MENU_SLOTS[index++], icon(x.icon,
                        x.title + ": " + (plugin.getConfig().getBoolean(x.key) ? "ON" : "OFF"),
                        x.description, "Click to toggle"));
        } else if (h.page == TWISTS) {
            for (Twist t : Twist.values())
                inv.setItem(MENU_SLOTS[index++], icon(t.icon,
                        t.title + ": " + (plugin.getConfig().getBoolean(t.key) ? "ON" : "OFF"),
                        t.description, "Click to toggle"));
        } else if (h.page == GAME_RULES) {
            for (Toggle t : TOGGLES)
                inv.setItem(MENU_SLOTS[index++], icon(t.icon(),
                        t.label() + ": " + (plugin.getConfig().getBoolean(t.key()) ? "ON" : "OFF"), t.about(), "Click to toggle"));
            int size = plugin.getConfig().getInt("team-size");
            inv.setItem(MENU_SLOTS[index], icon(Material.PLAYER_HEAD, "Default mode: " + HungerGames.modeName(size), "Click to switch"));
        }
    }

    private int settingValue(Setting setting) {
        int defaultValue = setting.key().equals("legendary-cooldowns.thor-seconds") ? 5
                : setting.key().equals("legendary-cooldowns.ender-bow-seconds") ? 10 : 0;
        return defaultValue == 0 ? plugin.getConfig().getInt(setting.key())
                : plugin.getConfig().getInt(setting.key(), defaultValue);
    }

    private static final int[] GRID = {2, 3, 4, 11, 12, 13, 20, 21, 22};

    private static boolean canEdit(Player p) {
        return p.getGameMode() == org.bukkit.GameMode.CREATIVE && p.hasPermission("hg.admin");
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
        if (page < 0) {
            for (int i = 0; i < recipes.size(); i++) {
                ItemStack item = recipes.result(i);
                ItemMeta meta = item.getItemMeta();
                List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
                lore.add(Component.text("Click to see the recipe", NamedTextColor.YELLOW));
                meta.lore(lore);
                item.setItemMeta(meta);
                h.inventory.setItem(11 + i, item);
            }
        } else {
            Material[] grid = recipes.grid(page);
            for (int i = 0; i < 9; i++)
                h.inventory.setItem(GRID[i], grid[i] == null ? null : new ItemStack(grid[i]));
            h.inventory.setItem(15, recipes.result(page));
            if (canEdit(p)) {
                h.inventory.setItem(26, icon(Material.LIME_DYE, "Save recipe",
                        "Pick up an item from your inventory,", "then click a grid slot.", "Click with nothing to clear it."));
                h.inventory.setItem(8, icon(Material.RED_DYE, "Reset to default"));
            }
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
        // while editing, let creative admins pick items up from their own inventory
        if (h.page >= 0 && e.getWhoClicked() instanceof Player editor && canEdit(editor)
                && e.getClickedInventory() != null && e.getClickedInventory() != h.inventory
                && (e.getClick() == org.bukkit.event.inventory.ClickType.LEFT
                || e.getClick() == org.bukkit.event.inventory.ClickType.RIGHT)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != h.inventory) return;
        if (h.page >= -1) {
            if (!(e.getWhoClicked() instanceof Player viewer)) return;
            if (h.page >= 0 && canEdit(viewer)) edit(viewer, h, e);
            int next = h.page == -1 && e.getSlot() >= 11 && e.getSlot() < 11 + recipes.size() ? e.getSlot() - 11
                    : h.page >= 0 && e.getSlot() == 18 ? -1 : -2;
            if (next != -2) Bukkit.getScheduler().runTask(plugin, () -> openRecipe(viewer, next));
            return;
        }
        if (!(e.getWhoClicked() instanceof Player p) || !p.hasPermission("hg.admin")) return;
        if (!e.isLeftClick() && !e.isRightClick()) return;
        if (h.page == SETTINGS_HOME) {
            int page = switch (e.getSlot()) {
                case 20 -> GAME_RULES;
                case 22 -> BATTLE_ROYALE;
                case 24 -> TWISTS;
                case 31 -> EXTRAS;
                default -> SETTINGS_HOME;
            };
            if (page != SETTINGS_HOME) Bukkit.getScheduler().runTask(plugin, () -> openSettings(p, page));
            else if (e.getSlot() == 39 || e.getSlot() == 40) {
                if (!idle.getAsBoolean()) p.sendMessage(Component.text("Stop the game first.", NamedTextColor.RED));
                else if (e.getSlot() == 39 && !plugin.getConfig().getBoolean("anonymous-mode", false)
                        && !Bukkit.getPluginManager().isPluginEnabled("LibsDisguises"))
                    p.sendMessage(Component.text("Install LibsDisguises and PacketEvents first.", NamedTextColor.RED));
                else toggle(p, h, e.getSlot() == 39 ? "anonymous-mode" : "legendaries-enabled");
            }
            return;
        }
        if (e.getSlot() == 49) {
            Bukkit.getScheduler().runTask(plugin, () -> openSettings(p, SETTINGS_HOME));
            return;
        }
        if (!idle.getAsBoolean()) {
            p.sendMessage(Component.text("Stop the game first.", NamedTextColor.RED));
            return;
        }
        int index = -1;
        for (int i = 0; i < MENU_SLOTS.length; i++) if (MENU_SLOTS[i] == e.getSlot()) index = i;
        if (index < 0) return;
        List<Setting> settings = settingsFor(h.page);
        if (index < settings.size()) {
            Setting s = settings.get(index);
            int value = settingValue(s) + (e.isRightClick() ? -s.step() : s.step());
            plugin.getConfig().set(s.key(), Math.max(s.min(), Math.min(s.max(), value)));
            plugin.saveConfig();
        } else if (h.page == GAME_RULES && index < settings.size() + TOGGLES.size()) {
            String key = TOGGLES.get(index - settings.size()).key();
            plugin.getConfig().set(key, !plugin.getConfig().getBoolean(key));
            plugin.saveConfig();
        } else if (h.page == GAME_RULES && index == settings.size() + TOGGLES.size()) {
            plugin.setTeamSize(plugin.getConfig().getInt("team-size") % 3 + 1);
        } else if (h.page == TWISTS && index < settings.size() + Twist.values().length) {
            Twist t = Twist.values()[index - settings.size()];
            plugin.getConfig().set(t.key, !plugin.getConfig().getBoolean(t.key));
            plugin.saveConfig();
        } else if (h.page == EXTRAS && index < Extra.values().length) {
            toggle(p, h, Extra.values()[index].key);
            return;
        } else {
            return;
        }
        refresh(p, h);
    }

    private void toggle(Player p, Holder h, String key) {
        plugin.getConfig().set(key, !plugin.getConfig().getBoolean(key));
        plugin.saveConfig();
        refresh(p, h);
    }

    private void refresh(Player p, Holder h) {
        draw(h);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1f);
    }

    private void edit(Player p, Holder h, InventoryClickEvent e) {
        int slot = e.getSlot();
        if (java.util.Arrays.stream(GRID).anyMatch(g -> g == slot)) {
            ItemStack held = e.getCursor();
            h.inventory.setItem(slot, held == null || held.getType().isAir() ? null : new ItemStack(held.getType()));
        } else if (slot == 26) {
            Material[] grid = new Material[9];
            for (int i = 0; i < 9; i++) {
                ItemStack item = h.inventory.getItem(GRID[i]);
                grid[i] = item == null ? null : item.getType();
            }
            boolean saved = recipes.save(h.page, grid);
            p.sendMessage(Component.text(saved ? "Recipe saved." : "A recipe needs at least one item.",
                    saved ? NamedTextColor.GREEN : NamedTextColor.RED));
        } else if (slot == 8) {
            recipes.reset(h.page);
            Bukkit.getScheduler().runTask(plugin, () -> openRecipe(p, h.page));
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Holder) e.setCancelled(true);
    }
}
