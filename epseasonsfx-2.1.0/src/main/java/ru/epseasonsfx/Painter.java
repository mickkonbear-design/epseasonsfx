package ru.epseasonsfx;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import sereneseasons.api.season.Season;
import sereneseasons.init.ModConfig;
import sereneseasons.season.SeasonHooks;

final class Painter {
    private static final int FLAGS = 50;
    private static final Block[] FLOWERS = {Blocks.DANDELION, Blocks.POPPY, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER};

    /** code = 100 + номер под-сезона (0..11). */
    static void paint(ServerLevel level, LevelChunk chunk, ChunkChanges data, int code) {
        revert(level, data);
        int sub = code - 100;
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                boolean inner = dx > 0 && dx < 15 && dz > 0 && dz < 15;
                column(level, data, sub / 3, sub % 3, x0 + dx, z0 + dz, inner);
            }
        }
        data.season = code;
        chunk.setUnsaved(true);
    }

    private static void revert(ServerLevel level, ChunkChanges data) {
        for (int i = data.list.size() - 1; i >= 0; i--) {
            ChunkChanges.Change c = data.list.get(i);
            BlockPos pos = BlockPos.of(c.pos());
            BlockState cur = level.getBlockState(pos);
            boolean ours = cur.is(c.now().getBlock()) || c.now().isAir() && cur.is(Blocks.SNOW);
            if (!ours) continue;
            if (!isPlant(c.was())) {
                level.setBlock(pos, c.was(), FLAGS);
            } else if (!c.was().hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                if (c.was().canSurvive(level, pos)) level.setBlock(pos, c.was(), FLAGS);
            } else if (c.was().getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
                BlockPos up = pos.above();
                BlockState top = level.getBlockState(up);
                if (c.was().canSurvive(level, pos) && (top.isAir() || top.is(Blocks.SNOW))) {
                    level.setBlock(pos, c.was(), FLAGS);
                    level.setBlock(up, c.was().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), FLAGS);
                }
            }
        }
        data.list.clear();
    }

    private static boolean isPlant(BlockState s) {
        if (s.is(BlockTags.LEAVES)) return false;
        return s.is(BlockTags.FLOWERS) || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS)
                || s.is(Blocks.FERN) || s.is(Blocks.LARGE_FERN);
    }

    private static void set(ServerLevel level, ChunkChanges data, BlockPos pos, BlockState now) {
        data.list.add(new ChunkChanges.Change(pos.asLong(), level.getBlockState(pos), now));
        level.setBlock(pos, now, FLAGS);
    }

    private static void column(ServerLevel level, ChunkChanges data, int season, int phase, int x, int z, boolean inner) {
        BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        BlockPos ground = pos.below();
        BlockState soil = level.getBlockState(ground);
        boolean grass = soil.is(Blocks.GRASS_BLOCK);

        if (season == 2) { // осень: увядание растёт по фазам
            wither(level, data, pos, new double[]{0.4, 0.7, 1.0}[phase]);
            if (grass && Config.LITTER.get() > 0) {
                double limit = new double[]{0.40, 0.54, 0.66}[phase] + (nearTree(level, x, z) ? 0.22 : 0.0);
                litter(level, data, ground, limit * Config.LITTER.get());
                if (phase > 0 && level.getBlockState(ground).is(Blocks.PODZOL) && level.getBlockState(pos).isAir()
                        && hash(x * 7, z * 11) < 0.06 && underTree(level, x, z)) {
                    Block shroom = hash(x, z * 13) < 0.7 ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM;
                    set(level, data, pos, shroom.defaultBlockState());
                }
            }
        } else if (season == 3) { // зима
            wither(level, data, pos, 1.0);
            boolean freezing = SeasonHooks.getBiomeTemperature(level, level.getBiome(pos), pos) < 0.15F;
            if (!freezing) {
                if (grass) litter(level, data, ground, 0.62);
                return;
            }
            if (soil.is(Blocks.WATER) && soil.getFluidState().is(Fluids.WATER)
                    && soil.getFluidState().isSource() && level.getBlockState(pos).isAir()
                    && (phase == 2 || nearShore(level, ground, phase == 0 ? 1 : 4))) {
                set(level, data, ground, Blocks.ICE.defaultBlockState());
            } else if (level.getBlockState(pos).isAir() && Blocks.SNOW.defaultBlockState().canSurvive(level, pos)
                    && (phase > 0 || mix(x, z, 9, 3) < 0.55)) {
                int layers = phase == 0 ? 1 : drift(level, x, pos.getY(), z);
                set(level, data, pos, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers));
            }
            BlockPos crown = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
            if (level.getBlockState(crown).is(Blocks.SNOW) && level.getBlockState(crown.below()).is(BlockTags.LEAVES)) {
                level.removeBlock(crown, false);
            }
        } else if (season == 0 && phase < 2 && thaw(level, data, pos, phase)) {
            return; // здесь ещё лежит снег
        } else if (season == 0 && grass && level.getBlockState(pos).isAir()) { // весна
            if (phase < 2 && inner && noise(x, z, 5) > (phase == 0 ? 0.75 : 0.82) && enclosed(level, ground)) {
                set(level, data, ground, Blocks.WATER.defaultBlockState());
            } else if (phase == 0) {
                litter(level, data, ground, 0.45);
            } else if (noise(x + 500, z - 500, 11) > 0.62 && hash(x * 3, z * 5) < (phase == 1 ? 0.05 : 0.12)) {
                BlockState flower = FLOWERS[(int) (noise(x, z, 24) * (FLOWERS.length - 0.01))].defaultBlockState();
                if (flower.canSurvive(level, pos)) set(level, data, pos, flower);
            }
        }
    }

    /** Координата внутри того же чанка: соседние чанки не подгружаем. */
    private static int clamp(int v, int origin) {
        return Math.max(origin & ~15, Math.min(origin | 15, v));
    }

    private static int height(ServerLevel level, int x, int z, int dx, int dz) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, clamp(x + dx, x), clamp(z + dz, z));
    }

    private static boolean underTree(ServerLevel level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        return level.getBlockState(new BlockPos(x, top - 1, z)).is(BlockTags.LEAVES);
    }

    private static boolean nearTree(ServerLevel level, int x, int z) {
        if (underTree(level, x, z)) return true;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (underTree(level, clamp(x + 2 * d.getStepX(), x), clamp(z + 2 * d.getStepZ(), z))) return true;
        }
        return false;
    }

    /** Больше снега в низинах и у стен, меньше на открытых буграх. */
    private static int drift(ServerLevel level, int x, int y, int z) {
        int sum = 0;
        boolean wall = false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            sum += height(level, x, z, 3 * d.getStepX(), 3 * d.getStepZ()) - y;
            wall |= height(level, x, z, d.getStepX(), d.getStepZ()) - y >= 2;
        }
        double layers = 1 + noise(x, z, 9) * 2 + Math.max(-1.0, sum / 4.0) + (wall ? 2 : 0);
        return Math.max(1, Math.min(Config.SNOW_MAX.get(), (int) Math.round(layers)));
    }

    /** Весной снег держится под деревьями, с северной стороны стен и (в начале) пятнами. */
    private static boolean thaw(ServerLevel level, ChunkChanges data, BlockPos pos, int phase) {
        float temp = level.getBiome(pos).value().getBaseTemperature();
        if (temp <= 0.8F) temp += ModConfig.seasons.getSeasonProperties(Season.SubSeason.MID_WINTER).biomeTempAdjustment();
        if (temp >= 0.15F || !level.getBlockState(pos).isAir()
                || !Blocks.SNOW.defaultBlockState().canSurvive(level, pos)) return false;
        int x = pos.getX(), z = pos.getZ();
        boolean shade = underTree(level, x, z) || height(level, x, z, 0, 1) - pos.getY() >= 2;
        double limit = phase == 0 ? (shade ? 0.75 : 0.42) : (shade ? 0.45 : 0.0);
        if (mix(x, z, 9, 3) >= limit) return false;
        set(level, data, pos, Blocks.SNOW.defaultBlockState());
        return true;
    }

    private static boolean nearShore(ServerLevel level, BlockPos water, int dist) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i <= dist; i++) {
                BlockPos p = new BlockPos(clamp(water.getX() + i * d.getStepX(), water.getX()), water.getY(),
                        clamp(water.getZ() + i * d.getStepZ(), water.getZ()));
                BlockState s = level.getBlockState(p);
                if (!s.isAir() && s.getFluidState().isEmpty() && !s.is(Blocks.ICE)) return true;
            }
        }
        return false;
    }

    private static boolean enclosed(ServerLevel level, BlockPos ground) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos side = ground.relative(d);
            if (!level.getBlockState(side).isFaceSturdy(level, side, d.getOpposite())) return false;
        }
        return true;
    }

    private static void wither(ServerLevel level, ChunkChanges data, BlockPos pos, double chance) {
        BlockState at = level.getBlockState(pos);
        if (!isPlant(at) || hash(pos.getX(), pos.getZ()) > chance) return;
        if (at.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && level.getBlockState(pos.above()).is(at.getBlock())) {
            set(level, data, pos.above(), Blocks.AIR.defaultBlockState());
        }
        set(level, data, pos, Blocks.AIR.defaultBlockState());
    }

    /** Чем больше limit, тем большая часть травы покрыта опадом. */
    private static void litter(ServerLevel level, ChunkChanges data, BlockPos ground, double limit) {
        int x = ground.getX(), z = ground.getZ();
        if (mix(x, z, 9, 3) >= limit) return;
        double kind = mix(x + 1000, z + 1000, 6, 2);
        Block block = kind < 0.52 ? Blocks.PODZOL : kind < 0.66 ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT;
        set(level, data, ground, block.defaultBlockState());
    }

    /** Крупный шум + мелкий + зерно: рваные края вместо ровных пятен. */
    private static double mix(int x, int z, int big, int small) {
        return 0.65 * noise(x, z, big) + 0.2 * noise(x, z, small) + 0.15 * hash(x, z);
    }

    private static double noise(int x, int z, int size) {
        int cx = Math.floorDiv(x, size), cz = Math.floorDiv(z, size);
        double fx = (double) Math.floorMod(x, size) / size;
        double fz = (double) Math.floorMod(z, size) / size;
        double a = hash(cx, cz) + (hash(cx + 1, cz) - hash(cx, cz)) * fx;
        double b = hash(cx, cz + 1) + (hash(cx + 1, cz + 1) - hash(cx, cz + 1)) * fx;
        return a + (b - a) * fz;
    }

    private static double hash(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
    }
}
