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
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

public final class HungerGames extends JavaPlugin implements Listener {
    private enum State { IDLE, COUNTDOWN, RUNNING, ENDING }

    private State state = State.IDLE;
    private final Set<UUID> alive = new HashSet<>();
    private final Set<UUID> needsReset = new HashSet<>();
    private final Set<Location> filled = new HashSet<>();
    private final Random random = new Random();
    private BukkitTask timer;
    private Location center;
    private int seconds;
    private boolean deathmatch;
    private double oldBorderSize;
    private Location oldBorderCenter;

    private final MapReset map = new MapReset(() -> state != State.IDLE);
    private final Teams teams = new Teams(this::duos, () -> state == State.IDLE);
    private boolean glowWarned;
    private final Menus menus = new Menus(this, () -> state == State.IDLE);

    private final Lobby lobby = new Lobby(this);
    private ArenaGuard guard;
    private final Vote vote = new Vote(this);
    private boolean shields = true;
    private int gear = 1; // 0 basic, 1 normal, 2 OP

    private void openVote(CommandSender sender, int fixedMap) {
        if (state != State.IDLE || vote.running()) { fail(sender, "A game or vote is already running."); return; }
        Set<Integer> maps = new TreeSet<>();
        for (int n = 1; n <= 3; n++) if (getConfig().getLocation(key(n)) != null) maps.add(n);
        if (maps.isEmpty() || (fixedMap != 0 && !maps.contains(fixedMap))) {
            fail(sender, "That arena isn't set. Use /hg build first.");
            return;
        }
        long ready = Bukkit.getOnlinePlayers().stream().filter(p -> p.getGameMode() != GameMode.SPECTATOR).count();
        if (ready < (duos() ? 3 : 2) || ready > Cornucopia.PEDESTALS) { fail(sender, "Wrong number of players."); return; }
        vote.open(fixedMap, maps, result -> {
            shields = result.shields();
            gear = result.gear();
            start(sender, result.arena());
        });
    }

    /** Moves an item up or down to match the voted gear level. */
    private Material tier(String name) {
        String n = name;
        if (gear == 0) n = name.replaceFirst("^DIAMOND_(SWORD|AXE)", "STONE_$1").replaceFirst("^IRON_(SWORD|AXE)", "WOODEN_$1")
                .replaceFirst("^DIAMOND_", "CHAINMAIL_").replaceFirst("^IRON_(HELMET|CHESTPLATE|LEGGINGS|BOOTS)", "LEATHER_$1");
        if (gear == 2) n = name.replaceFirst("^IRON_", "DIAMOND_")
                .replaceFirst("^(WOODEN|STONE|LEATHER|CHAINMAIL)_", "IRON_");
        return Material.valueOf(n);
    }

    @EventHandler
    public void onCraftShield(org.bukkit.event.inventory.PrepareItemCraftEvent e) {
        if (state != State.IDLE && !shields && e.getInventory().getResult() != null
                && e.getInventory().getResult().getType() == Material.SHIELD) e.getInventory().setResult(null);
    }

    void setDuos(boolean value) {
        getConfig().set("duos", value);
        saveConfig();
        teams.teams.clear();
        teams.refresh();
        say("Mode set to " + (value ? "duos" : "solo") + ".", NamedTextColor.AQUA);
    }

