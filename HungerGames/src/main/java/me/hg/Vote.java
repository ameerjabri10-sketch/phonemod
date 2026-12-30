package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/** The vote before each round: map, team size, shields and gear. */
final class Vote implements Listener, CommandExecutor {
    /** What won. */
    record Result(int arena, int teamSize, boolean shields, int gear, MatchLength length) {}

    interface Done { void accept(Result result); }

    private record Option(int slot, int group, int value, Material icon, String label) {}

    private static final List<Option> OPTIONS = List.of(
            new Option(2, 0, 1, Material.GOLD_BLOCK, "Map: Golden Horn"),
            new Option(4, 0, 2, Material.BLUE_ICE, "Map: Ice Crystal"),
            new Option(6, 0, 3, Material.CRIMSON_NYLIUM, "Map: Nether Pyramid"),
            new Option(11, 1, 1, Material.IRON_SWORD, "Solo"),
            new Option(13, 1, 2, Material.PLAYER_HEAD, "Duos"),
            new Option(15, 1, 3, Material.CAKE, "Trios"),
            new Option(21, 2, 1, Material.SHIELD, "Shields"),
            new Option(23, 2, 0, Material.BARRIER, "Shieldless"),
            new Option(29, 3, 0, Material.LEATHER_CHESTPLATE, "Gear: Basic"),
            new Option(31, 3, 1, Material.IRON_CHESTPLATE, "Gear: Normal"),
            new Option(33, 3, 2, Material.DIAMOND_CHESTPLATE, "Gear: OP"),
            new Option(38, 4, 0, Material.FEATHER, "Length: Short"),
            new Option(40, 4, 1, Material.CLOCK, "Length: Medium"),
            new Option(42, 4, 2, Material.ANVIL, "Length: Long"));

    private final class Holder implements InventoryHolder {
        Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }

    private final JavaPlugin plugin;
    private final List<Map<UUID, Integer>> votes =
            List.of(new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>());
    private final Set<Integer> maps = new HashSet<>();
    private final Random random = new Random();
    private BukkitTask timer;
    private Done done;
    private int seconds;
    private int defaultSize;

    Vote(JavaPlugin plugin) { this.plugin = plugin; }

    boolean running() { return timer != null; }

    /** fixedMap is 0 to let players vote on the map. */
    void open(int fixedMap, Set<Integer> available, int teamSize, Done whenDone) {
        defaultSize = teamSize;
        maps.clear();
        if (fixedMap == 0) maps.addAll(available);
        else maps.add(fixedMap);
        votes.forEach(Map::clear);
        done = whenDone;
        seconds = Math.max(5, plugin.getConfig().getInt("vote-seconds", 20));
        Bukkit.getOnlinePlayers().stream().filter(p -> p.getGameMode() != GameMode.SPECTATOR).forEach(this::show);
        timer = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    void cancel() {
        if (timer != null) timer.cancel();
        timer = null;
        closeAll();
    }

    private void tick() {
        seconds--;
        Bukkit.getOnlinePlayers().forEach(p ->
                p.sendActionBar(Component.text("Voting ends in " + seconds + "s  (/vote)", NamedTextColor.YELLOW)));
        boolean everyone = Bukkit.getOnlinePlayers().stream()
                .filter(p -> p.getGameMode() != GameMode.SPECTATOR)
                .allMatch(p -> votes.stream().allMatch(v -> v.containsKey(p.getUniqueId())));
        if (seconds > 0 && !everyone) return;

        int map = winner(0, List.copyOf(maps));
        int size = votes.get(1).isEmpty() ? defaultSize : winner(1, List.of(1, 2, 3));
        Result result = new Result(map, size, winner(2, List.of(1, 0)) == 1,
                winner(3, List.of(Gear.NORMAL, 0, 2)),
                MatchLength.values()[winner(4, List.of(1, 0, 2))]);
        cancel();
        Bukkit.broadcast(Component.text("Vote result: arena " + result.arena() + ", "
                + HungerGames.modeName(result.teamSize()) + ", "
                + (result.shields() ? "shields" : "shieldless") + ", "
                + Gear.NAMES.get(result.gear()) + " gear, " + result.length().label + " game", NamedTextColor.GOLD));
        done.accept(result);
    }

    /** Most votes wins and ties are random. With no votes, shields are on and gear is normal. */
    private int winner(int group, List<Integer> choices) {
        Map<Integer, Integer> count = new HashMap<>();
        votes.get(group).values().forEach(v -> count.merge(v, 1, Integer::sum));
        if (count.isEmpty() && group > 0) return choices.get(0);
        int best = choices.stream().mapToInt(c -> count.getOrDefault(c, 0)).max().orElse(0);
        List<Integer> tied = choices.stream().filter(c -> count.getOrDefault(c, 0) == best).toList();
        return tied.get(random.nextInt(tied.size()));
    }

    private void show(Player p) {
        Holder h = new Holder();
        h.inventory = Bukkit.createInventory(h, 45, Component.text("Vote for this round"));
        draw(h.inventory, p.getUniqueId());
        p.openInventory(h.inventory);
    }

    private void draw(Inventory inv, UUID viewer) {
        for (Option o : OPTIONS) {
            if (o.group() == 0 && !maps.contains(o.value())) continue;
            ItemStack item = new ItemStack(o.icon());
            ItemMeta meta = item.getItemMeta();
            meta.displayName(Component.text(o.label(), NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            long total = votes.get(o.group()).values().stream().filter(v -> v == o.value()).count();
            meta.lore(List.of(Component.text("Votes: " + total, NamedTextColor.GRAY)));
            Integer mine = votes.get(o.group()).get(viewer);
            meta.setEnchantmentGlintOverride(mine != null && mine == o.value()); // your pick glows
            item.setItemMeta(meta);
            inv.setItem(o.slot(), item);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Holder h)) return;
        e.setCancelled(true);
        if (!running() || e.getClickedInventory() != h.inventory || !(e.getWhoClicked() instanceof Player p)
                || p.getGameMode() == GameMode.SPECTATOR) return;
        for (Option o : OPTIONS) {
            if (o.slot() != e.getSlot() || (o.group() == 0 && !maps.contains(o.value()))) continue;
            votes.get(o.group()).put(p.getUniqueId(), o.value());
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1f);
        }
        for (Player viewer : Bukkit.getOnlinePlayers())
            if (viewer.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder open)
                draw(open.inventory, viewer.getUniqueId());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Holder) e.setCancelled(true);
    }

    private void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers())
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder) p.closeInventory();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player p) {
            if (running()) show(p);
            else p.sendMessage(Component.text("No vote is running.", NamedTextColor.RED));
        }
        return true;
    }
}
