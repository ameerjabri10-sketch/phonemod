package me.hg;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;

final class Cornucopia {
    static final int PEDESTALS = 24, PEDESTAL_RADIUS = 17, ARENA_RADIUS = 20;

    /** c is the block the admin stands in; the floor is one below. */
    static void build(Location c) {
        World w = c.getWorld();
        int cx = c.getBlockX(), fy = c.getBlockY() - 1, cz = c.getBlockZ();

        // round plaza with rings, cleared air above
        for (int x = -ARENA_RADIUS; x <= ARENA_RADIUS; x++)
            for (int z = -ARENA_RADIUS; z <= ARENA_RADIUS; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > ARENA_RADIUS + 0.5) continue;
                Material m = d > 19 ? Material.POLISHED_BLACKSTONE_BRICKS
                        : (d > 9 && d <= 10) ? Material.CHISELED_STONE_BRICKS
                        : d <= 9 ? Material.SMOOTH_STONE
                        : ((x * 7 + z * 13 & 7) == 0 ? Material.CRACKED_STONE_BRICKS : Material.STONE_BRICKS);
                set(w, cx + x, fy, cz + z, m);
                for (int y = 1; y <= 16; y++) set(w, cx + x, fy + y, cz + z, Material.AIR);
            }

        // golden horn: wide mouth faces south (+z), tail curls up to the north
        for (double t = 0; t <= 1.0; t += 0.02) {
            double r = 5.2 - 4.4 * t;
            double hx = 3.5 * t * t;
            double hz = 5 - 14 * t;
            double hy = r - 0.5 + 8 * t * t * t;
            for (int x = -7; x <= 10; x++)
                for (int y = 1; y <= 15; y++) {
                    double d = Math.hypot(x - hx, y - hy);
                    if (d > r + 0.4 || d < r - 0.8) continue;
                    int z = (int) Math.round(hz);
                    Material m = t < 0.05 ? Material.GOLD_BLOCK
                            : ((int) (t * 16) % 3 == 0) ? Material.HONEYCOMB_BLOCK
                            : Material.RAW_GOLD_BLOCK;
                    set(w, cx + x, fy + y, cz + z, m);
                }
        }

        // lantern posts around the plaza
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8 + Math.PI / 8;
            int x = cx + (int) Math.round(12 * Math.cos(a)), z = cz + (int) Math.round(12 * Math.sin(a));
            for (int y = 1; y <= 3; y++) set(w, x, fy + y, z, Material.DARK_OAK_FENCE);
            set(w, x, fy + 4, z, Material.LANTERN);
        }

        for (int i = 0; i < PEDESTALS; i++) {
            Location p = pedestal(c, i);
            set(w, p.getBlockX(), fy + 1, p.getBlockZ(), Material.POLISHED_DEEPSLATE);
        }

        // loot chests in and around the mouth
        int[][] chests = {{-2, 2}, {0, 1}, {2, 2}, {-1, -1}, {1, -1}, {-3, 7}, {0, 7}, {3, 7}, {-6, 3}, {6, 3}};
        for (int[] p : chests) {
            var block = w.getBlockAt(cx + p[0], fy + 1, cz + p[1]);
            block.setType(Material.CHEST, false);
            Directional data = (Directional) block.getBlockData();
            data.setFacing(BlockFace.SOUTH);
            block.setBlockData(data, false);
        }
    }

    /** Standing position on top of pedestal i, facing the middle. */
    static Location pedestal(Location c, int i) {
        double a = Math.PI * 2 * i / PEDESTALS;
        int x = c.getBlockX() + (int) Math.round(PEDESTAL_RADIUS * Math.cos(a));
        int z = c.getBlockZ() + (int) Math.round(PEDESTAL_RADIUS * Math.sin(a));
        Location l = new Location(c.getWorld(), x + 0.5, c.getBlockY() + 1, z + 0.5);
        l.setYaw((float) Math.toDegrees(Math.atan2(-(c.getX() - l.getX()), c.getZ() - l.getZ())));
        return l;
    }

    private static void set(World w, int x, int y, int z, Material m) {
        w.getBlockAt(x, y, z).setType(m, false);
    }
}
