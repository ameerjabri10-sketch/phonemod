package me.hg;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;

final class Cornucopia {
    static final int PEDESTALS = 24, PEDESTAL_RADIUS = 28, ARENA_RADIUS = 32;

    /** c is the block the admin stands in; the floor is one below. */
    static void build(Location c, int arena) {
        // 1 = gold, 2 = ice, 3 = nether
        Material rim = arena == 2 ? Material.DIAMOND_BLOCK : arena == 3 ? Material.NETHERITE_BLOCK : Material.GOLD_BLOCK;
        Material stripe = arena == 2 ? Material.BLUE_ICE : arena == 3 ? Material.SHROOMLIGHT : Material.HONEYCOMB_BLOCK;
        Material body = arena == 2 ? Material.PACKED_ICE : arena == 3 ? Material.RED_NETHER_BRICKS : Material.RAW_GOLD_BLOCK;
        World w = c.getWorld();
        int cx = c.getBlockX(), fy = c.getBlockY() - 1, cz = c.getBlockZ();

        // round plaza with rings, cleared air above
        for (int x = -ARENA_RADIUS; x <= ARENA_RADIUS; x++)
            for (int z = -ARENA_RADIUS; z <= ARENA_RADIUS; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > ARENA_RADIUS + 0.5) continue;
                Material m = d > 31 ? Material.POLISHED_BLACKSTONE_BRICKS
                        : (d > 15 && d <= 16) ? Material.CHISELED_STONE_BRICKS
                        : d <= 15 ? Material.SMOOTH_STONE
                        : ((x * 7 + z * 13 & 7) == 0 ? Material.CRACKED_STONE_BRICKS : Material.STONE_BRICKS);
                set(w, cx + x, fy, cz + z, m);
                for (int y = 1; y <= 24; y++) set(w, cx + x, fy + y, cz + z, Material.AIR);
            }

        // golden horn: wide mouth faces south (+z), tail curls up to the north
        for (double t = 0; t <= 1.0; t += 0.01) {
            double r = 9.4 - 8 * t;
            double hx = 6 * t * t;
            double hz = 9 - 24 * t;
            double hy = r - 0.5 + 13 * t * t * t;
            for (int x = -11; x <= 16; x++)
                for (int y = 1; y <= 22; y++) {
                    double d = Math.hypot(x - hx, y - hy);
                    if (d > r + 0.4 || d < r - 0.8) continue;
                    int z = (int) Math.round(hz);
                    Material m = t < 0.05 ? rim : ((int) (t * 16) % 3 == 0) ? stripe : body;
                    set(w, cx + x, fy + y, cz + z, m);
                }
        }

        // lantern posts around the plaza
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8 + Math.PI / 8;
            int x = cx + (int) Math.round(30 * Math.cos(a)), z = cz + (int) Math.round(30 * Math.sin(a));
            for (int y = 1; y <= 3; y++) set(w, x, fy + y, z, Material.DARK_OAK_FENCE);
            set(w, x, fy + 4, z, Material.LANTERN);
        }

        for (int i = 0; i < PEDESTALS; i++) {
            Location p = pedestal(c, i);
            set(w, p.getBlockX(), fy + 1, p.getBlockZ(), Material.POLISHED_DEEPSLATE);
        }

        // one chest in line with every pedestal, so everyone runs the same distance
        for (int i = 0; i < PEDESTALS; i++) {
            double a = Math.PI * 2 * i / PEDESTALS;
            var block = w.getBlockAt(cx + (int) Math.round(20 * Math.cos(a)), fy + 1,
                    cz + (int) Math.round(20 * Math.sin(a)));
            block.setType(Material.CHEST, false);
            Directional data = (Directional) block.getBlockData();
            data.setFacing(Math.abs(Math.cos(a)) > Math.abs(Math.sin(a))
                    ? (Math.cos(a) > 0 ? BlockFace.EAST : BlockFace.WEST)
                    : (Math.sin(a) > 0 ? BlockFace.SOUTH : BlockFace.NORTH));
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
