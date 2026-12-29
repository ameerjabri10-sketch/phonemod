package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Particle;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

final class LegendaryEffects implements Listener {
    private final Plugin plugin;
    private final NamespacedKey enderArrow;

    LegendaryEffects(Plugin plugin) {
        this.plugin = plugin;
        this.enderArrow = new NamespacedKey(plugin, "ender_arrow");
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!enabled()) return;
            for (Player p : Bukkit.getOnlinePlayers())
                if (Legendary.HERMES.is(plugin, p.getInventory().getBoots()))
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 1));
        }, 20L, 20L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!enabled() || !(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity target)) return;
        var held = p.getInventory().getItemInMainHand();
        if (Legendary.VAMPIRE.is(plugin, held)) {
            p.setHealth(Math.min(p.getAttribute(Attribute.MAX_HEALTH).getValue(), p.getHealth() + 2));
            if (Math.random() < 0.15) bleed(target, p);
        } else if (Legendary.THOR.is(plugin, held) && p.getCooldown(held.getType()) == 0) {
            target.getWorld().strikeLightningEffect(target.getLocation());
            e.setDamage(e.getDamage() + 4);
            p.setCooldown(held.getType(),
                    Math.max(1, Math.min(60,
                            plugin.getConfig().getInt("legendary-cooldowns.thor-seconds", 5))) * 20);
        }
    }

    private boolean enabled() { return plugin.getConfig().getBoolean("legendaries-enabled"); }

    private final Set<UUID> bleeding = new HashSet<>();

    /** 2 hearts over 4 seconds. Bleeds don't stack. */
    private void bleed(LivingEntity target, Player attacker) {
        if (!bleeding.add(target.getUniqueId())) return;
        if (target instanceof Player victim)
            victim.sendActionBar(Component.text("You're bleeding!", NamedTextColor.DARK_RED));
        attacker.sendActionBar(Component.text("Bleed!", NamedTextColor.RED));
        int[] ticks = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            boolean gone = target.isDead() || !target.isValid()
                    || (target instanceof Player pl && (!pl.isOnline() || pl.getGameMode() == GameMode.SPECTATOR));
            if (!gone) {
                target.getWorld().spawnParticle(Particle.DUST, target.getLocation().add(0, 1, 0), 20,
                        0.3, 0.4, 0.3, new Particle.DustOptions(Color.fromRGB(150, 0, 0), 1.2f));
                target.setNoDamageTicks(0);
                target.damage(1); // half a heart, four times
            }
            if (gone || ++ticks[0] >= 4) {
                bleeding.remove(target.getUniqueId());
                task.cancel();
            }
        }, 20L, 20L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (enabled() && e.getEntity() instanceof Player p && Legendary.ENDER_BOW.is(plugin, e.getBow())
                && p.getCooldown(e.getBow().getType()) == 0) {
            e.getProjectile().getPersistentDataContainer().set(enderArrow, PersistentDataType.BYTE, (byte) 1);
            p.setCooldown(e.getBow().getType(),
                    Math.max(1, Math.min(60,
                            plugin.getConfig().getInt("legendary-cooldowns.ender-bow-seconds", 10))) * 20);
        }
    }

    @EventHandler
    public void onLand(ProjectileHitEvent e) {
        if (!(e.getEntity().getShooter() instanceof Player p) || p.isDead()
                || !e.getEntity().getPersistentDataContainer().has(enderArrow, PersistentDataType.BYTE)) return;
        if (!p.getWorld().equals(e.getEntity().getWorld())) return;
        var to = e.getEntity().getLocation();
        to.setYaw(p.getLocation().getYaw());
        to.setPitch(p.getLocation().getPitch());
        p.setFallDistance(0);
        p.teleport(to);
        e.getEntity().remove();
    }
}
