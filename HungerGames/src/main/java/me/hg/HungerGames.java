package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Container;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

public final class HungerGames extends JavaPlugin implements Listener {
    private enum State { IDLE, COUNTDOWN, RUNNING, ENDING }

    private State state = State.IDLE;
    private final Set<UUID> alive = new HashSet<>();
    private final Set<UUID> needsReset = new HashSet<>();
    private final Set<Location> filled = new HashSet<>();
    private final LegendaryCrafts craftedLegendaries = new LegendaryCrafts();
    private final Random random = new Random();
    private BukkitTask timer;
    private Location center;
    private int seconds;
    private boolean deathmatch;
    private double oldBorderSize;
    private Location oldBorderCenter;
    private double oldBorderBuffer;

    private final MapReset map = new MapReset(() -> state != State.IDLE);
    private final Teams teams = new Teams();
    private final Anonymous anonymous = new Anonymous(this, teams);
    private boolean glowWarned;
    private final Menus menus = new Menus(this, () -> state == State.IDLE);

    private final Lobby lobby = new Lobby(this);
    private ArenaGuard guard;
    private Extras extras;
    private Leaderboard leaderboard;
    private final Vote vote = new Vote(this);
    private boolean shields = true;
    private int gear = Gear.NORMAL;
    private MatchLength matchLength = MatchLength.MEDIUM;
    private int teamSize = 1;
    private boolean br, netherOpen;
    private int timed(String key) { return matchLength.scale(getConfig().getInt(key)); }
    private int brOpeningSeconds() { return matchLength.scale(Math.max(15, getConfig().getInt("br-opening-seconds", 60))); }

    private void openVote(CommandSender sender, int fixedMap, boolean royale) {
        if (state != State.IDLE || vote.running()) { fail(sender, "A game or vote is already running."); return; }
        Set<Integer> maps = new TreeSet<>();
        for (int n = 1; n <= 4; n++) if (getConfig().getLocation(key(n)) != null) maps.add(n);
        if (fixedMap == 0) maps.remove(4); // arena 4 is kept for battle royale
        if (fixedMap == 4 && getConfig().getLocation(key(4)) != null) maps.add(4); // battle royale only
        if (maps.isEmpty() || (fixedMap != 0 && !maps.contains(fixedMap))) {
            fail(sender, "That arena isn't set. Use /hg build first.");
            return;
        }
        long ready = Bukkit.getOnlinePlayers().stream().filter(p -> p.getGameMode() != GameMode.SPECTATOR).count();
        if (ready < 2 || ready > Cornucopia.PEDESTALS) { fail(sender, "Need 2 to 24 players."); return; }
        vote.open(fixedMap, maps, getConfig().getInt("team-size"), result -> {
            shields = result.shields();
            gear = result.gear();
            matchLength = result.length();
            teamSize = result.teamSize();
            br = royale;
            start(sender, result.arena());
        });
    }

    private boolean pvp() {
        if (!br) return seconds >= timed("grace-seconds");
        return seconds < brOpeningSeconds() || seconds >= brOpeningSeconds() + matchLength.scale(getConfig().getInt("br-grace-minutes") * 60);
    }

    @EventHandler
    public void onCraftShield(PrepareItemCraftEvent e) {
        if (!legendariesEnabled() && legendaryRecipe(e.getRecipe()) != null) e.getInventory().setResult(null);
        if (state != State.IDLE && !shields && e.getInventory().getResult() != null
                && e.getInventory().getResult().getType() == Material.SHIELD) e.getInventory().setResult(null);
        Legendary legendary = legendaryRecipe(e.getRecipe());
        if (brRound() && legendary != null && craftedLegendaries.contains(legendary.name()))
            e.getInventory().setResult(null);
    }

    private boolean brRound() { return br && (state == State.COUNTDOWN || state == State.RUNNING); }

