package dev.capturepoints;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

final class CaptureManager {
    private static final long TICK_PERIOD = 10L;                 // 0.5 seconds
    private static final double DT = TICK_PERIOD / 20.0;
    private static final double CONTEST_THRESHOLD = 0.99;

    private final CapturePointsPlugin plugin;
    private final Map<Integer, CapturePoint> points = new TreeMap<>();
    private final Map<UUID, TeamColor> teams = new HashMap<>();
    private final Map<TeamColor, Integer> captures = new EnumMap<>(TeamColor.class);
    private final File pointsFile;
    private final File teamsFile;

    private BukkitTask task;
    private boolean running;
    private int capturedCount;

    CaptureManager(CapturePointsPlugin plugin) {
        this.plugin = plugin;
        this.pointsFile = new File(plugin.getDataFolder(), "points.yml");
        this.teamsFile = new File(plugin.getDataFolder(), "teams.yml");
    }

    // ------------------------------------------------------------ settings

    private double controlSeconds() { return Math.max(1, plugin.getConfig().getDouble("control-seconds", 30)); }
    private double captureSeconds() { return Math.max(1, plugin.getConfig().getDouble("capture-seconds", 30)); }
    private int simultaneous() { return Math.max(1, plugin.getConfig().getInt("simultaneous-points", 3)); }
    int maxPoints() { return Math.max(1, plugin.getConfig().getInt("max-points", 9)); }
    double defaultRadius() { return plugin.getConfig().getDouble("default-radius", 8); }

    boolean isRunning() { return running; }
    TeamColor getTeam(Player p) { return teams.get(p.getUniqueId()); }

    // ------------------------------------------------------------ load/save

