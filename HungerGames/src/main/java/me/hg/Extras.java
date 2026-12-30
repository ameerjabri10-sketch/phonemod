package me.hg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Function;
import java.util.function.BooleanSupplier;

final class Extras implements Listener {
    private final Plugin plugin;
    private final Predicate<Player> playing;
    private final Function<Player, String> displayName;
    private final BooleanSupplier anonymous;
    private final NamespacedKey health;
    private final Map<UUID, Integer> kills = new HashMap<>();

    Extras(Plugin plugin, Predicate<Player> playing, Function<Player, String> displayName, BooleanSupplier anonymous) {
        this.plugin = plugin;
        this.playing = playing;
        this.displayName = displayName;
        this.anonymous = anonymous;
        this.health = new NamespacedKey(plugin, "double_health");
    }

    private boolean on(Extra extra) { return plugin.getConfig().getBoolean(extra.key); }

    /** Called when the countdown ends. */
    void go(Collection<Player> players) {
        kills.clear();
        for (Player p : players) {
            if (on(Extra.DOUBLE_HEALTH)) {
                clear(p);
                AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
                // transient, so it is never written to the player's saved data
                max.addTransientModifier(new AttributeModifier(health, 20, AttributeModifier.Operation.ADD_NUMBER));
                p.setHealth(max.getValue());
            }
            if (on(Extra.NIGHT_VISION))
                p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION, 0));
            if (on(Extra.STARTER_KIT))
                p.getInventory().addItem(new ItemStack(Material.WOODEN_SWORD), new ItemStack(Material.BREAD, 4));
        }
    }

    void clear(Player p) {
        p.getAttribute(Attribute.MAX_HEALTH).removeModifier(health);
    }

    /** Called once a second during a match. */
    void tick(Collection<Player> alive) {
        if (!on(Extra.FINAL_GLOW) || alive.size() > 3) return;
        for (Player p : alive) p.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0));
    }

    void death(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        if (on(Extra.DEATH_LIGHTNING)) victim.getWorld().strikeLightningEffect(victim.getLocation());
        if (on(Extra.PLAYER_HEADS) && !anonymous.getAsBoolean()) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(victim);
            head.setItemMeta(meta);
            e.getDrops().add(head);
        }
        Player killer = victim.getKiller();
        kills.remove(victim.getUniqueId());
        if (killer == null || killer == victim) return;
        int streak = kills.merge(killer.getUniqueId(), 1, Integer::sum);
        if (on(Extra.KILL_STREAKS) && streak >= 2)
            Bukkit.broadcast(Component.text(displayName.apply(killer) + " is on a " + streak + " kill streak!", NamedTextColor.RED));
    }

    void win(Player winner) {
        if (!on(Extra.WINNER_FIREWORKS)) return;
        for (int i = 0; i < 6; i++)
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!winner.isOnline()) return;
                winner.getWorld().spawn(winner.getLocation().add(0, 1, 0), Firework.class, f -> {
                    FireworkMeta meta = f.getFireworkMeta();
                    meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                            .withColor(Color.YELLOW, Color.ORANGE).withFlicker().build());
                    meta.setPower(1);
                    f.setFireworkMeta(meta);
                });
            }, i * 20L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (on(Extra.NO_HUNGER) && e.getEntity() instanceof Player p && playing.test(p)
                && e.getFoodLevel() < p.getFoodLevel()) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        if (!on(Extra.AUTO_SMELT) || !playing.test(e.getPlayer())) return;
        for (Item drop : e.getItems()) {
            ItemStack stack = drop.getItemStack();
            Material result = SmeltersPickaxe.SMELT.get(stack.getType());
            if (result != null) drop.setItemStack(new ItemStack(result, stack.getAmount()));
        }
    }
}
