package me.hg;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.StructureGrowEvent;

import java.util.*;
import java.util.function.BooleanSupplier;

/** Remembers each block as it was before its first change in a round, then puts it back. */
final class MapReset implements Listener {
    private final Map<Location, BlockState> original = new LinkedHashMap<>();
    private final BooleanSupplier active;

    MapReset(BooleanSupplier active) { this.active = active; }

    private void one(Block b) {
        if (active.getAsBoolean()) original.computeIfAbsent(b.getLocation(), k -> b.getState());
    }

    /** Also saves neighbours (torches, doors) and whatever is stacked on top (sand, cane). */
    void save(Block b) {
        if (!active.getAsBoolean()) return;
        one(b);
        for (BlockFace f : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.DOWN})
            one(b.getRelative(f));
        Block up = b.getRelative(BlockFace.UP);
        for (int i = 0; i < 24 && !up.getType().isAir(); i++, up = up.getRelative(BlockFace.UP)) one(up);
        one(up);
    }

    void restore(World world) {
        original.values().forEach(s -> s.update(true, false));
        original.clear();
        for (Entity e : world.getEntities())
            if (e instanceof Item || e instanceof Projectile || e instanceof TNTPrimed
                    || e instanceof FallingBlock || e instanceof ExperienceOrb) e.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockBreakEvent e) { save(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockPlaceEvent e) {
        if (!active.getAsBoolean()) return;
        List<BlockState> before = e instanceof BlockMultiPlaceEvent m
                ? m.getReplacedBlockStates() : List.of(e.getBlockReplacedState());
        before.forEach(s -> original.putIfAbsent(s.getLocation(), s));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(EntityExplodeEvent e) { e.blockList().forEach(this::save); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockExplodeEvent e) { e.blockList().forEach(this::save); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockBurnEvent e) { save(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockIgniteEvent e) { one(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockFromToEvent e) { one(e.getToBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockFormEvent e) { one(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockSpreadEvent e) { one(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockFadeEvent e) { one(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(LeavesDecayEvent e) { one(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(EntityChangeBlockEvent e) { save(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(PlayerBucketEmptyEvent e) { save(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(PlayerBucketFillEvent e) { save(e.getBlock()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void on(PlayerInteractEvent e) { // doors, tilling, stripping, chest contents
        if (e.getClickedBlock() != null && e.useInteractedBlock() != Event.Result.DENY) save(e.getClickedBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(StructureGrowEvent e) { e.getBlocks().forEach(s -> one(s.getBlock())); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockPistonExtendEvent e) { piston(e.getBlock(), e.getBlocks(), e.getDirection()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void on(BlockPistonRetractEvent e) { piston(e.getBlock(), e.getBlocks(), e.getDirection()); }

    private void piston(Block base, List<Block> moved, BlockFace dir) {
        save(base);
        for (Block b : moved) { save(b); save(b.getRelative(dir)); }
    }
}
