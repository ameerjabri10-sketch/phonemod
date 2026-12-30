package me.hg;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-viewer player disguises, provided by the optional LibsDisguises plugin. */
final class Anonymous {
    private final HungerGames plugin;
    private final Teams teams;
    private final Map<UUID, Object> disguises = new ConcurrentHashMap<>();
    private final Map<UUID, String> aliases = new ConcurrentHashMap<>();
    private final Map<UUID, Set<UUID>> teammates = new ConcurrentHashMap<>();
    private Method remove;
    private Method inUse;

    Anonymous(HungerGames plugin, Teams teams) {
        this.plugin = plugin;
        this.teams = teams;
    }

    boolean enabled() { return !aliases.isEmpty(); }

    String name(Player player) {
        return aliases.getOrDefault(player.getUniqueId(), player.getName());
    }

    String nameFor(Player player, Player viewer) {
        if (player.equals(viewer) || teammates.getOrDefault(player.getUniqueId(), Set.of()).contains(viewer.getUniqueId()))
            return player.getName();
        return name(player);
    }

    boolean start(List<Player> players) {
        if (!plugin.getConfig().getBoolean("anonymous-mode", false)) return true;
        Plugin libs = Bukkit.getPluginManager().getPlugin("LibsDisguises");
        if (libs == null || !libs.isEnabled()) {
            plugin.getLogger().warning("Anonymous mode needs LibsDisguises and PacketEvents.");
            return false;
        }
        try {
            ClassLoader loader = libs.getClass().getClassLoader();
            Class<?> disguiseType = Class.forName("me.libraryaddict.disguise.disguisetypes.Disguise", true, loader);
            Class<?> playerType = Class.forName("me.libraryaddict.disguise.disguisetypes.PlayerDisguise", true, loader);
            Class<?> api = Class.forName("me.libraryaddict.disguise.DisguiseAPI", true, loader);
            Constructor<?> constructor = playerType.getConstructor(Player.class, Player.class);
            Method setName = playerType.getMethod("setName", String.class);
            Method hidePlayer = disguiseType.getMethod("setHidePlayer", boolean.class);
            Method keepOnDeath = disguiseType.getMethod("setKeepDisguiseOnPlayerDeath", boolean.class);
            inUse = disguiseType.getMethod("isDisguiseInUse");
            remove = disguiseType.getMethod("removeDisguise");
            Class<?> notifyType = Class.forName("me.libraryaddict.disguise.DisguiseConfig$NotifyBar", true, loader);
            Object noNotification = java.util.Arrays.stream(notifyType.getEnumConstants())
                    .filter(value -> value.toString().equals("NONE")).findFirst().orElseThrow();
            Method notifyBar = disguiseType.getMethod("setNotifyBar", notifyType);
            Method viewSelf = disguiseType.getMethod("setViewSelfDisguise", boolean.class);
            Method apply = api.getMethod("disguiseIgnorePlayers", Entity.class, disguiseType, Collection.class);
            Method alreadyDisguised = api.getMethod("isDisguised", Entity.class);
            for (Player p : players)
                if ((boolean) alreadyDisguised.invoke(null, p))
                    throw new IllegalStateException(p.getName() + " already has a disguise");

            List<Player> shuffled = new ArrayList<>(players);
            Collections.shuffle(shuffled);
            for (int i = 0; i < shuffled.size(); i++) {
                Player target = shuffled.get(i);
                Player skin = shuffled.get((i + 1) % shuffled.size());
                String alias = "Player" + (i + 1);
                Object disguise = constructor.newInstance(target, skin);
                setName.invoke(disguise, alias);
                hidePlayer.invoke(disguise, true);
                keepOnDeath.invoke(disguise, true);
                notifyBar.invoke(disguise, noNotification);
                viewSelf.invoke(disguise, false);
                List<Player> excluded = players.stream().filter(p -> p == target
                        || teams.same(p.getUniqueId(), target.getUniqueId())).toList();
                apply.invoke(null, target, disguise, excluded);
                disguises.put(target.getUniqueId(), disguise);
                if (!(boolean) inUse.invoke(disguise))
                    throw new IllegalStateException("Disguise was rejected for " + target.getName());
                Set<UUID> members = teams.of(target.getUniqueId());
                teammates.put(target.getUniqueId(), members == null ? Set.of() : Set.copyOf(members));
                aliases.put(target.getUniqueId(), alias);
            }
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            plugin.getLogger().severe("Could not start anonymous mode: " + ex);
            clear();
            return false;
        }
    }

    void clear() {
        if (remove != null) {
            for (Object disguise : disguises.values()) {
                try {
                    if ((boolean) inUse.invoke(disguise) && !(boolean) remove.invoke(disguise))
                        plugin.getLogger().warning("Could not remove an anonymous disguise.");
                } catch (ReflectiveOperationException ex) {
                    plugin.getLogger().warning("Could not remove an anonymous disguise: " + ex);
                }
            }
        }
        disguises.clear();
        aliases.clear();
        teammates.clear();
    }
}