    void load() {
        plugin.getDataFolder().mkdirs();

        if (pointsFile.exists()) {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(pointsFile);
            ConfigurationSection sec = yml.getConfigurationSection("points");
            if (sec != null) {
                for (String key : sec.getKeys(false)) {
                    try {
                        int id = Integer.parseInt(key);
                        ConfigurationSection s = sec.getConfigurationSection(key);
                        if (s == null) continue;
                        points.put(id, new CapturePoint(id, s.getString("world", "world"),
                                s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                                s.getDouble("radius", defaultRadius())));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        if (teamsFile.exists()) {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(teamsFile);
            for (String key : yml.getKeys(false)) {
                try {
                    TeamColor c = TeamColor.parse(yml.getString(key, ""));
                    if (c != null) teams.put(UUID.fromString(key), c);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        setupScoreboardTeams();
        for (Player p : Bukkit.getOnlinePlayers()) applyScoreboard(p);
    }

    private void savePoints() {
        YamlConfiguration yml = new YamlConfiguration();
        for (CapturePoint p : points.values()) {
            String base = "points." + p.id;
            yml.set(base + ".world", p.worldName);
            yml.set(base + ".x", p.x);
            yml.set(base + ".y", p.y);
            yml.set(base + ".z", p.z);
            yml.set(base + ".radius", p.radius);
        }
        try {
            yml.save(pointsFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save points.yml: " + e.getMessage());
        }
    }

    private void saveTeams() {
        YamlConfiguration yml = new YamlConfiguration();
        teams.forEach((uuid, color) -> yml.set(uuid.toString(), color.name()));
        try {
            yml.save(teamsFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save teams.yml: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------ teams

    private void setupScoreboardTeams() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        boolean ff = plugin.getConfig().getBoolean("friendly-fire", false);
        for (TeamColor c : TeamColor.values()) {
            Team t = sb.getTeam("cp_" + c.id());
            if (t == null) t = sb.registerNewTeam("cp_" + c.id());
            t.color(c.text);
            t.setAllowFriendlyFire(ff);
            t.setCanSeeFriendlyInvisibles(true);
        }
    }

    void applyScoreboard(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        for (TeamColor c : TeamColor.values()) {
            Team t = sb.getTeam("cp_" + c.id());
            if (t != null) t.removeEntry(p.getName());
        }
        TeamColor mine = teams.get(p.getUniqueId());
        if (mine != null) {
            Team t = sb.getTeam("cp_" + mine.id());
            if (t != null) t.addEntry(p.getName());
        }
    }

    void setTeam(Player p, TeamColor c) {
        teams.put(p.getUniqueId(), c);
        applyScoreboard(p);
        saveTeams();
        p.sendMessage(Component.text("You joined the ", NamedTextColor.GRAY)
                .append(Component.text(c.label() + " team", c.text))
                .append(Component.text(".", NamedTextColor.GRAY)));
    }

    // ------------------------------------------------------------ points

    boolean setPoint(CommandSender sender, int id, Location loc, double radius) {
        if (running) {
            sender.sendMessage(Component.text("Stop the event before editing points.", NamedTextColor.RED));
            return false;
        }
        if (id < 1 || id > maxPoints()) {
            sender.sendMessage(Component.text("Point id must be 1-" + maxPoints() + ".", NamedTextColor.RED));
            return false;
        }
        if (!Double.isFinite(radius) || radius < 1) {
            sender.sendMessage(Component.text("Radius must be a finite number of at least 1.", NamedTextColor.RED));
            return false;
        }
        points.put(id, new CapturePoint(id, loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(), radius));
        savePoints();
        sender.sendMessage(Component.text("Point #" + id + " set here (radius " + radius + ").", NamedTextColor.GREEN));
        return true;
    }

    int configuredPoints() { return points.size(); }

    // ------------------------------------------------------------ event control

    void start(CommandSender sender) {
        if (running) {
            sender.sendMessage(Component.text("The event is already running.", NamedTextColor.RED));
            return;
        }
        if (points.isEmpty()) {
            sender.sendMessage(Component.text("Set at least one point with /capturepoint setpoint <1-"
                    + maxPoints() + "> before starting the event.", NamedTextColor.RED));
            return;
        }
        points.values().forEach(CapturePoint::reset);
        captures.clear();
        capturedCount = 0;
        running = true;
        broadcast("Capture point event started! Capture points to earn rewards.", NamedTextColor.GOLD);
        openPoints();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TICK_PERIOD, TICK_PERIOD);
    }

    void stop(CommandSender sender) {
        if (!running) {
            sender.sendMessage(Component.text("No event is running.", NamedTextColor.RED));
            return;
        }
        shutdown();
        broadcast("The capture point event was stopped.", NamedTextColor.GOLD);
    }

    /** Cancels everything quietly (also used on plugin disable). */
    void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (CapturePoint p : points.values()) {
            hideBar(p);
            p.reset();
        }
        running = false;
    }

    private void openPoints() {
        int open = 0;
        List<CapturePoint> locked = new ArrayList<>();
        for (CapturePoint p : points.values()) {
            if (p.state == CapturePoint.State.OPEN) open++;
            else if (p.state == CapturePoint.State.LOCKED) locked.add(p);
        }
        Collections.shuffle(locked);
        while (open < simultaneous() && !locked.isEmpty()) {
            CapturePoint p = locked.remove(0);
            p.state = CapturePoint.State.OPEN;
            p.phase = CapturePoint.Phase.CONTROLLING;
            p.owner = null;
            p.progress = 0;
            p.bar = BossBar.bossBar(Component.text("Point #" + p.id), 0f,
                    BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
            open++;
            broadcast("Point #" + p.id + " is now open at " + (int) p.x + ", " + (int) p.y + ", "
                    + (int) p.z + " (" + p.worldName + ")!", NamedTextColor.YELLOW);
        }
    }

    // ------------------------------------------------------------ tick

    private void tick() {
        for (CapturePoint p : new ArrayList<>(points.values())) {
            if (!running) return;
            if (p.state == CapturePoint.State.OPEN) tickPoint(p);
        }
    }

    private void tickPoint(CapturePoint p) {
        Location c = p.center();
        if (c == null) return;

        Map<TeamColor, Integer> counts = new EnumMap<>(TeamColor.class);
        double r2 = p.radius * p.radius;
        for (Player pl : Bukkit.getOnlinePlayers()) {
            boolean inRange = pl.getWorld().equals(c.getWorld())
                    && !pl.isDead()
                    && pl.getGameMode() != GameMode.SPECTATOR
                    && pl.getLocation().distanceSquared(c) <= r2;
            if (inRange) {
                pl.showBossBar(p.bar);
                TeamColor t = teams.get(pl.getUniqueId());
                if (t != null) counts.merge(t, 1, Integer::sum);
            } else {
                pl.hideBossBar(p.bar);
            }
        }

        boolean contested = counts.size() > 1;
        TeamColor solo = counts.size() == 1 ? counts.keySet().iterator().next() : null;
        boolean enemyInside = p.owner != null && counts.keySet().stream().anyMatch(t -> t != p.owner);
        boolean ownerInside = p.owner != null && counts.containsKey(p.owner);

        if (p.phase == CapturePoint.Phase.CONTROLLING) {
            // Must be the ONLY team inside; an enemy entering pauses progress.
            if (solo != null) {
                if (p.owner != solo) {
                    p.owner = solo;
                    p.progress = 0;
                }
                p.progress += DT / controlSeconds();
                if (p.progress >= 1.0) {
                    p.phase = CapturePoint.Phase.CAPTURING;
                    p.progress = 0;
                    broadcast(solo.label() + " now controls point #" + p.id + " and is capturing it!", solo.text);
                }
            }
        } else {
            // Capturing: enemies can only contest once progress reaches 99%.
            if (ownerInside) {
                double next = p.progress + DT / captureSeconds();
                if (enemyInside) next = Math.min(next, CONTEST_THRESHOLD);
                p.progress = next;
                if (p.progress >= 1.0) {
                    capture(p);
                    return;
                }
            }
        }

        updateBar(p, contested, enemyInside, ownerInside);
        ring(p, c);
    }

    private void updateBar(CapturePoint p, boolean contested, boolean enemyInside, boolean ownerInside) {
        String title;
        if (p.owner == null) {
            title = "Point #" + p.id + " - step in to take control";
        } else if (p.phase == CapturePoint.Phase.CONTROLLING) {
            title = "Point #" + p.id + " - " + p.owner.label() + " controlling" + (contested ? " (contested)" : "");
        } else {
            boolean held = enemyInside && p.progress >= CONTEST_THRESHOLD;
            title = "Point #" + p.id + " - " + p.owner.label() + " capturing"
                    + (held ? " (contested at 99%)" : !ownerInside ? " (waiting for team)" : "");
        }
        p.bar.name(Component.text(title, p.owner == null ? NamedTextColor.WHITE : p.owner.text));
        p.bar.color(p.owner == null ? BossBar.Color.WHITE : p.owner.bar);
        p.bar.progress((float) Math.max(0, Math.min(1, p.progress)));
    }

    private void ring(CapturePoint p, Location c) {
        Color col = p.owner == null ? Color.WHITE : p.owner.dust;
        Particle.DustOptions opt = new Particle.DustOptions(col, 1.6f);
        int n = (int) Math.max(24, p.radius * 5);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            Location l = c.clone().add(Math.cos(a) * p.radius, 0.3, Math.sin(a) * p.radius);
            c.getWorld().spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, opt);
        }
    }

    private void hideBar(CapturePoint p) {
        if (p.bar == null) return;
        for (Player pl : Bukkit.getOnlinePlayers()) pl.hideBossBar(p.bar);
    }

    // ------------------------------------------------------------ capture / end

    private void capture(CapturePoint p) {
        TeamColor winner = p.owner;
        p.state = CapturePoint.State.CAPTURED;
        p.progress = 1;
        hideBar(p);
        capturedCount++;
        captures.merge(winner, 1, Integer::sum);

        double amount = plugin.getConfig().getDouble("reward", 50);
        broadcast(winner.label() + " team was awarded $" + (int) amount
                + " for capturing point #" + p.id + ".", winner.text);

        if (capturedCount >= points.size()) {
            end();
        } else {
            openPoints();
        }
    }

    private void end() {
        TeamColor best = null;
        int bestCount = -1;
        boolean tie = false;
        for (Map.Entry<TeamColor, Integer> e : captures.entrySet()) {
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
                tie = false;
            } else if (e.getValue() == bestCount) {
                tie = true;
            }
        }
        shutdown();
        if (best == null || tie) {
            broadcast("The capture point event is over - it's a tie!", NamedTextColor.GOLD);
        } else {
            broadcast("The capture point event is over! " + best.label() + " wins with " + bestCount
                    + " points!", best.text);
        }
    }

    // ------------------------------------------------------------ messaging

    void status(CommandSender s) {
        if (running) {
            s.sendMessage(Component.text("Event running: " + capturedCount + "/" + points.size() + " points captured.", NamedTextColor.GOLD));
        } else {
            s.sendMessage(Component.text("No event running. " + points.size() + "/" + maxPoints() + " points set.", NamedTextColor.GOLD));
        }
        for (CapturePoint p : points.values()) {
            String line = "#" + p.id + " " + p.state.name().toLowerCase();
            if (p.state == CapturePoint.State.OPEN) {
                line += p.owner == null ? " - unclaimed"
                        : " - " + p.owner.label() + " " + p.phase.name().toLowerCase() + " " + (int) (p.progress * 100) + "%";
            } else if (p.state == CapturePoint.State.CAPTURED && p.owner != null) {
                line += " by " + p.owner.label();
            }
            s.sendMessage(Component.text(line, p.owner == null ? NamedTextColor.GRAY : p.owner.text));
        }
        if (!captures.isEmpty()) {
            StringBuilder sb = new StringBuilder("Score: ");
            captures.forEach((t, n) -> sb.append(t.label()).append(' ').append(n).append("  "));
            s.sendMessage(Component.text(sb.toString().trim(), NamedTextColor.YELLOW));
        }
    }

    private void broadcast(String text, NamedTextColor color) {
        Bukkit.broadcast(Component.text("[Capture] ", NamedTextColor.GOLD).append(Component.text(text, color)));
    }
}
