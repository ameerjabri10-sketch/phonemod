package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Counts wins (saved in leaderboard.yml) and shows the top 10 on a floating board. */
final class Leaderboard implements CommandExecutor {
    private record Entry(String name, int wins) {}

    private final Plugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private TextDisplay board;

    Leaderboard(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "leaderboard.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        // the board entity is never saved with the world, so bring it back whenever its chunk loads
        Bukkit.getScheduler().runTaskTimer(plugin, this::show, 20L, 40L);
    }

    void addWins(Collection<UUID> winners) {
        for (UUID id : winners) {
            String path = "wins." + id;
            data.set(path + ".name", Bukkit.getOfflinePlayer(id).getName());
            data.set(path + ".wins", data.getInt(path + ".wins") + 1);
        }
        save();
        if (board != null && board.isValid()) board.text(text());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p && p.hasPermission("hg.admin")) {
                Location at = p.getLocation().add(0, 0.5, 0);
                at.setYaw(0);
                at.setPitch(0);
                remove();
                data.set("location", at);
                save();
                show();
                p.sendMessage(Component.text("Leaderboard placed. /leaderboard remove takes it away.",
                        NamedTextColor.GREEN));
            } else {
                sender.sendMessage(text());
            }
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("remove")) {
            if (!sender.hasPermission("hg.admin")) {
                sender.sendMessage(Component.text("You do not have permission.", NamedTextColor.RED));
                return true;
            }
            remove();
            data.set("location", null);
            save();
            sender.sendMessage(Component.text("Leaderboard removed.", NamedTextColor.GREEN));
            return true;
        }
        return false;
    }

    void remove() {
        if (board != null) board.remove();
        board = null;
    }

    private void show() {
        Location at = data.getLocation("location");
        if (at == null || (board != null && board.isValid())
                || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
        board = at.getWorld().spawn(at, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setShadowed(true);
            d.setLineWidth(1000);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.text(text());
        });
    }

    private Component text() {
        List<Entry> top = new ArrayList<>();
        ConfigurationSection wins = data.getConfigurationSection("wins");
        if (wins != null)
            for (String id : wins.getKeys(false))
                top.add(new Entry(wins.getString(id + ".name", "Unknown"), wins.getInt(id + ".wins")));
        top.sort(Comparator.comparingInt(Entry::wins).reversed().thenComparing(Entry::name));

        Component line = Component.text("                              ", NamedTextColor.DARK_RED,
                TextDecoration.STRIKETHROUGH);
        TextComponent.Builder out = Component.text();
        out.append(Component.text("TOP WINS", NamedTextColor.DARK_RED, TextDecoration.BOLD))
                .appendNewline().append(line);
        for (int i = 0; i < 10; i++) {
            TextColor color = i == 0 ? NamedTextColor.YELLOW : i == 1 ? NamedTextColor.WHITE
                    : i == 2 ? NamedTextColor.GOLD : i < 6 ? NamedTextColor.RED : NamedTextColor.DARK_RED;
            Entry e = i < top.size() ? top.get(i) : null;
            out.appendNewline()
                    .append(Component.text("#" + (i + 1), color, TextDecoration.BOLD))
                    .append(Component.text(" | ", NamedTextColor.GRAY))
                    .append(Component.text((e == null ? "---" : e.name()) + ": ", NamedTextColor.WHITE))
                    .append(Component.text(e == null ? "0 wins" : e.wins() + (e.wins() == 1 ? " win" : " wins"),
                            color, TextDecoration.BOLD));
        }
        out.appendNewline().append(line);
        return out.build();
    }

    private void save() {
        try {
            data.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save leaderboard.yml: " + ex.getMessage());
        }
    }
}
