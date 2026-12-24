package me.hg;

import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

/** Four big loot structures, 70 blocks north, east, south and west of the center. */
final class Structures {
    private final World w;
    private int ox, oy, oz; // middle of the current structure, oy = floor

    private Structures(World w) { this.w = w; }

    static void build(Location c) {
        Structures s = new Structures(c.getWorld());
        int x = c.getBlockX(), z = c.getBlockZ();
        s.site(x, z - 70, 15); s.castle();
        s.site(x + 70, z, 8); s.tower();
        s.site(x, z + 70, 17); s.pyramid();
        s.site(x - 70, z, 13); s.warehouse();
    }

    private void site(int x, int z, int half) {
        ox = x;
        oz = z;
        oy = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        for (int dx = -half; dx <= half; dx++)
            for (int dz = -half; dz <= half; dz++) {
                for (int dy = 1; dy <= 34; dy++) set(dx, dy, dz, Material.AIR);
                for (int dy = -6; dy <= 0; dy++) set(dx, dy, dz, dy == 0 ? Material.COARSE_DIRT : Material.STONE);
            }
        // ore pile in one corner
        Material[] ores = {Material.COAL_ORE, Material.IRON_ORE, Material.GOLD_ORE, Material.DIAMOND_ORE,
                Material.COPPER_ORE, Material.COAL_ORE, Material.IRON_ORE};
        int i = 0;
        for (int dx = 0; dx < 3; dx++)
            for (int dz = 0; dz < 3; dz++)
                for (int dy = 1; dy <= 2; dy++)
                    set(half - dx, dy, half - dz, ores[i++ % ores.length]);
    }

    private void set(int x, int y, int z, Material m) {
        w.getBlockAt(ox + x, oy + y, oz + z).setType(m, false);
    }

    /** Hollow square walls from height y1 to y2, with a doorway on each side. */
    private void walls(int half, int y1, int y2, Material m) {
        for (int y = y1; y <= y2; y++)
            for (int i = -half; i <= half; i++) {
                if (y <= 3 && Math.abs(i) <= 1) continue;
                set(i, y, -half, m); set(i, y, half, m); set(-half, y, i, m); set(half, y, i, m);
            }
    }

    private void floor(int half, int y, Material m) {
        for (int x = -half; x <= half; x++)
            for (int z = -half; z <= half; z++) set(x, y, z, m);
    }

    private void loot(int x, int y, int z) {
        set(x, y, z, Material.CHEST);
        set(-x, y, -z, Material.BARREL);
    }

    /** Spiral stair around a middle pillar, reaching height top. */
    private void stairs(int top) {
        int[][] ring = {{-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}};
        for (int y = 1; y <= top; y++) {
            int[] p = ring[(y - 1) % ring.length];
            for (int head = 1; head <= 3; head++) set(p[0], y + head, p[1], Material.AIR);
            set(p[0], y, p[1], Material.OAK_PLANKS);
            set(0, y, 0, Material.STRIPPED_OAK_LOG);
        }
    }

    private void castle() {
        floor(14, 0, Material.STONE_BRICKS);
        walls(14, 1, 7, Material.STONE_BRICKS);
        for (int i = -14; i <= 14; i += 2) {
            set(i, 8, -14, Material.STONE_BRICKS); set(i, 8, 14, Material.STONE_BRICKS);
            set(-14, 8, i, Material.STONE_BRICKS); set(14, 8, i, Material.STONE_BRICKS);
        }
        walls(7, 1, 6, Material.MOSSY_STONE_BRICKS);
        floor(7, 7, Material.SPRUCE_PLANKS);
        stairs(7);
        for (int[] p : new int[][]{{12, 12}, {12, -12}, {6, 6}, {6, -6}}) loot(p[0], 1, p[1]);
        loot(5, 8, 5);
        loot(5, 8, -5);
    }

    private void tower() {
        walls(5, 1, 30, Material.COBBLESTONE);
        for (int y = 8; y <= 24; y += 8) {
            floor(4, y, Material.SPRUCE_PLANKS);
            loot(3, y + 1, 3);
        }
        floor(6, 31, Material.DARK_OAK_PLANKS);
        stairs(31);
        loot(3, 1, 3);
        loot(4, 32, 4);
    }

    private void pyramid() {
        for (int layer = 0; layer <= 15; layer++)
            walls(16 - layer, layer + 1, layer + 1, layer % 4 == 3 ? Material.CUT_SANDSTONE : Material.SANDSTONE);
        // carve entrances through the sloped sides
        for (int i = 8; i <= 16; i++)
            for (int j = -1; j <= 1; j++)
                for (int y = 1; y <= 3; y++) {
                    set(j, y, i, Material.AIR); set(j, y, -i, Material.AIR);
                    set(i, y, j, Material.AIR); set(-i, y, j, Material.AIR);
                }
        floor(15, 0, Material.SMOOTH_SANDSTONE);
        set(0, 1, 0, Material.GLOWSTONE);
        for (int d = 2; d <= 10; d += 4) {
            loot(d, 1, d);
            loot(d, 1, -d);
        }
    }

    private void warehouse() {
        floor(11, 0, Material.OAK_PLANKS);
        walls(11, 1, 8, Material.BRICKS);
        floor(11, 9, Material.DARK_OAK_PLANKS);
        for (int x = -8; x <= 8; x += 4)
            for (int z = 4; z <= 8; z += 4) {
                for (int y = 1; y <= 3; y++) {
                    set(x, y, z, Material.HAY_BLOCK);
                    set(-x, y, -z, Material.HAY_BLOCK);
                }
                loot(x + 1, 1, z);
            }
        set(0, 8, 0, Material.GLOWSTONE);
    }
}
