package me.hg;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** The waiting room: builds it and stops anyone griefing it. Ops in creative can still edit. */
final class Lobby implements Listener {
    private static final int HALF = 15;
    private final JavaPlugin plugin;

    Lobby(JavaPlugin plugin) { this.plugin = plugin; }

    Location spawn() { return plugin.getConfig().getLocation("lobby"); }

    void build(Location at) {
        for (int x = -HALF; x <= HALF; x++)
            for (int z = -HALF; z <= HALF; z++)
                for (int y = -1; y <= 8; y++) {
                    boolean edge = Math.abs(x) == HALF || Math.abs(z) == HALF;
                    boolean lamp = x % 6 == 0 && z % 6 == 0;
                    Material m = Material.AIR;
                    if (y == -1) m = lamp ? Material.SEA_LANTERN
                            : edge || Math.max(Math.abs(x), Math.abs(z)) == 5 ? Material.DARK_PRISMARINE
                            : Material.SMOOTH_QUARTZ;
                    else if (y == 8) m = Material.BARRIER;
                    else if (edge) m = y == 0 || y == 7 || (Math.abs(x) == HALF && Math.abs(z) == HALF)
                            ? Material.QUARTZ_PILLAR : Material.LIGHT_BLUE_STAINED_GLASS;
                    at.getBlock().getRelative(x, y, z).setType(m, false);
                }
        // small parkour to mess around on
        int[][] steps = {{-11, 0, -8}, {-11, 1, -5}, {-11, 2, -2}, {-11, 3, 1}, {-11, 3, 5}, {-8, 4, 8}};
        for (int[] s : steps) at.getBlock().getRelative(s[0], s[1], s[2]).setType(Material.PURPUR_BLOCK, false);
        plugin.getConfig().set("lobby", at);
        plugin.saveConfig();
    }

    private boolean inside(Location l) {
        Location c = spawn();
        return c != null && l.getWorld().equals(c.getWorld())
                && Math.abs(l.getBlockX() - c.getBlockX()) <= HALF && Math.abs(l.getBlockZ() - c.getBlockZ()) <= HALF
                && l.getBlockY() >= c.getBlockY() - 2 && l.getBlockY() <= c.getBlockY() + 9;
    }

    private boolean blocked(Player p, Block b) {
        return inside(b.getLocation()) && !(p.isOp() && p.getGameMode() == GameMode.CREATIVE);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockBreakEvent e) { if (blocked(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockPlaceEvent e) { if (blocked(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(PlayerBucketEmptyEvent e) { if (blocked(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(PlayerBucketFillEvent e) { if (blocked(e.getPlayer(), e.getBlock())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(EntityExplodeEvent e) { e.blockList().removeIf(b -> inside(b.getLocation())); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockExplodeEvent e) { e.blockList().removeIf(b -> inside(b.getLocation())); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockIgniteEvent e) { if (inside(e.getBlock().getLocation())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockFromToEvent e) { if (inside(e.getToBlock().getLocation())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(EntityChangeBlockEvent e) { if (inside(e.getBlock().getLocation())) e.setCancelled(true); }

    @EventHandler
    public void on(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player && inside(e.getEntity().getLocation())) e.setCancelled(true);
    }

    @EventHandler
    public void on(FoodLevelChangeEvent e) {
        if (inside(e.getEntity().getLocation())) e.setCancelled(true);
    }
}
