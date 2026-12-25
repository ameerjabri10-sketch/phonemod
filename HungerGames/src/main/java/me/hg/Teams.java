package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;

/** Random teams for one round. */
final class Teams {
    final List<Set<UUID>> teams = new ArrayList<>();

    Set<UUID> of(UUID id) {
        for (Set<UUID> t : teams) if (t.contains(id)) return t;
        return null;
    }

    boolean same(UUID a, UUID b) {
        Set<UUID> t = of(a);
        return t != null && t.contains(b);
    }

    /** Splits the (already shuffled) players into teams of this size, as evenly as possible. */
    void fill(List<Player> players, int size) {
        teams.clear();
        if (size < 2) return;
        int count = (players.size() + size - 1) / size;
        for (int i = 0; i < count; i++) teams.add(new HashSet<>());
        for (int i = 0; i < players.size(); i++) teams.get(i % count).add(players.get(i).getUniqueId());
    }

    /** Each viewer gets their own scoreboard, so only their teammates show as green. */
    void refresh() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (teams.isEmpty()) {
                viewer.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
                continue;
            }
            Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
            for (int i = 0; i < teams.size(); i++) {
                Set<UUID> members = teams.get(i);
                Team team = board.registerNewTeam("hg" + i);
                team.color(members.contains(viewer.getUniqueId()) ? NamedTextColor.GREEN : NamedTextColor.WHITE);
                team.suffix(Component.text(" [" + (i + 1) + "]", NamedTextColor.GOLD));
                for (UUID id : members) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) team.addEntry(p.getName());
                }
            }
            viewer.setScoreboard(board);
        }
    }
}
