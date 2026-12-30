package me.hg;

import org.bukkit.Bukkit;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import java.util.HashMap;
import java.util.Map;

/**
 * The arena inside the red ring can't be broken. Players can place blocks and water there,
 * but those disappear after 30 seconds. Ops in creative can edit freely.
 */
final class ArenaGuard implements Listener {
    private final JavaPlugin plugin;
    private final MapReset map;

    private static final long LIFETIME_MS = 30_000;

    /** A temporary block: what was there before, what was put there, and when it goes. */
    private record Temp(BlockState before, Material placed, long expires) {}

    private final Map<Block, Temp> temp = new LinkedHashMap<>();

    ArenaGuard(JavaPlugin plugin, MapReset map) {
        this.plugin = plugin;
        this.map = map;
        Bukkit.getScheduler().runTaskTimer(plugin, this::decay, 10L, 10L);
    }

    private void track(Block b, BlockState before, Material placed, long expires) {
        Temp old = temp.get(b); // keep the earliest "before" if placed over another temp block
        temp.put(b, new Temp(old != null ? old.before() : before, placed, expires));
    }

    private void decay() {
        long now = System.currentTimeMillis();
        temp.entrySet().removeIf(e -> {
            if (e.getValue().expires() > now) return false;
            if (e.getKey().getType() == e.getValue().placed()) e.getValue().before().update(true, false);
            return true;
        });
    }

    /** Forget everything at the end of a round; the map reset puts the blocks back. */
    void clear() {
        temp.values().forEach(t -> t.before().update(true, false));
        temp.clear();
    }

    private static boolean creativeOp(Player p) { return p.isOp() && p.getGameMode() == GameMode.CREATIVE; }

    private boolean inside(Block b) {
        for (String key : new String[]{"center", "center2", "center3", "center4"}) {
            Location c = plugin.getConfig().getLocation(key);
            if (c == null || !b.getWorld().equals(c.getWorld())) continue;
            int dy = b.getY() - c.getBlockY();
            if (dy >= -7 && dy <= 30 && Math.hypot(b.getX() - c.getBlockX(), b.getZ() - c.getBlockZ())
                    <= Cornucopia.ARENA_RADIUS + 0.5) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockBreakEvent e) {
        if (!inside(e.getBlock()) || creativeOp(e.getPlayer())) return;
        if (temp.remove(e.getBlock()) == null) e.setCancelled(true); // only placed blocks can be broken
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void debugBucket(PlayerBucketEmptyEvent e) {
        plugin.getLogger().info("Bucket debug cancelled=" + e.isCancelled() + " block=" + e.getBlock()
                + " clicked=" + e.getBlockClicked());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void on(BlockPlaceEvent e) {
        if (creativeOp(e.getPlayer())) return;
        List<BlockState> replaced = e instanceof BlockMultiPlaceEvent m
                ? m.getReplacedBlockStates() : List.of(e.getBlockReplacedState());
        long expires = System.currentTimeMillis() + LIFETIME_MS;
        for (BlockState before : replaced) {
            Block b = before.getBlock();
            if (inside(b)) track(b, before, b.getType(), expires);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void on(PlayerBucketEmptyEvent e) {
        plugin.getLogger().info("Bucket test block=" + e.getBlock() + " clicked=" + e.getBlockClicked()
                + " inside=" + inside(e.getBlock()) + " replaceable=" + e.getBlock().isReplaceable());
        Block b = e.getBlock();
        if (!inside(b) || creativeOp(e.getPlayer())) return;
        // water only, and not into arena blocks such as chests or slabs
        if (e.getBucket() != Material.WATER_BUCKET || !b.isReplaceable()) {
            e.setCancelled(true);
            return;
        }
        track(b, b.getState(), Material.WATER, System.currentTimeMillis() + LIFETIME_MS);
        Bukkit.getScheduler().runTask(plugin, () -> clearWebs(b));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void on(PlayerBucketFillEvent e) {
        if (!inside(e.getBlock()) || creativeOp(e.getPlayer())) return;
        if (temp.remove(e.getBlock()) == null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void on(EntityExplodeEvent e) { e.blockList().removeIf(this::inside); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockExplodeEvent e) { e.blockList().removeIf(this::inside); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockIgniteEvent e) { if (inside(e.getBlock())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockBurnEvent e) { if (inside(e.getBlock())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void on(BlockFromToEvent e) {
        Temp source = temp.get(e.getBlock());
        Block to = e.getToBlock();
        if (source != null && source.placed() == Material.WATER) {
            Bukkit.getScheduler().runTask(plugin, () -> clearWebs(e.getBlock()));
            // poured water flows, and the flow vanishes together with its source
            if (to.getType().isAir()) track(to, to.getState(), Material.WATER, source.expires());
            else if (inside(to) && to.getType() != Material.WATER) e.setCancelled(true);
        } else if (inside(to)) {
            e.setCancelled(true);
        }
    }

    private void clearWebs(Block water) {
        Temp source = temp.get(water);
        if (source == null || source.placed() != Material.WATER || water.getType() != Material.WATER) return;
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.DOWN}) {
            Block web = water.getRelative(face);
            if (!inside(web) || web.getType() != Material.COBWEB) continue;
            map.save(web);
            temp.remove(web);
            web.setType(Material.AIR, true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void on(EntityChangeBlockEvent e) {
        if (inside(e.getBlock()) && !temp.containsKey(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void on(BlockPistonExtendEvent e) {
        if (e.getBlocks().stream().anyMatch(b -> inside(b) || inside(b.getRelative(e.getDirection()))))
            e.setCancelled(true);
    }
}
