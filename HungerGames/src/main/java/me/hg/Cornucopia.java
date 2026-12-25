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
        World w = c.getWorld();
        int cx = c.getBlockX();
        int fy = c.getBlockY() - 1;
        int cz = c.getBlockZ();

        // round plaza with rings, cleared air above
        for (int x = -ARENA_RADIUS; x <= ARENA_RADIUS; x++)
            for (int z = -ARENA_RADIUS; z <= ARENA_RADIUS; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > ARENA_RADIUS + 0.5) continue;
                Material m = d > 31 ? Material.POLISHED_BLACKSTONE_BRICKS
                        : (d > 15 && d <= 16) ? Material.CHISELED_STONE_BRICKS
                        : d <= 15 ? Material.SMOOTH_STONE
                        : ((x * 7 + z * 13 & 7) == 0 ? Material.CRACKED_STONE_BRICKS : Material.STONE_BRICKS);
                if (arena == 2) m = d > 31 ? Material.BLUE_ICE : (d > 15 && d <= 16) || x == 0 || z == 0
                        ? Material.PRISMARINE_BRICKS : Material.PACKED_ICE;
                if (arena == 3) m = d > 31 ? Material.GILDED_BLACKSTONE : (d > 15 && d <= 16) || Math.abs(x) == Math.abs(z)
                        ? Material.RED_NETHER_BRICKS : Material.POLISHED_BLACKSTONE_BRICKS;
                if (arena == 4) m = (d > 15 && d <= 16) || x == 0 || z == 0 ? Material.GOLD_BLOCK
                        : d <= 15 ? Material.SMOOTH_QUARTZ : Material.DEEPSLATE_TILES;
                if (d > ARENA_RADIUS - 1) m = Material.RED_CONCRETE; // edge of the unbreakable zone
                set(w, cx + x, fy, cz + z, m);
                for (int y = 1; y <= 24; y++) set(w, cx + x, fy + y, cz + z, Material.AIR);
            }

        landscape(w, cx, fy, cz, arena);

        if (arena == 2) iceCrown(w, cx, fy, cz);
        else if (arena == 3) netherPyramid(w, cx, fy, cz);
        else if (arena == 4) royalCitadel(w, cx, fy, cz);
        else goldenHorn(w, cx, fy, cz);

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

    /** Themed land around the plaza: golden meadow, snowfield or nether wastes. */
    private static void landscape(World w, int cx, int fy, int cz, int arena) {
        java.util.Random random = new java.util.Random();
        int outer = 56;
        for (int x = -outer; x <= outer; x++)
            for (int z = -outer; z <= outer; z++) {
                double d = Math.hypot(x, z);
                if (d <= ARENA_RADIUS + 0.5 || d > outer) continue;
                double fade = Math.min(1, Math.min(d - ARENA_RADIUS, outer - d) / 6);
                int top = fy + (int) Math.round(Math.max(0, Math.sin(x / 5.0) * Math.cos(z / 6.0)) * 4 * fade);
                for (int y = top + 1; y <= fy + 26; y++) set(w, cx + x, y, cz + z, Material.AIR);
                Material ground = arena == 2 ? Material.SNOW_BLOCK
                        : arena == 3 ? (random.nextInt(5) == 0 ? Material.SOUL_SOIL : Material.NETHERRACK)
                        : Material.GRASS_BLOCK;
                Material under = arena == 2 ? Material.PACKED_ICE : arena == 3 ? Material.BLACKSTONE : Material.DIRT;
                for (int y = fy - 6; y < top; y++) set(w, cx + x, y, cz + z, under);
                set(w, cx + x, top, cz + z, ground);
                if ((arena == 1 || arena == 4) && random.nextInt(9) == 0)
                    set(w, cx + x, top + 1, cz + z, random.nextInt(4) == 0 ? Material.DANDELION : Material.SHORT_GRASS);
            }

        // trees, spikes and props
        for (int i = 0; i < 60; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = 37 + random.nextDouble() * 15;
            int x = cx + (int) (Math.cos(a) * d), z = cz + (int) (Math.sin(a) * d);
            int y = fy + 1;
            while (y < fy + 6 && w.getBlockAt(x, y, z).getType().isSolid()) y++;
            int height = 4 + random.nextInt(5);
            if (i % 4 == 0) { // hay bales, ice spikes or basalt columns
                Material prop = arena == 2 ? Material.BLUE_ICE : arena == 3 ? Material.BASALT : Material.HAY_BLOCK;
                for (int h = 0; h < (arena == 1 || arena == 4 ? 2 : height + 3); h++) set(w, x, y + h, z, prop);
                continue;
            }
            Material trunk = arena == 2 ? Material.SPRUCE_LOG : arena == 3 ? Material.CRIMSON_STEM : Material.OAK_LOG;
            Material leaves = arena == 2 ? Material.SPRUCE_LEAVES : arena == 3 ? Material.NETHER_WART_BLOCK : Material.OAK_LEAVES;
            for (int h = 0; h <= height; h++) set(w, x, y + h, z, trunk);
            for (int lx = -2; lx <= 2; lx++)
                for (int lz = -2; lz <= 2; lz++)
                    for (int ly = -1; ly <= 2; ly++) {
                        if (Math.abs(lx) + Math.abs(lz) + Math.abs(ly) > 3 || (lx == 0 && lz == 0 && ly <= 0)) continue;
                        var block = w.getBlockAt(x + lx, y + height + ly, z + lz);
                        block.setType(leaves, false);
                        if (block.getBlockData() instanceof org.bukkit.block.data.type.Leaves data) {
                            data.setPersistent(true);
                            block.setBlockData(data, false);
                        }
                    }
        }
    }

    /** Battle royale: four towers joined by arches under a floating crown. */
    private static void royalCitadel(World w, int cx, int fy, int cz) {
        int[][] corners = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] c : corners) {
            for (int y = 1; y <= 14; y++)
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++)
                        set(w, cx + c[0] * 10 + dx, fy + y, cz + c[1] * 10 + dz,
                                y % 7 == 0 ? Material.GOLD_BLOCK : Material.QUARTZ_BRICKS);
            set(w, cx + c[0] * 10, fy + 15, cz + c[1] * 10, Material.SEA_LANTERN);
            // diagonal arch from the tower up to the crown
            for (int i = 0; i <= 20; i++) {
                double t = i / 20.0;
                int out = (int) Math.round(10 - 6 * t);
                int y = fy + 14 + (int) Math.round(5 * Math.sin(t * Math.PI / 2));
                set(w, cx + c[0] * out, y, cz + c[1] * out, Material.QUARTZ_BRICKS);
            }
        }
        for (int i = -4; i <= 4; i++) {
            int[][] rim = {{i, -4}, {i, 4}, {-4, i}, {4, i}};
            for (int[] p : rim) {
                set(w, cx + p[0], fy + 19, cz + p[1], Material.GOLD_BLOCK);
                set(w, cx + p[0], fy + 20, cz + p[1], Material.GOLD_BLOCK);
                if (i % 4 == 0 || Math.abs(i) == 2) {
                    set(w, cx + p[0], fy + 21, cz + p[1], Material.GOLD_BLOCK);
                    set(w, cx + p[0], fy + 22, cz + p[1],
                            i % 4 == 0 ? Material.DIAMOND_BLOCK : Material.REDSTONE_BLOCK);
                }
            }
        }
        for (int y = 1; y <= 3; y++)
            for (int x = -4 + y; x <= 4 - y; x++)
                for (int z = -4 + y; z <= 4 - y; z++) set(w, cx + x, fy + y, cz + z, Material.GOLD_BLOCK);
        set(w, cx, fy + 4, cz, Material.SEA_LANTERN);
    }

    private static void goldenHorn(World w, int cx, int fy, int cz) {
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
                    Material m = t < 0.05 ? Material.GOLD_BLOCK
                            : ((int) (t * 16) % 3 == 0) ? Material.HONEYCOMB_BLOCK : Material.RAW_GOLD_BLOCK;
                    set(w, cx + x, fy + y, cz + z, m);
                }
        }
    }

    /** A giant floating crystal inside a ring of curved ice spikes. */
    private static void iceCrown(World w, int cx, int fy, int cz) {
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            int height = i % 2 == 0 ? 18 : 12;
            for (int y = 1; y <= height; y++) {
                double reach = 15 - 6.0 * y * y / (height * height);
                int size = y < height / 2 ? 1 : 0;
                for (int dx = -size; dx <= size; dx++)
                    for (int dz = -size; dz <= size; dz++)
                        set(w, cx + (int) Math.round(reach * Math.cos(a)) + dx, fy + y,
                                cz + (int) Math.round(reach * Math.sin(a)) + dz,
                                y > height - 3 ? Material.SEA_LANTERN : Material.BLUE_ICE);
            }
        }
        for (int x = -5; x <= 5; x++)
            for (int y = -8; y <= 8; y++)
                for (int z = -5; z <= 5; z++) {
                    double d = Math.abs(x) + Math.abs(z) + Math.abs(y) * 0.65;
                    if (d <= 5.2) set(w, cx + x, fy + 13 + y, cz + z,
                            d > 4 ? Material.LIGHT_BLUE_STAINED_GLASS : Material.SEA_LANTERN);
                }
    }

    /** A stepped nether pyramid with four horns and a glowing core on top. */
    private static void netherPyramid(World w, int cx, int fy, int cz) {
        for (int y = 1; y <= 9; y++) {
            int half = 11 - y;
            for (int x = -half; x <= half; x++)
                for (int z = -half; z <= half; z++) {
                    boolean stair = Math.abs(x) <= 1 || Math.abs(z) <= 1;
                    set(w, cx + x, fy + y, cz + z, stair ? Material.RED_NETHER_BRICKS : Material.BLACKSTONE);
                }
        }
        for (int[] c : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}})
            for (int y = 1; y <= 17; y++) {
                int out = y < 11 ? 12 : 12 - (y - 10) / 2;
                for (int dx = 0; dx <= 1; dx++)
                    for (int dz = 0; dz <= 1; dz++)
                        set(w, cx + c[0] * (out - dx), fy + y, cz + c[1] * (out - dz),
                                y % 6 == 0 ? Material.SHROOMLIGHT : Material.OBSIDIAN);
            }
        for (int y = 10; y <= 13; y++) set(w, cx, fy + y, cz, Material.CRYING_OBSIDIAN);
        set(w, cx, fy + 14, cz, Material.SHROOMLIGHT);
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