    private Legendary legendaryRecipe(Recipe recipe) {
        if (!(recipe instanceof Keyed keyed)) return null;
        for (Legendary legendary : Legendary.values())
            if (legendary.key(this).equals(keyed.getKey())) return legendary;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void limitLegendaryCraft(CraftItemEvent e) {
        Legendary legendary = legendaryRecipe(e.getRecipe());
        if (!brRound() || legendary == null) return;
        InventoryAction action = e.getAction();
        boolean pickup = action == InventoryAction.PICKUP_ALL || action == InventoryAction.PICKUP_HALF
                || action == InventoryAction.PICKUP_ONE || action == InventoryAction.PICKUP_SOME;
        LegendaryCrafts.Decision decision = craftedLegendaries.check(legendary.name(), e.isShiftClick(),
                pickup, e.getCursor() == null || e.getCursor().getType().isAir());
        if (decision != LegendaryCrafts.Decision.ALLOW) {
            e.setCancelled(true);
            e.getWhoClicked().sendMessage(decision == LegendaryCrafts.Decision.ALREADY_CRAFTED
                    ? legendary.title + " has already been crafted this round."
                    : "Click the legendary result with an empty cursor to craft it.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void announceLegendaryCraft(CraftItemEvent e) {
        Legendary legendary = legendaryRecipe(e.getRecipe());
        if (!brRound() || legendary == null || !(e.getWhoClicked() instanceof Player player)) return;
        if (!craftedLegendaries.record(legendary.name())) return;
        say(anonymous.name(player) + " crafted " + legendary.title
                + "! It cannot be crafted again until the round ends.", NamedTextColor.GOLD);
        sound(Sound.UI_TOAST_CHALLENGE_COMPLETE);
    }

    @EventHandler(ignoreCancelled = true)
    public void blockAutomatedLegendaryCraft(CrafterCraftEvent e) {
        if ((brRound() || !legendariesEnabled()) && legendaryRecipe(e.getRecipe()) != null) e.setCancelled(true);
    }

    private boolean legendariesEnabled() { return getConfig().getBoolean("legendaries-enabled"); }

    static String modeName(int size) { return size == 3 ? "Trios" : size == 2 ? "Duos" : "Solo"; }

    void setTeamSize(int size) {
        getConfig().set("team-size", size);
        saveConfig();
        say("Mode set to " + modeName(size) + ".", NamedTextColor.AQUA);
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(map, this);
        getServer().getPluginManager().registerEvents(lobby, this);
        guard = new ArenaGuard(this, map);
        getServer().getPluginManager().registerEvents(guard, this);
        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(new SmeltersPickaxe(this), this);
        menus.recipes().registerAll();
        getServer().getPluginManager().registerEvents(new LegendaryEffects(this), this);
        extras = new Extras(this, p -> state == State.RUNNING && alive.contains(p.getUniqueId()),
                anonymous::name, anonymous::enabled);
        getServer().getPluginManager().registerEvents(extras, this);
        leaderboard = new Leaderboard(this);
        getCommand("leaderboard").setExecutor(leaderboard);
        getCommand("br").setExecutor(this);
        getCommand("lobby").setExecutor(this);
        getCommand("vote").setExecutor(vote);
        getCommand("customweapon").setExecutor(this);
        getServer().getPluginManager().registerEvents(vote, this);
        Bukkit.getScheduler().runTaskTimer(this, this::glow, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, this::borderDamage, 5L, 5L);
    }

    @Override
    public void onDisable() {
        if (state != State.IDLE) reset();
        if (leaderboard != null) leaderboard.remove();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("customweapon")) {
            if (!sender.hasPermission("hg.admin")) return fail(sender, "You do not have permission.");
            if (!legendariesEnabled()) return fail(sender, "Legendaries are turned off in /hg gui.");
            if (args.length < 2 || args.length > 3 || !args[0].equalsIgnoreCase("give")) return false;
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) return fail(sender, "Player not found or not online.");
            List<Legendary> selected;
            if (args.length == 2 || args[2].equalsIgnoreCase("all")) {
                selected = List.of(Legendary.values());
            } else {
                selected = Arrays.stream(Legendary.values())
                        .filter(l -> l.name().equalsIgnoreCase(args[2].replace('-', '_'))).toList();
                if (selected.isEmpty()) return fail(sender, "Choose vampire, thor, ender_bow, hermes, or all.");
            }
            int dropped = 0;
            for (Legendary legendary : selected) {
                for (ItemStack item : target.getInventory().addItem(legendary.create(this)).values()) {
                    target.getWorld().dropItemNaturally(target.getLocation(), item);
                    dropped++;
                }
            }
            sender.sendMessage("Gave " + selected.size() + " legendary item(s) to " + target.getName()
                    + (dropped > 0 ? "; " + dropped + " dropped because their inventory was full." : "."));
            return true;
        }
        if (command.getName().equalsIgnoreCase("recipe")) {
            if (sender instanceof Player p) menus.openRecipe(p);
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase();
        if (command.getName().equalsIgnoreCase("lobby")) {
            if (!(sender instanceof Player p)) return true;
            if (p.isDead()) return fail(sender, "Respawn first.");
            if (state != State.IDLE && alive.contains(p.getUniqueId()))
                return fail(sender, "You can't leave while you're still in the game.");
            if (lobby.spawn() == null) return fail(sender, "No lobby yet. An op needs to run /hg lobby.");
            sendHome(p);
            return true;
        }
        if (command.getName().equalsIgnoreCase("br")) {
            if (sub.equals("start")) openVote(sender, 4, true);
            else if (sub.equals("stop")) return onCommand(sender, getCommand("hg"), "hg", new String[]{"stop"});
            else if (sub.equals("structures") || sub.equals("destroy"))
                structures(sender, sub, 4, getConfig().getDouble("br-border-size"));
            else return false;
            return true;
        }
        if (sub.equals("gui")) {
            if (sender instanceof Player p) menus.openSettings(p);
            return true;
        }
        if (sub.equals("stop")) {
            if (vote.running()) {
                vote.cancel();
                say("The vote was cancelled.", NamedTextColor.RED);
                return true;
            }
            if (state == State.IDLE) return fail(sender, "No game is running.");
            reset();
            say("The game was stopped.", NamedTextColor.RED);
            return true;
        }
        if (sub.equals("mode")) {
            if (state != State.IDLE) return fail(sender, "Stop the game first.");
            int size = args.length < 2 ? 0 : List.of("solo", "duos", "trios").indexOf(args[1].toLowerCase()) + 1;
            if (size == 0) return false;
            setTeamSize(size);
            return true;
        }
        if (sub.equals("start")) {
            int n = arena(args);
            if (n == 0) return fail(sender, "Pick arena 1 to 4.");
            openVote(sender, args.length < 2 ? 0 : n, false);
            return true;
        }
        if (sub.equals("lobby")) {
            if (!(sender instanceof Player p)) return fail(sender, "Run this in game.");
            if (state != State.IDLE) return fail(sender, "Stop the game first.");
            lobby.build(p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5));
            p.teleport(lobby.spawn());
            sender.sendMessage("Lobby built and saved.");
            return true;
        }
        if (sub.equals("structures") || sub.equals("destroy")) {
            int n = arena(args);
            if (n == 0) return fail(sender, "Pick arena 1 to 4.");
            structures(sender, sub, n, getConfig().getDouble("border-start"));
            return true;
        }
        if (!(sub.equals("build") || sub.equals("setspawn"))) return false;
        if (!(sender instanceof Player p)) return fail(sender, "Run this in game.");
        if (state != State.IDLE) return fail(sender, "Stop the game first.");
        Location l = p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5);
        int n = arena(args);
        if (n == 0) return fail(sender, "Pick arena 1 to 4.");
        for (int other = 1; other <= 4; other++) {
            Location o = getConfig().getLocation(key(other));
            if (other != n && o != null && o.getWorld().equals(l.getWorld()) && o.distance(l) < (n == 4 || other == 4 ? 600 : 350)) // battle royale needs more room
                return fail(sender, "Too close to arena " + other + ". Move at least "
                        + (n == 4 || other == 4 ? 600 : 350) + " blocks away.");
        }
        getConfig().set(key(n), l);
        saveConfig();
        if (sub.equals("build")) {
            Cornucopia.build(l, n);
            p.teleport(l.clone().add(0, 0, 24));
        }
        sender.sendMessage("Arena center saved" + (sub.equals("build") ? " and cornucopia built." : "."));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("customweapon"))
            return super.onTabComplete(sender, command, alias, args);
        if (!sender.hasPermission("hg.admin")) return List.of();
        List<String> choices;
        if (args.length == 1) choices = List.of("give");
        else if (args.length == 2 && args[0].equalsIgnoreCase("give"))
            choices = Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        else if (args.length == 3 && args[0].equalsIgnoreCase("give"))
            choices = List.of("all", "vampire", "thor", "ender_bow", "hermes");
        else return List.of();
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return choices.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }

    private void structures(CommandSender sender, String sub, int n, double size) {
        if (state != State.IDLE || vote.running()) { fail(sender, "Stop the game first."); return; }
        java.io.File backup = new java.io.File(getDataFolder(),
                n == 1 ? "structures-backup.txt" : "structures-backup-" + n + ".txt");
        try {
            if (sub.equals("destroy")) {
                if (!backup.exists()) { fail(sender, "There are no saved structures to destroy."); return; }
                Structures.destroy(backup);
                sender.sendMessage("Structures destroyed and the land restored.");
                return;
            }
            if (backup.exists()) { fail(sender, "Run /hg destroy " + n + " first."); return; }
            Location middle = getConfig().getLocation(key(n));
            if (middle == null) { fail(sender, "Use /hg build or /hg setspawn first."); return; }
            sender.sendMessage(Structures.build(middle, lobby.spawn(), size, backup));
        } catch (java.io.IOException ex) {
            getLogger().severe("Structures failed: " + ex);
            fail(sender, "Something went wrong, check the console.");
        }
    }

    private boolean fail(CommandSender s, String message) {
        s.sendMessage(Component.text(message, NamedTextColor.RED));
        return true;
    }

    private int arena(String[] args) {
        if (args.length < 2) return 1;
        return args[1].matches("[1-4]") ? Integer.parseInt(args[1]) : 0;
    }

    /** Arena 1 keeps the old config key, so an arena you already built still works. */
    private String key(int n) { return n == 1 ? "center" : "center" + n; }

    private void start(CommandSender sender, int n) {
        if (state != State.IDLE) { fail(sender, "A game is already running."); return; }
        center = getConfig().getLocation(key(n));
        if (center == null) { fail(sender, "Arena " + n + " isn't set. Use /hg build " + n + " first."); return; }
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        players.removeIf(p -> p.getGameMode() == GameMode.SPECTATOR || p.isDead());
        if (players.size() < 2 || players.size() > Cornucopia.PEDESTALS) {
            fail(sender, "Need 2 to " + Cornucopia.PEDESTALS + " players.");
            return;
        }
        while (teamSize > 1 && players.size() <= teamSize) teamSize--; // always at least two teams

        Collections.shuffle(players);
        teams.fill(players, teamSize);
        if (!anonymous.start(players)) {
            teams.teams.clear();
            fail(sender, "Anonymous mode failed. Check LibsDisguises and the server console.");
            return;
        }

        WorldBorder border = center.getWorld().getWorldBorder();
        oldBorderSize = border.getSize();
        oldBorderCenter = border.getCenter();
        oldBorderBuffer = border.getDamageBuffer();
        border.setDamageBuffer(0);
        if (!br) { // battle royale gets its border later, when PvP turns on
            border.setCenter(center);
            border.setSize(getConfig().getDouble("border-start"));
        }
        netherOpen = false;

        if (teamSize > 1)
            players.sort(Comparator.comparingInt(x -> teams.teams.indexOf(teams.of(x.getUniqueId()))));
        teams.refresh();
        alive.clear();
        filled.clear();
        craftedLegendaries.reset();
        deathmatch = false;
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            alive.add(p.getUniqueId());
            clean(p, GameMode.SURVIVAL);
            p.teleport(Cornucopia.pedestal(center, i * Cornucopia.PEDESTALS / players.size()));
        }
        state = State.COUNTDOWN;
        seconds = getConfig().getInt("countdown-seconds");
        timer = Bukkit.getScheduler().runTaskTimer(this, this::tick, 0L, 20L);
    }

    private void tick() {
        if (state == State.COUNTDOWN) {
            if (seconds > 0) {
                title(String.valueOf(seconds), "Get ready", NamedTextColor.YELLOW);
                sound(Sound.BLOCK_NOTE_BLOCK_PLING);
                seconds--;
                return;
            }
            state = State.RUNNING;
            seconds = 0;
            sound(Sound.ENTITY_ENDER_DRAGON_GROWL);
            extras.go(alivePlayers());
            if (br) {
                title("FIGHT!", "Grace period starts in " + brOpeningSeconds() + "s", NamedTextColor.RED);
                return;
            }
            title("GO!", "PvP is off for " + timed("grace-seconds") + "s", NamedTextColor.GREEN);
            center.getWorld().getWorldBorder().setSize(Math.max(getConfig().getDouble("border-end"), Cornucopia.PEDESTAL_RADIUS * 2 + 6),
                    timed("border-shrink-seconds"));
            return;
        }
        seconds++;
        int every = timed("supply-drop-seconds");
        if (every > 0 && seconds % every == 0) supplyDrop();
        int twistEvery = timed("twist-seconds");
        if (twistEvery > 0 && seconds % twistEvery == 0 && pvp()
                && seconds > (br ? brOpeningSeconds() : matchLength.scale(60))) twist();
        if (getConfig().getBoolean("compass") && pvp()) track();
        extras.tick(alivePlayers());
        if (br) royaleTick();
        else hungerTick();
    }

    private List<Player> alivePlayers() {
        return alive.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
    }

    private void hungerTick() {
        if (seconds == timed("grace-seconds")) say("Grace period over. PvP is ON!", NamedTextColor.RED);
        if (seconds == timed("refill-after-seconds")) refill();
        if (getConfig().getBoolean("deathmatch-enabled", true) && !deathmatch
                && seconds >= timed("border-shrink-seconds")) {
            deathmatch = true;
            int i = 0;
            for (UUID id : alive) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.teleport(Cornucopia.pedestal(center, i++ * Cornucopia.PEDESTALS / alive.size()));
            }
            title("DEATHMATCH", "Fight!", NamedTextColor.RED);
            sound(Sound.ENTITY_WITHER_SPAWN);
        }
    }

    private void royaleTick() {
        int pvpAt = brOpeningSeconds() + matchLength.scale(getConfig().getInt("br-grace-minutes") * 60);
        int closeAt = pvpAt + matchLength.scale(getConfig().getInt("br-nether-minutes") * 60);
        double size = getConfig().getDouble("br-border-size");
        if (seconds == brOpeningSeconds()) title("Grace period", "PvP is off", NamedTextColor.GREEN);
        if (seconds == pvpAt - 60)
            say("PvP, the nether and the border in 1 minute! Get within " + (int) (size / 2)
                    + " blocks of X " + center.getBlockX() + ", Z " + center.getBlockZ(), NamedTextColor.YELLOW);
        if (seconds == pvpAt) {
            WorldBorder border = center.getWorld().getWorldBorder();
            border.setCenter(center);
            border.setSize(size);
            for (UUID id : alive) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && p.getWorld().equals(center.getWorld()) && !border.isInside(p.getLocation()))
                    p.teleport(surfaceNearCenter(size / 2 - 20));
            }
            netherOpen = true;
            openPortal();
            refill();
            title("PvP ON", "The nether is open!", NamedTextColor.RED);
            sound(Sound.ENTITY_WITHER_SPAWN);
        }
        if (seconds == closeAt - 60) say("The nether closes in 1 minute!", NamedTextColor.YELLOW);
        if (seconds == closeAt) {
            netherOpen = false;
            for (UUID id : alive) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && !p.getWorld().equals(center.getWorld())) p.teleport(surfaceNearCenter(100));
            }
            center.getWorld().getWorldBorder().setSize(getConfig().getDouble("br-border-end"),
                    timed("br-shrink-seconds"));
            title("Nether closed", "The border is closing in!", NamedTextColor.RED);
            sound(Sound.ENTITY_WITHER_SPAWN);
        }
    }

    private void refill() {
        filled.clear();
        say("The chests have been refilled!", NamedTextColor.GOLD);
        sound(Sound.BLOCK_CHEST_OPEN);
    }

    private Location surfaceNearCenter(double radius) {
        double angle = random.nextDouble() * Math.PI * 2, d = 40 + random.nextDouble() * Math.max(1, radius - 40);
        int x = center.getBlockX() + (int) (Math.cos(angle) * d), z = center.getBlockZ() + (int) (Math.sin(angle) * d);
        return new Location(center.getWorld(), x + 0.5, center.getWorld().getHighestBlockYAt(x, z) + 1, z + 0.5);
    }

    /** A lit portal east of the cornucopia, just outside the protected ring. */
    private void openPortal() {
        World world = center.getWorld();
        int x = center.getBlockX() + 45, z = center.getBlockZ();
        int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        for (int dx = -1; dx <= 2; dx++)
            for (int dy = 0; dy <= 4; dy++) {
                org.bukkit.block.Block b = world.getBlockAt(x + dx, y + dy, z);
                map.save(b);
                boolean frame = dx == -1 || dx == 2 || dy == 0 || dy == 4;
                if (frame) b.setType(Material.OBSIDIAN, false);
                else b.setBlockData(Bukkit.createBlockData("minecraft:nether_portal[axis=x]"), false);
            }
        say("A nether portal opened at X " + x + ", Y " + (y + 1) + ", Z " + z, NamedTextColor.LIGHT_PURPLE);
    }

    /** Points each player's compass at the closest enemy. */
    private void track() {
        for (UUID id : alive) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            if (!p.getInventory().contains(Material.COMPASS)) p.getInventory().addItem(new ItemStack(Material.COMPASS));
            alive.stream().map(Bukkit::getPlayer)
                    .filter(o -> o != null && o != p && o.getWorld().equals(p.getWorld())
                            && !teams.same(id, o.getUniqueId()))
                    .min(Comparator.comparingDouble(o -> o.getLocation().distanceSquared(p.getLocation())))
                    .ifPresent(o -> p.setCompassTarget(o.getLocation()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        if (state == State.IDLE || !alive.contains(e.getPlayer().getUniqueId())) return;
        boolean returning = e.getFrom().getWorld().getEnvironment() == World.Environment.NETHER;
        boolean toNether = e.getCause() == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL;
        if (!returning && !(toNether && netherOpen)) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar(Component.text("The portal is closed.", NamedTextColor.RED));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onRegen(org.bukkit.event.entity.EntityRegainHealthEvent e) {
        var why = e.getRegainReason();
        if (state == State.RUNNING && !getConfig().getBoolean("natural-regen")
                && e.getEntity() instanceof Player
                && (why == org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.SATIATED
                || why == org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.REGEN)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (state == State.RUNNING && !getConfig().getBoolean("fall-damage") && e.getEntity() instanceof Player
                && e.getCause() == EntityDamageEvent.DamageCause.FALL) e.setCancelled(true);
    }

    private void eliminate(Player p) {
        if (!alive.remove(p.getUniqueId())) return;
        sound(Sound.ENTITY_GENERIC_EXPLODE);
        say(anonymous.name(p) + " has fallen. " + alive.size() + " left.", NamedTextColor.GRAY);
        boolean oneTeamLeft = teamSize > 1 && !alive.isEmpty()
                && alive.stream().allMatch(id -> teams.same(id, alive.iterator().next()));
        if (alive.size() > 1 && !oneTeamLeft) return;
        state = State.ENDING;
        timer.cancel();
        Player winner = alive.isEmpty() ? null : Bukkit.getPlayer(alive.iterator().next());
        if (winner != null) {
            String name = teamSize > 1 ? "Team " + (teams.teams.indexOf(teams.of(winner.getUniqueId())) + 1) : winner.getName();
            title(name, br ? "wins the Battle Royale!" : "wins the Hunger Games!", NamedTextColor.GOLD);
            extras.win(winner);
            leaderboard.addWins(teamSize > 1 ? teams.of(winner.getUniqueId()) : List.of(winner.getUniqueId()));
        }
        sound(Sound.UI_TOAST_CHALLENGE_COMPLETE);
        timer = Bukkit.getScheduler().runTaskLater(this, this::reset, 200L);
    }

    private void reset() {
        if (timer != null) timer.cancel();
        anonymous.clear();
        for (Player a : Bukkit.getOnlinePlayers())
            for (Player b : Bukkit.getOnlinePlayers())
                if (a != b && teams.same(a.getUniqueId(), b.getUniqueId()))
                    try { Glow.send(a, b, false); } catch (ReflectiveOperationException ignored) {}
        state = State.IDLE;
        alive.clear();
        craftedLegendaries.reset();
        netherOpen = false;
        guard.clear();
        map.restore(center.getWorld());
        WorldBorder border = center.getWorld().getWorldBorder();
        border.setCenter(oldBorderCenter);
        border.setSize(oldBorderSize);
        border.setDamageBuffer(oldBorderBuffer);
        teams.teams.clear();
        teams.refresh();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead()) { needsReset.add(p.getUniqueId()); continue; }
            sendHome(p);
        }
    }

    private void sendHome(Player p) {
        Location waiting = lobby.spawn();
        clean(p, waiting != null ? GameMode.ADVENTURE : GameMode.SURVIVAL);
        p.teleport(waiting != null ? waiting : center.clone().add(0, 0, 24));
        needsReset.remove(p.getUniqueId());
    }

    private void clean(Player p, GameMode mode) {
        p.closeInventory();
        p.getInventory().clear();
        p.setGameMode(mode);
        extras.clear(p);
        p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setFireTicks(0);
        p.setLevel(0);
        p.setExp(0);
        p.clearActivePotionEffects();
    }

    // ---- events ----

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (state != State.COUNTDOWN || !alive.contains(e.getPlayer().getUniqueId())) return;
        Location from = e.getFrom(), to = e.getTo();
        if (from.getX() != to.getX() || from.getZ() != to.getZ()) {
            Location held = from.clone();
            held.setYaw(to.getYaw());
            held.setPitch(to.getPitch());
            e.setTo(held);
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        if (state == State.COUNTDOWN || state == State.ENDING) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(org.bukkit.event.block.BlockBreakEvent e) {
        if (state == State.COUNTDOWN) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(org.bukkit.event.block.BlockPlaceEvent e) {
        if (state == State.COUNTDOWN) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFriendlyFire(EntityDamageByEntityEvent e) {
        if (!getConfig().getBoolean("friendly-fire", false) && teamSize > 1 && state == State.RUNNING && e.getEntity() instanceof Player victim
                && e.getDamageSource().getCausingEntity() instanceof Player attacker
                && attacker != victim && teams.same(victim.getUniqueId(), attacker.getUniqueId())) e.setCancelled(true);
    }

    /** Hurts anyone touching the border, not only players who are already past it. */
    private void borderDamage() {
        if (state != State.RUNNING) return;
        WorldBorder border = center.getWorld().getWorldBorder();
        double half = border.getSize() / 2;
        Location middle = border.getCenter();
        for (UUID id : alive) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.getWorld().equals(center.getWorld())) continue;
            Location l = p.getLocation();
            // a player is 0.6 wide, so 0.35 from the edge means they're against it
            if (Math.max(Math.abs(l.getX() - middle.getX()), Math.abs(l.getZ() - middle.getZ())) >= half - 0.35)
                p.damage(Math.max(0, getConfig().getDouble("border-contact-damage", 2)));
        }
    }

    private void glow() {
        if (teamSize < 2 || state == State.IDLE) return;
        for (UUID id : alive) {
            Player viewer = Bukkit.getPlayer(id);
            Set<UUID> team = teams.of(id);
            if (viewer == null || team == null) continue;
            for (UUID mateId : team) {
                Player mate = Bukkit.getPlayer(mateId);
                if (mateId.equals(id) || mate == null || !alive.contains(mateId) || !viewer.canSee(mate)) continue;
                try {
                    Glow.send(viewer, mate, true);
                } catch (ReflectiveOperationException ex) {
                    if (!glowWarned) getLogger().warning("Glow failed: " + ex);
                    glowWarned = true;
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onOreDrop(org.bukkit.event.block.BlockDropItemEvent e) {
        String type = e.getBlockState().getType().name();
        if (state != State.RUNNING || !type.endsWith("_ORE")) return;
        int times = getConfig().getInt("ore-multiplier");
        for (org.bukkit.entity.Item drop : e.getItems()) {
            ItemStack stack = drop.getItemStack();
            if (stack.getType().name().endsWith("_ORE")) continue;
            stack.setAmount(Math.min(stack.getMaxStackSize(), stack.getAmount() * times));
            drop.setItemStack(stack);
        }
    }

    @EventHandler
    public void onPvp(EntityDamageByEntityEvent e) {
        if (state == State.RUNNING && !pvp()
                && e.getEntity() instanceof Player victim
                && e.getDamageSource().getCausingEntity() instanceof Player attacker
                && attacker != victim) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (state != State.RUNNING) return;
        if (anonymous.enabled() && alive.contains(e.getEntity().getUniqueId())) e.deathMessage(null);
        Player killer = e.getEntity().getKiller();
        if (alive.contains(e.getEntity().getUniqueId()) && killer != null && killer != e.getEntity()
                && alive.contains(killer.getUniqueId())
                && !teams.same(killer.getUniqueId(), e.getEntity().getUniqueId()))
            leaderboard.addKill(killer);
        if (killer != null && killer != e.getEntity() && getConfig().getBoolean("kill-reward"))
            killer.getInventory().addItem(new ItemStack(Material.GOLDEN_APPLE));
        if (alive.contains(e.getEntity().getUniqueId())) extras.death(e);
        eliminate(e.getEntity());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        if (state == State.IDLE && lobby.spawn() != null) {
            e.setRespawnLocation(lobby.spawn());
            Bukkit.getScheduler().runTask(this, () -> sendHome(p));
            return;
        }
        if (center == null) return;
        if (state != State.IDLE) {
            e.setRespawnLocation(center.clone().add(0, 15, 0));
            Bukkit.getScheduler().runTask(this, () -> {
                if (state != State.IDLE) p.setGameMode(GameMode.SPECTATOR);
                else sendHome(p);
            });
        } else if (needsReset.contains(p.getUniqueId())) {
            Bukkit.getScheduler().runTask(this, () -> sendHome(p));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (anonymous.enabled() && alive.contains(p.getUniqueId())) e.quitMessage(null);
        if (!alive.contains(p.getUniqueId())) return;
        for (ItemStack item : p.getInventory().getContents())
            if (item != null) p.getWorld().dropItemNaturally(p.getLocation(), item);
        p.getInventory().clear();
        needsReset.add(p.getUniqueId());
        eliminate(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onChat(io.papermc.paper.event.player.AsyncChatEvent e) {
        Player player = e.getPlayer();
        String alias = anonymous.name(player);
        if (!alias.equals(player.getName()))
            e.renderer((source, sourceDisplayName, message, viewer) ->
                    Component.text("<" + (viewer instanceof Player observer ? anonymous.nameFor(source, observer) : source.getName())
                            + "> ").append(message));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        teams.refresh();
        p.discoverRecipe(SmeltersPickaxe.key(this));
        for (Legendary l : Legendary.values()) p.discoverRecipe(l.key(this));
        if (state != State.IDLE) p.setGameMode(GameMode.SPECTATOR);
        else if (lobby.spawn() != null || (needsReset.contains(p.getUniqueId()) && center != null)) sendHome(p);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (state == State.COUNTDOWN && alive.contains(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        if (state != State.RUNNING || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!alive.contains(e.getPlayer().getUniqueId()) || e.getClickedBlock() == null) return;
        if (e.getClickedBlock().getState(false) instanceof Container box
                && (box.getType() == Material.CHEST || box.getType() == Material.BARREL)
                && filled.add(box.getLocation())) {
            fill(box.getInventory(), box.getWorld().equals(center.getWorld()) && box.getLocation().distance(center) <= 24);
        }
    }

    private void twist() {
        List<Twist> on = Arrays.stream(Twist.values()).filter(t -> getConfig().getBoolean(t.key)).toList();
        List<Player> players = alive.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
        if (on.isEmpty() || players.isEmpty()) return;
        Twist t = on.get(random.nextInt(on.size()));
        title(t.title, t.description, NamedTextColor.LIGHT_PURPLE);
        sound(Sound.ENTITY_EVOKER_PREPARE_SUMMON);
        t.apply(players);
    }

    // ---- supply drops ----

    private void supplyDrop() {
        World world = center.getWorld();
        double half = Math.max(5, Math.min(br ? 300 : 80, world.getWorldBorder().getSize() / 2 - 3));
        int x = center.getBlockX() + (int) ((random.nextDouble() * 2 - 1) * half);
        int z = center.getBlockZ() + (int) ((random.nextDouble() * 2 - 1) * half);
        int y = world.getHighestBlockYAt(x, z) + 1;
        say("Supply drop incoming at X " + x + ", Y " + y + ", Z " + z + "!", NamedTextColor.AQUA);
        sound(Sound.BLOCK_BEACON_ACTIVATE);

        org.bukkit.entity.BlockDisplay crate = world.spawn(new Location(world, x, y + 40, z),
                org.bukkit.entity.BlockDisplay.class, d -> {
                    d.setBlock(Material.CHEST.createBlockData());
                    d.setPersistent(false);
                    d.setGlowing(true);
                    d.setTeleportDuration(2);
                });
        Bukkit.getScheduler().runTaskTimer(this, task -> {
            if (state != State.RUNNING || !crate.isValid()) {
                crate.remove();
                task.cancel();
                return;
            }
            Location next = crate.getLocation().subtract(0, 0.4, 0);
            if (next.getY() > y) {
                crate.teleport(next);
                world.spawnParticle(Particle.CLOUD, next.clone().add(0.5, 1.5, 0.5), 3, 0.2, 0.1, 0.2, 0);
                return;
            }
            crate.remove();
            task.cancel();
            land(world.getBlockAt(x, world.getHighestBlockYAt(x, z) + 1, z));
        }, 0L, 2L);
    }

    private void land(org.bukkit.block.Block block) {
        map.save(block);
        block.setType(Material.CHEST);
        org.bukkit.block.Chest chest = (org.bukkit.block.Chest) block.getState(false);
        String[] equipment = {"DIAMOND_SWORD:1", "DIAMOND_CHESTPLATE:1", "DIAMOND_HELMET:1",
                "DIAMOND_LEGGINGS:1", "DIAMOND_BOOTS:1"};
        String[] loot = {"BOW:1", "ARROW:24", "GOLDEN_APPLE:3", "GOLDEN_APPLE:2",
                "EXPERIENCE_BOTTLE:16", "LAPIS_LAZULI:16", "ENDER_PEARL:2", "COOKED_BEEF:8"};
        for (int i = 0; i < 7; i++) {
            if (i < 2) {
                String[] entry = equipment[random.nextInt(equipment.length)].split(":");
                chest.getBlockInventory().addItem(gearItem(entry[0], 1));
                continue;
            }
            String[] entry = loot[random.nextInt(loot.length)].split(":");
            chest.getBlockInventory().addItem(gearItem(entry[0], Integer.parseInt(entry[1])));
        }
        filled.add(block.getLocation()); // so opening it doesn't replace the loot
        block.getWorld().spawn(block.getLocation().add(0.5, 3, 0.5), org.bukkit.entity.Firework.class);
        sound(Sound.ENTITY_FIREWORK_ROCKET_LAUNCH);
        say("The supply drop has landed!", NamedTextColor.AQUA);
    }

    // ---- loot ----

    private static final String[] COMMON = {"BREAD:2", "APPLE:2", "COOKED_CHICKEN:2", "WOODEN_SWORD:1",
            "STONE_SWORD:1", "STONE_AXE:1", "ARROW:4", "STICK:3", "COAL:2", "LEATHER_HELMET:1",
            "LEATHER_CHESTPLATE:1", "LEATHER_BOOTS:1", "STRING:2", "FEATHER:2", "SNOWBALL:4"};
    private static final String[] UNCOMMON = {"BOW:1", "CROSSBOW:1", "SHIELD:1", "IRON_SWORD:1", "IRON_AXE:1",
            "CHAINMAIL_CHESTPLATE:1", "IRON_HELMET:1", "IRON_BOOTS:1", "RAW_IRON:2", "COOKED_BEEF:3",
            "WATER_BUCKET:1", "FISHING_ROD:1", "COBWEB:2", "CRAFTING_TABLE:1",
            "LAPIS_LAZULI:8", "LAPIS_LAZULI:12", "BOOK:1", "EXPERIENCE_BOTTLE:8",
            "EXPERIENCE_BOTTLE:12", "GOLDEN_APPLE:1", "GOLDEN_APPLE:2"};
    private static final String[] RARE = {"DIAMOND:2", "IRON_CHESTPLATE:1", "IRON_LEGGINGS:1", "DIAMOND_SWORD:1",
            "DIAMOND_HELMET:1", "GOLDEN_APPLE:1", "ENDER_PEARL:1", "REDSTONE_BLOCK:1", "IRON_BLOCK:1",
            "FLINT_AND_STEEL:1", "OBSIDIAN:5", "DIAMOND:2", "BOOK:2", "LAPIS_LAZULI:16",
            "EXPERIENCE_BOTTLE:16", "GOLDEN_APPLE:2", "GOLDEN_APPLE:3"};

    private ItemStack gearItem(String name, int amount) {
        Material type = Material.valueOf(Gear.tier(name, gear));
        ItemStack item = new ItemStack(type, amount);
        if (gear == 2 && type.name().matches("DIAMOND_(HELMET|CHESTPLATE|LEGGINGS|BOOTS)"))
            item.addEnchantment(Enchantment.PROTECTION, 1 + random.nextInt(2));
        return item;
    }

    /** Mostly basic supplies, some good gear and the odd rare find. The cornucopia is a bit richer. */
    private void fill(Inventory inv, boolean good) {
        inv.clear();
        int rolls = Math.max(1, getConfig().getInt("loot-rolls", 3)) + random.nextInt(3);
        for (int i = 0; i < rolls; i++) {
            int roll = random.nextInt(100);
            String[] table = roll < (good ? 50 : 55) ? COMMON : roll < (good ? 86 : 88) ? UNCOMMON : RARE;
            String[] entry = table[random.nextInt(table.length)].split(":");
            if (!shields && entry[0].equals("SHIELD")) continue;
            int slot;
            do { slot = random.nextInt(inv.getSize()); } while (inv.getItem(slot) != null);
            inv.setItem(slot, gearItem(entry[0], Integer.parseInt(entry[1])));
        }
    }

    // ---- messages ----

    private void say(String message, NamedTextColor color) {
        Bukkit.broadcast(Component.text(message, color));
    }

    private void title(String big, String small, NamedTextColor color) {
        Title t = Title.title(Component.text(big, color), Component.text(small, NamedTextColor.WHITE));
        Bukkit.getOnlinePlayers().forEach(p -> p.showTitle(t));
    }

    private void sound(Sound s) {
        Bukkit.getOnlinePlayers().forEach(p -> p.playSound(p.getLocation(), s, 1f, 1f));
    }
}
