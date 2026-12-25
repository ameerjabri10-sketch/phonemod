package me.hg;

import org.bukkit.Bukkit;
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

final class LegendaryEffects implements Listener {
    private final Plugin plugin;
    private final NamespacedKey enderArrow;

    LegendaryEffects(Plugin plugin) {
        this.plugin = plugin;
        this.enderArrow = new NamespacedKey(plugin, "ender_arrow");
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers())
                if (Legendary.HERMES.is(plugin, p.getInventory().getBoots()))
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 1));
        }, 20L, 20L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity target)) return;
        var held = p.getInventory().getItemInMainHand();
        if (Legendary.VAMPIRE.is(plugin, held)) {
            p.setHealth(Math.min(p.getAttribute(Attribute.MAX_HEALTH).getValue(), p.getHealth() + 2));
        } else if (Legendary.THOR.is(plugin, held) && p.getCooldown(held.getType()) == 0) {
            target.getWorld().strikeLightningEffect(target.getLocation());
            e.setDamage(e.getDamage() + 4);
            p.setCooldown(held.getType(), 100);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (e.getEntity() instanceof Player p && Legendary.ENDER_BOW.is(plugin, e.getBow())
                && p.getCooldown(e.getBow().getType()) == 0) {
            e.getProjectile().getPersistentDataContainer().set(enderArrow, PersistentDataType.BYTE, (byte) 1);
            p.setCooldown(e.getBow().getType(), 200);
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
