package me.hg;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Random mid-match events. Each can be switched off in /hg gui. */
enum Twist {
    MOON("moon", "Moon Gravity", "Jump high and fall softly for 30s", Material.FEATHER),
    SPEED("speed", "Sugar Rush", "Everyone is fast for 30s", Material.SUGAR),
    REVEAL("reveal", "Exposed", "Everyone glows for 15s", Material.GLOWSTONE_DUST),
    BLACKOUT("blackout", "Blackout", "Darkness for 15s", Material.INK_SAC),
    SWAP("swap", "Shuffle", "Players swap places", Material.ENDER_PEARL),
    TNT("tnt", "TNT Rain", "TNT falls near everyone, move!", Material.TNT);

    final String key, title, description;
    final Material icon;

    Twist(String key, String title, String description, Material icon) {
        this.key = "twists." + key;
        this.title = title;
        this.description = description;
        this.icon = icon;
    }

    void apply(List<Player> players) {
        switch (this) {
            case MOON -> players.forEach(p -> {
                effect(p, PotionEffectType.JUMP_BOOST, 30, 3);
                effect(p, PotionEffectType.SLOW_FALLING, 30, 0);
            });
            case SPEED -> players.forEach(p -> effect(p, PotionEffectType.SPEED, 30, 1));
            case REVEAL -> players.forEach(p -> effect(p, PotionEffectType.GLOWING, 15, 0));
            case BLACKOUT -> players.forEach(p -> effect(p, PotionEffectType.DARKNESS, 15, 0));
            case SWAP -> {
                List<Player> order = new ArrayList<>(players);
                Collections.shuffle(order);
                List<Location> spots = order.stream().map(Player::getLocation).toList();
                for (int i = 0; i < order.size(); i++) {
                    order.get(i).setFallDistance(0);
                    order.get(i).teleport(spots.get((i + 1) % spots.size()));
                }
            }
            case TNT -> players.forEach(p -> p.getWorld().spawn(p.getLocation().add(0, 12, 0),
                    TNTPrimed.class, t -> t.setFuseTicks(60)));
        }
    }

    private static void effect(Player p, PotionEffectType type, int seconds, int level) {
        p.addPotionEffect(new PotionEffect(type, seconds * 20, level));
    }
}
