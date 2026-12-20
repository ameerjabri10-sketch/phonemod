package dev.capturepoints;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CapturePointsPlugin extends JavaPlugin implements Listener, TabExecutor {
    private static final String ADMIN = "capturepoints.admin";
    private CaptureManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new CaptureManager(this);
        manager.load();
        getServer().getPluginManager().registerEvents(this, this);
        PluginCommand cmd = getCommand("capturepoint");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
    }

    @Override
    public void onDisable() {
        if (manager != null) manager.shutdown();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        manager.applyScoreboard(e.getPlayer());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            usage(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "team" -> {
                if (!(sender instanceof Player p)) {
                    err(sender, "Only players can join a team.");
                    return true;
                }
                if (args.length < 2) {
                    err(sender, "Usage: /capturepoint team <red|blue|yellow|purple|green>");
                    return true;
                }
                TeamColor c = TeamColor.parse(args[1]);
                if (c == null) {
                    err(sender, "Unknown team. Choose red, blue, yellow, purple or green.");
                    return true;
                }
                if (manager.isRunning() && !sender.hasPermission(ADMIN)) {
                    err(sender, "You can't change teams while the event is running.");
                    return true;
                }
                manager.setTeam(p, c);
            }
            case "start" -> {
                if (admin(sender)) manager.start(sender);
            }
            case "stop" -> {
                if (admin(sender)) manager.stop(sender);
            }
            case "setpoint" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) {
                    err(sender, "Only players can set a point (it uses your location).");
                    return true;
                }
                if (args.length < 2) {
                    err(sender, "Usage: /capturepoint setpoint <1-" + manager.maxPoints() + "> [radius]");
                    return true;
                }
                try {
                    int id = Integer.parseInt(args[1]);
                    double radius = args.length >= 3 ? Double.parseDouble(args[2]) : manager.defaultRadius();
                    if (radius < 1) {
                        err(sender, "Radius must be at least 1.");
                        return true;
                    }
                    manager.setPoint(sender, id, p.getLocation(), radius);
                } catch (NumberFormatException ex) {
                    err(sender, "Id and radius must be numbers.");
                }
            }
            case "status" -> manager.status(sender);
            default -> usage(sender);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.add("team");
            out.add("status");
            if (sender.hasPermission(ADMIN)) {
                out.add("start");
                out.add("stop");
                out.add("setpoint");
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("team")) {
            for (TeamColor c : TeamColor.values()) out.add(c.id());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("setpoint") && sender.hasPermission(ADMIN)) {
            for (int i = 1; i <= manager.maxPoints(); i++) out.add(String.valueOf(i));
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.startsWith(prefix));
        return out;
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission(ADMIN)) return true;
        err(sender, "You don't have permission to do that.");
        return false;
    }

    private void usage(CommandSender sender) {
        sender.sendMessage(Component.text("/capturepoint team <red|blue|yellow|purple|green>", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/capturepoint status", NamedTextColor.YELLOW));
        if (sender.hasPermission(ADMIN)) {
            sender.sendMessage(Component.text("/capturepoint setpoint <1-" + manager.maxPoints() + "> [radius]", NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("/capturepoint start | stop", NamedTextColor.YELLOW));
        }
    }

    private void err(CommandSender sender, String msg) {
        sender.sendMessage(Component.text(msg, NamedTextColor.RED));
    }
}