    private boolean duos() { return getConfig().getBoolean("duos"); }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(map, this);
        getServer().getPluginManager().registerEvents(lobby, this);
        guard = new ArenaGuard(this);
        getServer().getPluginManager().registerEvents(guard, this);
        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(new SmeltersPickaxe(this), this);
        Bukkit.addRecipe(SmeltersPickaxe.recipe(this));
        getCommand("team").setExecutor(teams);
        getCommand("vote").setExecutor(vote);
        getServer().getPluginManager().registerEvents(vote, this);
        Bukkit.getScheduler().runTaskTimer(this, this::glow, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (state != State.IDLE) reset();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("recipe")) {
            if (sender instanceof Player p) menus.openRecipe(p);
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase();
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
            if (args.length < 2 || !(args[1].equalsIgnoreCase("solo") || args[1].equalsIgnoreCase("duos"))) return false;
            setDuos(args[1].equalsIgnoreCase("duos"));
            return true;
        }
        if (sub.equals("start")) {
            int n = arena(args);
            if (n == 0) return fail(sender, "Pick arena 1, 2 or 3.");
            openVote(sender, args.length < 2 ? 0 : n);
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
            if (state != State.IDLE) return fail(sender, "Stop the game first.");
            int n = arena(args);
            if (n == 0) return fail(sender, "Pick arena 1, 2 or 3.");
            java.io.File backup = new java.io.File(getDataFolder(),
                    n == 1 ? "structures-backup.txt" : "structures-backup-" + n + ".txt");
            try {
                if (sub.equals("destroy")) {
                    if (!backup.exists()) return fail(sender, "There are no saved structures to destroy.");
                    Structures.destroy(backup);
                    sender.sendMessage("Structures destroyed and the land restored.");
                    return true;
                }
                if (backup.exists()) return fail(sender, "Run /hg destroy first.");
                Location middle = getConfig().getLocation(key(n));
                if (middle == null) return fail(sender, "Use /hg build or /hg setspawn first.");
                sender.sendMessage(Structures.build(middle, lobby.spawn(),
                        getConfig().getDouble("border-start"), backup));
            } catch (java.io.IOException ex) {
                getLogger().severe("Structures failed: " + ex);
                return fail(sender, "Something went wrong, check the console.");
            }
            return true;
        }
        if (!(sub.equals("build") || sub.equals("setspawn"))) return false;
        if (!(sender instanceof Player p)) return fail(sender, "Run this in game.");
        if (state != State.IDLE) return fail(sender, "Stop the game first.");
        Location l = p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5);
        int n = arena(args);
        if (n == 0) return fail(sender, "Pick arena 1, 2 or 3.");
        for (int other = 1; other <= 3; other++) {
            Location o = getConfig().getLocation(key(other));
            if (other != n && o != null && o.getWorld().equals(l.getWorld()) && o.distance(l) < 350)
                return fail(sender, "Too close to arena " + other + ". Move at least 350 blocks away.");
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

    private boolean fail(CommandSender s, String message) {
        s.sendMessage(Component.text(message, NamedTextColor.RED));
        return true;
    }

    private int arena(String[] args) {
        if (args.length < 2) return 1;
        return args[1].matches("[1-3]") ? Integer.parseInt(args[1]) : 0;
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

        if (duos() && players.size() < 3) { fail(sender, "Duos needs at least 3 players."); return; }

        WorldBorder border = center.getWorld().getWorldBorder();
        oldBorderSize = border.getSize();
        oldBorderCenter = border.getCenter();
        border.setCenter(center);
        border.setSize(getConfig().getDouble("border-start"));

        Collections.shuffle(players);
        if (duos()) {
            teams.fill(players);
            players.sort(Comparator.comparingInt(x -> teams.teams.indexOf(teams.of(x.getUniqueId()))));
        }
        teams.refresh();
        alive.clear();
        filled.clear();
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
            title("GO!", "PvP is off for " + getConfig().getInt("grace-seconds") + "s", NamedTextColor.GREEN);
            sound(Sound.ENTITY_ENDER_DRAGON_GROWL);
            center.getWorld().getWorldBorder().setSize(Math.max(getConfig().getDouble("border-end"), Cornucopia.PEDESTAL_RADIUS * 2 + 6),
                    getConfig().getLong("border-shrink-seconds"));
            return;
        }
        seconds++;
        int every = getConfig().getInt("supply-drop-seconds");
        if (every > 0 && seconds % every == 0) supplyDrop();
        int twistEvery = getConfig().getInt("twist-seconds");
        if (twistEvery > 0 && seconds % twistEvery == 0 && seconds > getConfig().getInt("grace-seconds")) twist();
        if (seconds == getConfig().getInt("grace-seconds")) say("Grace period over. PvP is ON!", NamedTextColor.RED);
        if (seconds == getConfig().getInt("refill-after-seconds")) {
            filled.clear();
            say("The chests have been refilled!", NamedTextColor.GOLD);
            sound(Sound.BLOCK_CHEST_OPEN);
        }
        if (!deathmatch && seconds >= getConfig().getInt("border-shrink-seconds")) {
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

    private void eliminate(Player p) {
        if (!alive.remove(p.getUniqueId())) return;
        sound(Sound.ENTITY_GENERIC_EXPLODE);
        say(p.getName() + " has fallen. " + alive.size() + " left.", NamedTextColor.GRAY);
        boolean oneTeamLeft = duos() && !alive.isEmpty()
                && alive.stream().allMatch(id -> teams.same(id, alive.iterator().next()));
        if (alive.size() > 1 && !oneTeamLeft) return;
        state = State.ENDING;
        timer.cancel();
        Player winner = alive.isEmpty() ? null : Bukkit.getPlayer(alive.iterator().next());
        if (winner != null) {
            String name = duos() ? "Team " + (teams.teams.indexOf(teams.of(winner.getUniqueId())) + 1) : winner.getName();
            title(name, "wins the Hunger Games!", NamedTextColor.GOLD);
        }
        sound(Sound.UI_TOAST_CHALLENGE_COMPLETE);
        timer = Bukkit.getScheduler().runTaskLater(this, this::reset, 200L);
    }

    private void reset() {
        if (timer != null) timer.cancel();
        for (Player a : Bukkit.getOnlinePlayers())
            for (Player b : Bukkit.getOnlinePlayers())
                if (a != b && teams.same(a.getUniqueId(), b.getUniqueId()))
                    try { Glow.send(a, b, false); } catch (ReflectiveOperationException ignored) {}
        state = State.IDLE;
        alive.clear();
        guard.clear();
        map.restore(center.getWorld());
        WorldBorder border = center.getWorld().getWorldBorder();
        border.setCenter(oldBorderCenter);
        border.setSize(oldBorderSize);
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
        if (duos() && state == State.RUNNING && e.getEntity() instanceof Player victim
                && e.getDamageSource().getCausingEntity() instanceof Player attacker
                && attacker != victim && teams.same(victim.getUniqueId(), attacker.getUniqueId())) e.setCancelled(true);
    }

    private void glow() {
        if (!duos() || state == State.IDLE) return;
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
        if (state == State.RUNNING && seconds < getConfig().getInt("grace-seconds")
                && e.getEntity() instanceof Player victim
                && e.getDamageSource().getCausingEntity() instanceof Player attacker
                && attacker != victim) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (state == State.RUNNING) eliminate(e.getEntity());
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
        if (!alive.contains(p.getUniqueId())) return;
        for (ItemStack item : p.getInventory().getContents())
            if (item != null) p.getWorld().dropItemNaturally(p.getLocation(), item);
        p.getInventory().clear();
        needsReset.add(p.getUniqueId());
        eliminate(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        teams.refresh();
        p.discoverRecipe(SmeltersPickaxe.key(this));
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
            fill(box.getInventory(), box.getLocation().distance(center) <= 24);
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
        double half = Math.max(5, Math.min(80, world.getWorldBorder().getSize() / 2 - 3));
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
        String[] loot = {"DIAMOND_SWORD:1", "DIAMOND_CHESTPLATE:1", "DIAMOND_HELMET:1", "BOW:1", "ARROW:16",
                "GOLDEN_APPLE:2", "ENDER_PEARL:2", "COOKED_BEEF:8"};
        for (int i = 0; i < 5; i++) {
            String[] entry = loot[random.nextInt(loot.length)].split(":");
            chest.getBlockInventory().addItem(new ItemStack(tier(entry[0]), Integer.parseInt(entry[1])));
        }
        filled.add(block.getLocation()); // so opening it doesn't replace the loot
        block.getWorld().spawn(block.getLocation().add(0.5, 3, 0.5), org.bukkit.entity.Firework.class);
        sound(Sound.ENTITY_FIREWORK_ROCKET_LAUNCH);
        say("The supply drop has landed!", NamedTextColor.AQUA);
    }

    // ---- loot ----

    private void fill(Inventory inv, boolean good) {
        String[] table = good
                ? new String[]{"IRON_SWORD:1", "DIAMOND_SWORD:1", "IRON_AXE:1", "BOW:1", "CROSSBOW:1", "ARROW:8",
                        "IRON_HELMET:1", "IRON_CHESTPLATE:1", "IRON_LEGGINGS:1", "IRON_BOOTS:1", "SHIELD:1",
                        "GOLDEN_APPLE:1", "COOKED_BEEF:6", "ENDER_PEARL:1", "WATER_BUCKET:1"}
                : new String[]{"IRON_SWORD:1", "DIAMOND_SWORD:1", "IRON_AXE:1", "BOW:1", "CROSSBOW:1", "ARROW:12",
                        "IRON_CHESTPLATE:1", "IRON_LEGGINGS:1", "DIAMOND_HELMET:1", "DIAMOND_BOOTS:1", "SHIELD:1",
                        "GOLDEN_APPLE:2", "ENDER_PEARL:2", "COOKED_BEEF:8", "WATER_BUCKET:1",
                                                "COBWEB:4",
                        "COAL:3", "RAW_IRON:2", "STICK:2", "CRAFTING_TABLE:1"};
        if (!shields) table = Arrays.stream(table).filter(x -> !x.startsWith("SHIELD")).toArray(String[]::new);
        inv.clear();
        int rolls = (good ? 3 : 5) + random.nextInt(3);
        for (int i = 0; i < rolls; i++) {
            String[] entry = table[random.nextInt(table.length)].split(":");
            inv.setItem(random.nextInt(inv.getSize()),
                    new ItemStack(tier(entry[0]), Integer.parseInt(entry[1])));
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
