package me.hg;

import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Loot structures placed at random spots. The old terrain is saved so /hg destroy can put it back. */
final class Structures {
    private final World w;
    private final Random random = new Random();
    private final Map<Block, String> before = new LinkedHashMap<>();
    private final List<Block> containers = new ArrayList<>(); // in the current structure
    private int ox, oy, oz; // middle of the current structure, oy = floor

    private Structures(World w) { this.w = w; }

    /** Returns a description of where everything went. */
    static String build(Location c, Location lobby, double borderSize, File backup) throws IOException {
        Structures s = new Structures(c.getWorld());
        String[] names = {"Castle", "Wizard Tower", "Village", "Temple", "Pirate Ship", "Giant Tree",
                "Lighthouse", "Barn", "Blacksmith", "Ruins",
                "Windmill", "Igloo", "Mushroom House", "Colosseum", "Greenhouse",
                "Watchtower", "Desert Oasis", "Mining Camp"};
        int[] radius = {20, 10, 18, 18, 17, 13, 9, 12, 11, 15, 12, 10, 12, 17, 11, 12, 14, 14};
        Runnable[] makers = {s::castle, s::wizardTower, s::village, s::temple, s::ship, s::tree,
                s::lighthouse, s::barn, s::blacksmith, s::ruins,
                s::windmill, s::igloo, s::mushroom, s::colosseum, s::greenhouse,
                s::watchtower, s::oasis, s::miningCamp};
        List<int[]> used = new ArrayList<>(); // x, z, radius
        used.add(new int[]{c.getBlockX(), c.getBlockZ(), 58});
        if (lobby != null && lobby.getWorld().equals(c.getWorld()))
            used.add(new int[]{lobby.getBlockX(), lobby.getBlockZ(), 22});
        double max = Math.max(75, borderSize / 2 - 20);
        StringBuilder report = new StringBuilder();
        // 9 structures for a 500 wide border, up to 18.
        int count = (int) Math.max(1, Math.min(names.length, Math.round(borderSize * 9 / 500)));
        List<Integer> order = new ArrayList<>();
        for (int n = 0; n < names.length; n++) order.add(n);
        Collections.shuffle(order, s.random);
        for (int i : order.subList(0, count)) {
            for (int attempt = 0; attempt < 300; attempt++) {
                double angle = s.random.nextDouble() * Math.PI * 2;
                double dist = 70 + s.random.nextDouble() * (max - 70);
                int x = c.getBlockX() + (int) (Math.cos(angle) * dist);
                int z = c.getBlockZ() + (int) (Math.sin(angle) * dist);
                int r = radius[i];
                if (used.stream().anyMatch(u -> Math.hypot(u[0] - x, u[1] - z) < u[2] + r + 4)) continue;
                // avoid oceans and lava for the first 200 tries
                if (attempt < 200 && s.w.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES).isLiquid()) continue;
                used.add(new int[]{x, z, r});
                s.site(x, z, r);
                s.containers.clear();
                makers[i].run();
                s.extraChests(r);
                s.orePile(r);
                report.append(names[i]).append(" at X ").append(x).append(", Z ").append(z).append('\n');
                break;
            }
        }
        List<String> lines = new ArrayList<>();
        s.before.forEach((b, data) -> {
            if (!b.getBlockData().getAsString().equals(data))
                lines.add(b.getX() + ";" + b.getY() + ";" + b.getZ() + ";" + data);
        });
        lines.add(0, s.w.getName());
        Files.write(backup.toPath(), lines, StandardCharsets.UTF_8);
        return report.toString();
    }

    static void destroy(File backup) throws IOException {
        List<String> lines = Files.readAllLines(backup.toPath(), StandardCharsets.UTF_8);
        World world = Bukkit.getWorld(lines.get(0));
        if (world == null) throw new IOException("World " + lines.get(0) + " is not loaded");
        for (String line : lines.subList(1, lines.size())) {
            String[] p = line.split(";", 4);
            world.getBlockAt(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]))
                    .setBlockData(Bukkit.createBlockData(p[3]), false);
        }
        Files.delete(backup.toPath());
    }

    // ---- building tools ----

    private Block at(int x, int y, int z) {
        Block b = w.getBlockAt(ox + x, oy + y, oz + z);
        before.computeIfAbsent(b, k -> k.getBlockData().getAsString());
        return b;
    }

    private void set(int x, int y, int z, Material m) { at(x, y, z).setType(m, false); }

    private void data(int x, int y, int z, String d) { at(x, y, z).setBlockData(Bukkit.createBlockData(d), false); }

    private Material mix(Material... m) {
        return random.nextInt(4) > 0 ? m[0] : m[random.nextInt(m.length)];
    }

    private void box(int x1, int y1, int z1, int x2, int y2, int z2, Material... m) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++) set(x, y, z, mix(m));
    }

    /** Filled circle, or a ring if inner is 0 or more. */
    private void disc(int cx, int y, int cz, double r, double inner, Material... m) {
        int n = (int) Math.ceil(r);
        for (int x = -n; x <= n; x++)
            for (int z = -n; z <= n; z++) {
                double d = Math.hypot(x, z);
                if (d <= r + 0.3 && d > inner) set(cx + x, y, cz + z, mix(m));
            }
    }

    private void cone(int cx, int y, int cz, double r, Material m) {
        for (int i = 0; r - i * 0.6 > 0; i++) disc(cx, y + i, cz, r - i * 0.6, r - i * 0.6 - 1.5, m);
        int top = y + (int) Math.ceil(r / 0.6);
        set(cx, top, cz, m);
        set(cx, top + 1, cz, Material.GLOWSTONE);
    }

    private void chest(int x, int y, int z) { set(x, y, z, Material.CHEST); containers.add(at(x, y, z)); }

    private void barrel(int x, int y, int z) { set(x, y, z, Material.BARREL); containers.add(at(x, y, z)); }

    private void lamp(int x, int y, int z) { data(x, y, z, "minecraft:lantern[hanging=false]"); }

    /** 3 wide, 4 high opening centred on x,z. */
    private void door(int x, int z, boolean alongX) {
        for (int i = -1; i <= 1; i++)
            for (int y = 1; y <= 4; y++) set(x + (alongX ? i : 0), y, z + (alongX ? 0 : i), Material.AIR);
    }

    /** Spiral stair around a pillar, up to height top. */
    private void stairs(int cx, int cz, int top, Material step, Material pillar) {
        int[][] ring = {{-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}};
        for (int y = 1; y <= top; y++) {
            int[] p = ring[(y - 1) % ring.length];
            for (int head = 1; head <= 3; head++) set(cx + p[0], y + head, cz + p[1], Material.AIR);
            set(cx + p[0], y, cz + p[1], step);
            set(cx, y, cz, pillar);
        }
    }

    private void site(int x, int z, int r) {
        ox = x;
        oz = z;
        int[] heights = new int[9];
        for (int i = 0; i < 9; i++)
            heights[i] = w.getHighestBlockYAt(x + (i % 3 - 1) * r / 2, z + (i / 3 - 1) * r / 2,
                    HeightMap.MOTION_BLOCKING_NO_LEAVES);
        Arrays.sort(heights);
        oy = heights[4];
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (Math.hypot(dx, dz) > r + 0.5) continue;
                for (int dy = 1; dy <= 45; dy++) set(dx, dy, dz, Material.AIR);
                for (int dy = -6; dy < 0; dy++) set(dx, dy, dz, Material.DIRT);
                set(dx, 0, dz, Material.GRASS_BLOCK);
            }
    }

    private void orePile(int r) {
        Material[] ores = {Material.COAL_ORE, Material.IRON_ORE, Material.COPPER_ORE, Material.GOLD_ORE,
                Material.IRON_ORE, Material.COAL_ORE, Material.DIAMOND_ORE};
        int start = (int) (r * 0.6);
        for (int x = 0; x < 3; x++)
            for (int z = 0; z < 3; z++)
                for (int y = 1; y <= (x + z < 3 ? 2 : 1); y++)
                    set(start + x, y, start + z, ores[random.nextInt(ores.length)]);
    }

    // ---- the structures ----

    private void extraChests(int radius) {
        List<int[]> spots = new ArrayList<>();
        for (int x = -radius + 1; x < radius; x++)
            for (int z = -radius + 1; z < radius; z++)
                if (Math.hypot(x, z) <= radius - 1) spots.add(new int[]{x, z});
        Collections.shuffle(spots, random);
        int added = 0;
        for (int[] spot : spots) {
            int x = spot[0], z = spot[1];
            Block target = w.getBlockAt(ox + x, oy + 1, oz + z);
            if (!target.getType().isAir() || !target.getRelative(0, 1, 0).getType().isAir()
                    || !target.getRelative(0, -1, 0).getType().isSolid()) continue;
            boolean adjacent = containers.stream().anyMatch(b -> b.getY() == target.getY()
                    && Math.abs(b.getX() - target.getX()) + Math.abs(b.getZ() - target.getZ()) <= 1);
            if (adjacent) continue;
            chest(x, 1, z);
            if (++added == 2) break;
        }
    }

    private void watchtower() {
        disc(0, 0, 0, 9, -1, Material.GRAVEL, Material.COARSE_DIRT);
        for (int x : new int[]{-4, 4})
            for (int z : new int[]{-4, 4}) box(x, 1, z, x, 15, z, Material.SPRUCE_LOG);
        for (int y : new int[]{7, 14}) {
            box(-5, y, -5, 5, y, 5, Material.SPRUCE_PLANKS);
            chest(3, y + 1, 3);
            barrel(-3, y + 1, -3);
        }
        stairs(0, 0, 14, Material.OAK_PLANKS, Material.STRIPPED_OAK_LOG);
        cone(0, 17, 0, 7, Material.DARK_OAK_PLANKS);
        chest(3, 1, 3);
        barrel(-3, 1, -3);
        lamp(0, 15, 3);
    }

    private void oasis() {
        disc(0, 0, 0, 12, -1, Material.SAND, Material.SANDSTONE);
        disc(0, 0, 0, 4, -1, Material.WATER);
        for (int[] p : new int[][]{{-6, -5}, {6, 5}, {-7, 5}}) {
            box(p[0], 1, p[1], p[0], 6, p[1], Material.JUNGLE_LOG);
            disc(p[0], 7, p[1], 3, -1, Material.JUNGLE_LEAVES);
        }
        for (int[] p : new int[][]{{-6, 0}, {6, 0}, {0, 6}, {0, -6}}) {
            chest(p[0], 1, p[1]);
            barrel(p[0] + 2, 1, p[1] + 2);
        }
    }

    private void miningCamp() {
        disc(0, 0, 0, 12, -1, Material.COARSE_DIRT, Material.GRAVEL);
        for (int x : new int[]{-7, 7})
            for (int z : new int[]{-4, 4}) box(x, 1, z, x, 5, z, Material.SPRUCE_LOG);
        box(-8, 6, -5, 8, 6, 5, Material.SPRUCE_PLANKS);
        for (int x : new int[]{-5, 0, 5}) {
            chest(x, 1, -3);
            barrel(x, 1, 3);
        }
        set(-3, 1, 0, Material.FURNACE);
        set(3, 1, 0, Material.CRAFTING_TABLE);
        lamp(0, 1, 0);
    }

    private void windmill() {
        disc(0, 0, 0, 8, -1, Material.COARSE_DIRT, Material.GRAVEL);
        for (int y = 1; y <= 20; y++)
            disc(0, y, 0, y < 10 ? 6 : 5, y < 10 ? 5 : 4, Material.COBBLESTONE, Material.STONE_BRICKS);
        door(0, 6, true);
        disc(0, 9, 0, 5, -1, Material.SPRUCE_PLANKS);
        disc(0, 17, 0, 4, -1, Material.SPRUCE_PLANKS);
        stairs(0, 0, 17, Material.OAK_PLANKS, Material.STRIPPED_OAK_LOG);
        cone(0, 21, 0, 6, Material.DARK_OAK_PLANKS);
        for (int i = -10; i <= 10; i++) { // four sails in an X
            set(i, 16 + i, -7, Material.OAK_PLANKS);
            set(i, 16 - i, -7, Material.OAK_PLANKS);
            if (Math.abs(i) > 3) {
                box(i, 17 + i, -7, i, 18 + i, -7, Material.WHITE_WOOL);
                box(i, 14 - i, -7, i, 15 - i, -7, Material.WHITE_WOOL);
            }
        }
        for (int y : new int[]{1, 10, 18}) {
            chest(3, y, 0);
            barrel(-3, y, 0);
        }
    }

    private void igloo() {
        disc(0, 0, 0, 10, -1, Material.SNOW_BLOCK);
        for (int y = 1; y <= 7; y++) {
            double r = Math.sqrt(64 - (y - 1) * (y - 1));
            disc(0, y, 0, r, y == 7 ? -1 : r - 1.6, Material.SNOW_BLOCK, Material.PACKED_ICE);
        }
        door(0, 8, true);
        door(0, 7, true);
        door(0, 6, true);
        for (int x : new int[]{-4, 4}) {
            chest(x, 1, -3);
            barrel(x, 1, 2);
            chest(x, 1, 0);
        }
        set(0, 1, -4, Material.CRAFTING_TABLE);
        lamp(0, 1, 0);
    }

    private void mushroom() {
        disc(0, 0, 0, 10, -1, Material.MYCELIUM);
        for (int y = 1; y <= 12; y++) disc(0, y, 0, 5, 3.8, Material.MUSHROOM_STEM);
        door(0, 5, true);
        door(0, 4, true);
        disc(0, 8, 0, 4, -1, Material.BIRCH_PLANKS);
        stairs(0, 0, 8, Material.BIRCH_PLANKS, Material.MUSHROOM_STEM);
        for (int i = 0; i <= 6; i++)
            disc(0, 13 + i, 0, 11 - i * 1.4, i == 6 ? -1 : 8 - i * 1.4,
                    Material.RED_MUSHROOM_BLOCK, Material.WHITE_WOOL);
        disc(0, 13, 0, 9, 4, Material.BROWN_MUSHROOM_BLOCK);
        for (int y : new int[]{1, 9}) {
            chest(3, y, 0);
            barrel(-3, y, 0);
            chest(0, y, -3);
        }
        lamp(0, 9, 3);
    }

    private void colosseum() {
        disc(0, 0, 0, 16, -1, Material.SAND);
        for (int tier = 0; tier < 4; tier++)
            for (int y = 1; y <= 2 + tier * 2; y++)
                disc(0, y, 0, 13 + tier, 12 + tier, Material.SMOOTH_SANDSTONE, Material.CUT_SANDSTONE);
        door(0, 13, true); door(0, -13, true); door(13, 0, false); door(-13, 0, false);
        for (int i = 14; i <= 16; i++) { door(0, i, true); door(0, -i, true); door(i, 0, false); door(-i, 0, false); }
        for (int[] p : new int[][]{{6, 6}, {-6, 6}, {6, -6}, {-6, -6}}) {
            box(p[0], 1, p[1], p[0], 5, p[1], Material.QUARTZ_PILLAR);
            set(p[0], 6, p[1], Material.GLOWSTONE);
            chest(p[0] + 1, 1, p[1]);
            barrel(p[0], 1, p[1] + 1);
        }
    }

    private void greenhouse() {
        box(-9, 0, -7, 9, 0, 7, Material.DIRT_PATH);
        for (int x = -8; x <= 8; x++)
            for (int z = -6; z <= 6; z++) {
                boolean edge = Math.abs(x) == 8 || Math.abs(z) == 6;
                if (edge) box(x, 1, z, x, 5, z, x % 4 == 0 ? Material.IRON_BLOCK : Material.GLASS);
                set(x, 6, z, x % 4 == 0 ? Material.IRON_BLOCK : Material.LIME_STAINED_GLASS);
            }
        door(0, 6, true);
        door(0, -6, true);
        for (int x : new int[]{-5, 5}) {
            box(x, 1, -4, x, 1, 4, Material.MOSS_BLOCK);
            for (int z = -4; z <= 4; z += 2) data(x, 2, z, "minecraft:oak_leaves[persistent=true]");
        }
        for (int z : new int[]{-4, 0, 4}) {
            chest(-7, 1, z);
            barrel(7, 1, z);
        }
        lamp(0, 1, 0);
    }

    private void lighthouse() {
        disc(0, 0, 0, 8, -1, Material.STONE, Material.ANDESITE, Material.COBBLESTONE);
        for (int y = 1; y <= 28; y++)
            disc(0, y, 0, 5, 4, (y - 1) / 4 % 2 == 0 ? Material.WHITE_CONCRETE : Material.RED_CONCRETE);
        door(0, 5, true);
        for (int y = 10; y <= 20; y += 10) {
            disc(0, y, 0, 4, -1, Material.SPRUCE_PLANKS);
            chest(3, y + 1, 0);
            barrel(-3, y + 1, 0);
        }
        disc(0, 29, 0, 7, -1, Material.DARK_OAK_PLANKS);
        stairs(0, 0, 29, Material.SPRUCE_PLANKS, Material.STRIPPED_SPRUCE_LOG);
        for (int[] p : new int[][]{{3, 3}, {-3, 3}, {3, -3}, {-3, -3}}) box(p[0], 30, p[1], p[0], 33, p[1], Material.IRON_BLOCK);
        box(-1, 33, -1, 1, 33, 1, Material.SEA_LANTERN);
        cone(0, 34, 0, 5, Material.RED_CONCRETE);
        chest(5, 30, 0);
        barrel(0, 1, -3);
        chest(3, 1, 0);
    }

    private void barn() {
        box(-9, 0, -7, 9, 0, 7, Material.COARSE_DIRT);
        for (int y = 1; y <= 7; y++)
            for (int x = -8; x <= 8; x++)
                for (int z = -6; z <= 6; z++)
                    if (Math.abs(x) == 8 || Math.abs(z) == 6)
                        set(x, y, z, Math.abs(x) % 4 == 0 && Math.abs(z) == 6 ? Material.STRIPPED_OAK_LOG : Material.MANGROVE_PLANKS);
        door(8, 0, false);
        door(-8, 0, false);
        for (int i = 0; i <= 6; i++) {
            box(-9, 8 + i, -(7 - i), 9, 8 + i, -(7 - i), Material.DARK_OAK_PLANKS);
            box(-9, 8 + i, 7 - i, 9, 8 + i, 7 - i, Material.DARK_OAK_PLANKS);
            if (i < 6) for (int x : new int[]{-8, 8}) box(x, 8 + i, -(6 - i), x, 8 + i, 6 - i, Material.MANGROVE_PLANKS);
        }
        box(-7, 1, -5, -4, 3, -3, Material.HAY_BLOCK);
        box(3, 1, 3, 7, 2, 5, Material.HAY_BLOCK);
        for (int x = -6; x <= 6; x += 4) {
            chest(x, 1, 1 + Math.abs(x) % 3);
            barrel(x, 1, -2);
        }
    }

    private void blacksmith() {
        box(-8, 0, -6, 8, 0, 6, Material.POLISHED_ANDESITE);
        for (int x : new int[]{-7, 7})
            for (int z : new int[]{-5, 5}) box(x, 1, z, x, 5, z, Material.STRIPPED_SPRUCE_LOG);
        box(-7, 1, -5, 7, 4, -5, Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS);
        box(-8, 6, -6, 8, 6, 6, Material.DEEPSLATE_TILES);
        box(-5, 7, -4, 5, 7, 4, Material.DEEPSLATE_TILES);
        box(4, 1, -4, 6, 3, -3, Material.BRICKS);
        box(5, 4, -4, 5, 11, -4, Material.BRICKS);
        set(5, 1, -3, Material.MAGMA_BLOCK);
        set(2, 1, -3, Material.ANVIL);
        set(0, 1, -3, Material.CRAFTING_TABLE);
        set(-2, 1, -3, Material.BLAST_FURNACE);
        for (int x = -5; x <= 1; x += 3) {
            chest(x, 1, 3);
            barrel(x, 1, -4);
        }
        lamp(-6, 1, 4);
        lamp(6, 1, 4);
    }

    private void ruins() {
        Material[] old = {Material.MOSSY_STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_COBBLESTONE};
        box(-10, 0, -10, 10, 0, 10, Material.MOSS_BLOCK, Material.MOSSY_COBBLESTONE, Material.GRAVEL);
        for (int i = -8; i <= 8; i++)
            for (int[] p : new int[][]{{i, -8}, {i, 8}, {-8, i}, {8, i}}) {
                int h = random.nextInt(6) - 1;
                if (h > 0 && Math.abs(i) > 1) box(p[0], 1, p[1], p[0], h, p[1], old);
            }
        for (int x : new int[]{-4, 4})
            for (int z : new int[]{-4, 4}) {
                int h = 3 + random.nextInt(6);
                box(x, 1, z, x, h, z, Material.CHISELED_STONE_BRICKS);
                chest(x + 1, 1, z);
                barrel(x, 1, z + 1);
            }
        box(-1, 1, -1, 1, 1, 1, Material.MOSSY_STONE_BRICKS);
        chest(0, 2, 0);
    }


    private void castle() {
        Material[] wall = {Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS};
        box(-13, 0, -13, 13, 0, 13, Material.COBBLESTONE, Material.ANDESITE, Material.GRAVEL);
        for (int i = -12; i <= 12; i++)
            for (int[] p : new int[][]{{i, -12}, {i, 12}, {-12, i}, {12, i}}) {
                box(p[0], 1, p[1], p[0], 8, p[1], wall);
                if (i % 2 == 0) set(p[0], 9, p[1], Material.STONE_BRICKS);
            }
        door(0, 12, true);
        door(0, -12, true);
        for (int x : new int[]{-12, 12})
            for (int z : new int[]{-12, 12}) {
                disc(x, 0, z, 4, -1, Material.STONE_BRICKS);
                for (int y = 1; y <= 13; y++) disc(x, y, z, 4, 3, wall);
                for (int y = 1; y <= 3; y++) box(x - Integer.signum(x) * 4, y, z, x - Integer.signum(x) * 2, y, z, Material.AIR);
                cone(x, 14, z, 5, Material.DEEPSLATE_TILES);
                chest(x - 2, 1, z);
                barrel(x, 1, z - 2);
                lamp(x, 1, z);
            }
        // keep with two floors
        for (int y = 1; y <= 14; y++)
            for (int i = -6; i <= 6; i++)
                for (int[] p : new int[][]{{i, -6}, {i, 6}, {-6, i}, {6, i}}) {
                    boolean window = (y == 4 || y == 11) && Math.abs(i) == 3;
                    set(p[0], y, p[1], Math.abs(i) == 6 ? Material.POLISHED_ANDESITE : window ? Material.AIR : mix(wall));
                }
        door(0, 6, true);
        box(-5, 7, -5, 5, 7, 5, Material.DARK_OAK_PLANKS);
        box(-6, 15, -6, 6, 15, 6, Material.DARK_OAK_PLANKS);
        stairs(-3, -3, 15, Material.SPRUCE_PLANKS, Material.STRIPPED_SPRUCE_LOG);
        box(-1, 1, -5, 1, 1, -5, Material.RED_WOOL);
        set(0, 2, -5, Material.GOLD_BLOCK);
        for (int y : new int[]{1, 8}) {
            chest(4, y, -4);
            chest(4, y, 4);
            barrel(5, y, 0);
            lamp(-5, y, 5);
            lamp(5, y, -5);
        }
        chest(3, 16, 3);
    }

    private void wizardTower() {
        disc(0, 0, 0, 7, -1, Material.POLISHED_BLACKSTONE_BRICKS);
        for (int y = 1; y <= 32; y++) {
            disc(0, y, 0, 6, 5, y % 8 == 0 ? new Material[]{Material.CHISELED_DEEPSLATE}
                    : new Material[]{Material.DEEPSLATE_BRICKS, Material.CRACKED_DEEPSLATE_BRICKS, Material.COBBLED_DEEPSLATE});
            if (y % 8 == 4 || y % 8 == 5)
                for (int[] p : new int[][]{{6, 0}, {-6, 0}, {0, 6}, {0, -6}}) set(p[0], y, p[1], Material.PURPLE_STAINED_GLASS);
        }
        door(0, 6, true);
        for (int y = 8; y <= 32; y += 8) {
            disc(0, y, 0, 5, -1, Material.DARK_OAK_PLANKS);
            chest(4, y + 1, 0);
            barrel(-4, y + 1, 0);
            lamp(0, y + 1, 4);
            box(-3, y + 1, -4, 3, y + 2, -4, Material.BOOKSHELF);
        }
        stairs(0, 0, 32, Material.DARK_OAK_PLANKS, Material.STRIPPED_DARK_OAK_LOG);
        disc(0, 33, 0, 7, 6, Material.AMETHYST_BLOCK);
        for (int[] p : new int[][]{{5, 0}, {-5, 0}, {0, 5}, {0, -5}}) box(p[0], 33, p[1], p[0], 36, p[1], Material.DEEPSLATE_BRICKS);
        cone(0, 37, 0, 4, Material.PURPUR_BLOCK);
        chest(3, 33, 3);
        lamp(-3, 33, -3);
    }

    private void village() {
        box(-14, 0, -1, 14, 0, 1, Material.DIRT_PATH);
        box(-1, 0, -14, 1, 0, 14, Material.DIRT_PATH);
        disc(0, 1, 0, 2, 1, Material.MOSSY_COBBLESTONE);
        set(0, 0, 0, Material.WATER);
        for (int[] p : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) box(p[0], 1, p[1], p[0], 3, p[1], Material.OAK_LOG);
        box(-2, 4, -2, 2, 4, 2, Material.SPRUCE_PLANKS);
        Material[] roofs = {Material.BRICKS, Material.DARK_PRISMARINE, Material.DARK_OAK_PLANKS, Material.MANGROVE_PLANKS};
        int[][] homes = {{-8, -8}, {8, -8}, {-8, 8}, {8, 8}};
        for (int h = 0; h < 4; h++) {
            int x = homes[h][0], z = homes[h][1];
            box(x - 4, 0, z - 4, x + 4, 0, z + 4, Material.SPRUCE_PLANKS);
            for (int y = 1; y <= 5; y++)
                for (int i = -4; i <= 4; i++)
                    for (int[] p : new int[][]{{i, -4}, {i, 4}, {-4, i}, {4, i}}) {
                        boolean window = (y == 2 || y == 3) && Math.abs(i) == 2;
                        set(x + p[0], y, z + p[1], Math.abs(i) == 4 ? Material.SPRUCE_LOG : y == 1 ? Material.COBBLESTONE
                                : window ? Material.GLASS : Material.STRIPPED_BIRCH_WOOD);
                    }
            door(x, z < 0 ? z + 4 : z - 4, true);
            for (int i = 0; i <= 5; i++) {
                int e = 5 - i;
                box(x - e, 6 + i, z - 5, x - e, 6 + i, z + 5, roofs[h]);
                box(x + e, 6 + i, z - 5, x + e, 6 + i, z + 5, roofs[h]);
                if (e > 0) for (int end : new int[]{-4, 4})
                    box(x - e + 1, 6 + i, z + end, x + e - 1, 6 + i, z + end, Material.STRIPPED_BIRCH_WOOD);
            }
            chest(x - 3, 1, z - 3);
            barrel(x + 3, 1, z - 3);
            set(x + 3, 1, z + 3, Material.CRAFTING_TABLE);
            set(x - 3, 1, z + 3, Material.FURNACE);
            lamp(x, 1, z);
        }
    }

    private void temple() {
        Material[] sand = {Material.SANDSTONE, Material.CUT_SANDSTONE, Material.SMOOTH_SANDSTONE};
        box(-13, 0, -13, 13, 0, 13, sand);
        for (int layer = 0; layer <= 12; layer++) {
            int h = 12 - layer;
            for (int i = -h; i <= h; i++)
                for (int[] p : new int[][]{{i, -h}, {i, h}, {-h, i}, {h, i}})
                    set(p[0], layer + 1, p[1], layer % 3 == 2 ? Material.ORANGE_TERRACOTTA : mix(sand));
        }
        set(0, 14, 0, Material.GOLD_BLOCK);
        for (int i = 6; i <= 13; i++)
            for (int j = -1; j <= 1; j++) box(j, 1, i, j, 3, i, Material.AIR);
        for (int x : new int[]{-3, 3}) {
            box(x, 1, 11, x, 7, 13, Material.CHISELED_SANDSTONE);
            lamp(x, 8, 12);
        }
        for (int x : new int[]{-5, 5})
            for (int z : new int[]{-5, 5}) {
                box(x, 1, z, x, 6, z, Material.CHISELED_SANDSTONE);
                set(x, 4, z, Material.GLOWSTONE);
                chest(x + Integer.signum(x) * 3, 1, z + Integer.signum(z) * 3);
                barrel(x, 1, z + Integer.signum(z) * 2);
            }
        box(-2, 1, -2, 2, 1, 2, Material.GOLD_BLOCK);
        chest(-1, 2, 0);
        chest(1, 2, 0);
    }

    private void ship() {
        box(-16, 0, -8, 16, 0, 8, Material.WATER);
        box(-16, -1, -8, 16, -1, 8, Material.SAND);
        for (int x = -14; x <= 14; x++) {
            int half = x > 6 ? Math.max(0, 5 - (x - 6) * 5 / 8) : 5;
            box(x, 0, -half, x, 1, half, Material.DARK_OAK_PLANKS);
            for (int y = 2; y <= 4; y++) {
                set(x, y, -half, y == 3 && x % 4 == 0 ? Material.GLASS : Material.SPRUCE_PLANKS);
                set(x, y, half, y == 3 && x % 4 == 0 ? Material.GLASS : Material.SPRUCE_PLANKS);
            }
            box(x, 5, -half, x, 5, half, Material.OAK_PLANKS);
            set(x, 6, -half, Material.STRIPPED_OAK_LOG);
            set(x, 6, half, Material.STRIPPED_OAK_LOG);
        }
        box(-14, 2, -5, -14, 8, 5, Material.DARK_OAK_PLANKS);
        box(-13, 9, -5, -8, 9, 5, Material.DARK_OAK_PLANKS);
        for (int z : new int[]{-5, 5}) box(-8, 6, z, -8, 8, z, Material.DARK_OAK_LOG);
        stairs(-6, 0, 9, Material.OAK_PLANKS, Material.STRIPPED_OAK_LOG);
        stairs(3, 0, 5, Material.OAK_PLANKS, Material.STRIPPED_OAK_LOG);
        for (int mast : new int[]{-2, 8}) {
            box(mast, 6, 0, mast, 24, 0, Material.SPRUCE_LOG);
            box(mast, 12, -6, mast, 19, 6, Material.WHITE_WOOL);
            box(mast, 24, 1, mast, 25, 3, Material.BLACK_WOOL);
        }
        // boarding steps on the side
        for (int i = 1; i <= 5; i++) box(i - 2, 1, 6, i - 2, i, 6, Material.OAK_PLANKS);
        set(3, 6, 5, Material.AIR);
        for (int x : new int[]{-12, -4, 4}) {
            chest(x, 2, -3);
            barrel(x, 2, 3);
            lamp(x + 1, 2, 0);
        }
        chest(-12, 10, 0);
        chest(12, 6, 0);
    }

    private void tree() {
        for (int y = 1; y <= 24; y++) disc(0, y, 0, 4, 2.5, Material.OAK_WOOD);
        door(0, 4, true);
        door(0, 3, true);
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            for (int i = 4; i <= 10; i++)
                set(d[0] * i + d[1] * 2, i < 7 ? 1 : 0, d[1] * i + d[0] * 2, Material.OAK_WOOD);
        for (int y = 22; y <= 33; y++) {
            double r = 12 - Math.abs(y - 26) * 1.3;
            int n = (int) r;
            for (int x = -n; x <= n; x++)
                for (int z = -n; z <= n; z++)
                    if (Math.hypot(x, z) <= r && Math.hypot(x, z) > 4.3)
                        data(x, y, z, "minecraft:oak_leaves[persistent=true]");
        }
        disc(0, 14, 0, 9, -1, Material.SPRUCE_PLANKS);
        disc(0, 24, 0, 6, -1, Material.SPRUCE_PLANKS);
        stairs(0, 0, 24, Material.OAK_PLANKS, Material.STRIPPED_OAK_LOG);
        for (int[] p : new int[][]{{4, 0}, {-4, 0}, {0, 4}, {0, -4}}) box(p[0], 15, p[1], p[0], 17, p[1], Material.AIR);
        for (int[] p : new int[][]{{7, 0}, {-7, 0}, {0, 7}, {0, -7}}) {
            chest(p[0], 15, p[1]);
            lamp(p[0] + (p[1] != 0 ? 2 : 0), 15, p[1] + (p[0] != 0 ? 2 : 0));
        }
        barrel(5, 25, 0);
        chest(-5, 25, 0);
        chest(0, 1, -2);
    }
}
