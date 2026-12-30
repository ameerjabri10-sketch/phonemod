package me.hg;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Test-only server plugin for verifying disguise visibility by observer. */
public final class DisguiseIntegration extends JavaPlugin {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            Object hg = Bukkit.getPluginManager().getPlugin("HungerGames");
            Field field = hg.getClass().getDeclaredField("teams");
            field.setAccessible(true);
            Object teams = field.get(hg);
            Method same = teams.getClass().getDeclaredMethod("same", java.util.UUID.class, java.util.UUID.class);
            same.setAccessible(true);
            ClassLoader loader = Bukkit.getPluginManager().getPlugin("LibsDisguises").getClass().getClassLoader();
            Class<?> api = Class.forName("me.libraryaddict.disguise.DisguiseAPI", true, loader);
            Method get = api.getMethod("getDisguise", Player.class, Entity.class);
            List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
            if (players.size() != 4) throw new IllegalStateException("Expected 4 players");
            if (args.length > 0 && args[0].equals("cleared")) {
                for (Player viewer : players)
                    for (Player target : players)
                        if (viewer != target && get.invoke(null, viewer, target) != null)
                            throw new IllegalStateException("Disguise remains after stop");
                sender.sendMessage("HG disguises cleared");
                return true;
            }
            for (Player viewer : players) {
                int teammates = 0;
                for (Player target : players) {
                    if (viewer == target) continue;
                    boolean teammate = (boolean) same.invoke(teams, viewer.getUniqueId(), target.getUniqueId());
                    if (teammate) {
                        teammates++;
                        if (viewer.getName().equals("AdminTest"))
                            sender.sendMessage("HG admin teammate " + target.getName());
                    }
                    Object disguise = get.invoke(null, viewer, target);
                    if (teammate == (disguise != null))
                        throw new IllegalStateException("Wrong disguise visibility for " + viewer.getName() + " -> " + target.getName());
                    if (disguise != null) {
                        String name = (String) disguise.getClass().getMethod("getName").invoke(disguise);
                        if (!name.matches("Player\\d+")) throw new IllegalStateException("Wrong anonymous name: " + name);
                    }
                }
                if (teammates != 1) throw new IllegalStateException("Expected exactly one teammate");
            }
            sender.sendMessage("HG disguise visibility checks passed");
        } catch (ReflectiveOperationException | RuntimeException ex) {
            getLogger().severe("HG disguise visibility check failed: " + ex);
        }
        return true;
    }
}
