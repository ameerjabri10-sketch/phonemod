package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;
import java.util.function.BooleanSupplier;

final class Teams implements CommandExecutor {
    final List<Set<UUID>> teams = new ArrayList<>();
    private final Map<UUID, Map<UUID, Long>> invites = new HashMap<>(); // invited -> inviter -> expiry
    private final BooleanSupplier duos, idle;

    Teams(BooleanSupplier duos, BooleanSupplier idle) { this.duos = duos; this.idle = idle; }

    Set<UUID> of(UUID id) {
        for (Set<UUID> t : teams) if (t.contains(id)) return t;
        return null;
    }

    boolean same(UUID a, UUID b) {
        Set<UUID> t = of(a);
        return t != null && t.contains(b);
    }

    /** Pairs up anyone without an online partner. */
    void fill(List<Player> players) {
        Set<UUID> online = new HashSet<>();
        players.forEach(p -> online.add(p.getUniqueId()));
        teams.forEach(t -> t.retainAll(online));
        teams.removeIf(t -> t.size() < 2);
        List<UUID> loose = new ArrayList<>(online);
        loose.removeIf(id -> of(id) != null);
        Collections.shuffle(loose);
        for (int i = 0; i < loose.size(); i += 2)
            teams.add(new HashSet<>(loose.subList(i, Math.min(i + 2, loose.size()))));
    }

    /** Each viewer gets their own scoreboard, so only their teammate shows as green. */
    void refresh() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!duos.getAsBoolean()) {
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

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (!duos.getAsBoolean()) return tell(p, "Teams are only for duos.");
        if (!idle.getAsBoolean()) return tell(p, "You can't change teams during a game.");
        String sub = args.length == 0 ? "" : args[0].toLowerCase();
        if (sub.equals("leave")) {
            Set<UUID> team = of(p.getUniqueId());
            if (team == null) return tell(p, "You're not in a team.");
            teams.remove(team);
            team.forEach(id -> {
                Player member = Bukkit.getPlayer(id);
                if (member != null) tell(member, "Your team was disbanded.");
            });
            refresh();
            return true;
        }
        if (args.length < 2 || !(sub.equals("invite") || sub.equals("accept"))) return false;
        Player other = Bukkit.getPlayerExact(args[1]);
        if (other == null || other == p) return tell(p, "Pick another online player.");
        if (of(p.getUniqueId()) != null) return tell(p, "Leave your team first.");
        if (of(other.getUniqueId()) != null) return tell(p, other.getName() + " already has a team.");
        if (sub.equals("invite")) {
            invites.computeIfAbsent(other.getUniqueId(), k -> new HashMap<>())
                    .put(p.getUniqueId(), System.currentTimeMillis() + 60_000);
            tell(other, p.getName() + " invited you. Type /team accept " + p.getName() + " (60s)");
            return tell(p, "Invite sent to " + other.getName() + ".");
        }
        Long expiry = invites.getOrDefault(p.getUniqueId(), Map.of()).get(other.getUniqueId());
        if (expiry == null || expiry < System.currentTimeMillis()) return tell(p, "No active invite from them.");
        invites.remove(p.getUniqueId());
        teams.add(new HashSet<>(List.of(p.getUniqueId(), other.getUniqueId())));
        tell(p, "You teamed with " + other.getName() + ".");
        tell(other, p.getName() + " joined your team.");
        refresh();
        return true;
    }

    private boolean tell(Player p, String message) {
        p.sendMessage(Component.text(message, NamedTextColor.YELLOW));
        return true;
    }
}
