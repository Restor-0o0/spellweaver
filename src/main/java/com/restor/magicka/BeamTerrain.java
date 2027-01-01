package com.restor.magicka;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Block and fluid reactions along beam impact paths. */
public final class BeamTerrain {
    private static final Block[] FLOWERS = {
        Blocks.SHORT_GRASS,
        Blocks.FERN,
        Blocks.DANDELION,
        Blocks.POPPY,
        Blocks.CORNFLOWER,
        Blocks.OXEYE_DAISY,
        Blocks.AZURE_BLUET,
        Blocks.ALLIUM,
        Blocks.LILY_OF_THE_VALLEY
    };
    private static final int MAX_TREE_HEIGHT = 32,
            TREE_CHARGE = 12,
            GROW_REACTS = 2,
            MAX_CANOPY_WIDTH = 8,
            WATER_EVERY = 8,
            WATER_RADIUS = 2;

    private record Spot(ResourceKey<Level> dimension, BlockPos pos) {}

    private static final int[][] BRANCH_DIRS = {
        {1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}
    };

    private static final class TreeState {
        int width, steps, trunk, branches;
        boolean wide;
        final List<BlockPos> tips = new ArrayList<>();
    }

    private record Trail(ResourceKey<Level> dimension, Vec3 end, long time) {}

    private static final Map<Spot, Integer> LIFE_CHARGE = new HashMap<>(),
            SNOW_MOUND = new HashMap<>(),
            WATER_POOL = new HashMap<>();
    private static final Map<Spot, TreeState> TREES = new HashMap<>();
    private static final Map<UUID, Trail> TRAILS = new HashMap<>();

    public static void react(ServerPlayer p, SpellDefinition s, Vec3 point) {
        react(p, s, point, true, false);
    }

    public static void stream(ServerPlayer p, SpellDefinition s, Vec3 point, boolean complete) {
        react(p, s, point, complete, true);
    }

    private static void react(
            ServerPlayer p, SpellDefinition s, Vec3 point, boolean complete, boolean trail) {
        if (!MagicConfig.TERRAIN_DAMAGE.get()) return;
        ServerLevel level = p.serverLevel();
        if (!level.hasChunkAt(BlockPos.containing(point))) return;
        SpellFormula f = s.formula();
        if (trail) {
            trail(p, level, s, point);
            if (f.magma() > 0) magmaStream(p, s, point);
        }
        if (f.death() > 0)
            apply(level, p, point, 1, 6, (pos, state) -> decay(level, p, pos, state));
        if (f.magma() > 0)
            apply(level, p, point, 1, 14, (pos, state) -> magma(level, p, pos, state));
        if (f.life() > 0) {
            if (complete) life(level, p, point);
            else apply(level, p, point, 1, 2, (pos, state) -> grow(level, p, pos, state));
        }
        if (f.water() > 0) {
            apply(level, p, point, 1, 12, (pos, state) -> quench(level, p, pos, state));
            if (complete) hydrate(level, p, point);
        }
        if (f.cold() > 0 || f.ice() > 0) {
            apply(level, p, point, 1, 14, (pos, state) -> freeze(level, p, pos, state));
            snowPatch(level, p, point, 9);
            if (complete) mound(level, p, point);
        }
    }

    private static void trail(ServerPlayer p, ServerLevel level, SpellDefinition s, Vec3 point) {
        SpellFormula f = s.formula();
        long now = level.getGameTime();
        Trail previous = TRAILS.put(p.getUUID(), new Trail(level.dimension(), point, now));
        if (TRAILS.size() > 2048) TRAILS.clear();
        if (previous == null
                || !previous.dimension().equals(level.dimension())
                || now - previous.time() > 4) return;
        Vec3 from = previous.end();
        double distance = from.distanceTo(point);
        if (distance < .5 || distance > 96) return;
        int steps = Math.min(64, (int) Math.ceil(distance / .8));
        for (int i = 1; i < steps; i++) {
            Vec3 sample = from.lerp(point, i / (double) steps);
            if (!level.hasChunkAt(BlockPos.containing(sample))) continue;
            if (f.death() > 0)
                apply(level, p, sample, 1, 2, (pos, state) -> decay(level, p, pos, state));
            if (f.life() > 0)
                apply(level, p, sample, 1, 1, (pos, state) -> grow(level, p, pos, state));
            if (f.water() > 0)
                apply(level, p, sample, 1, 2, (pos, state) -> quench(level, p, pos, state));
            if (f.magma() > 0)
                apply(level, p, sample, 1, 4, (pos, state) -> magma(level, p, pos, state));
            if (f.magma() > 0) magmaStream(p, s, sample);
            if (f.cold() > 0 || f.ice() > 0)
                apply(level, p, sample, 1, 2, (pos, state) -> freeze(level, p, pos, state));
            if (f.cold() > 0 || f.ice() > 0) snowPatch(level, p, sample, 4);
        }
    }

    private static void magmaStream(ServerPlayer p,SpellDefinition s,Vec3 point) {
        if(!s.source().has("fusion")||FusionRules.terrainReaction(s.formula())!=FusionRules.TerrainReaction.MAGMA) return;
        double radius=FusionRules.magmaRadius(s);
        WorldMagic.magmaGround(p,point,radius,120);
    }

    private interface Rule {
        boolean apply(BlockPos pos, BlockState state);
    }

    private static void apply(
            ServerLevel level, ServerPlayer p, Vec3 point, int radius, int budget, Rule rule) {
        BlockPos center = BlockPos.containing(point);
        int edits = 0;
        for (BlockPos pos : cube(center, radius)) {
            if (edits >= budget) break;
            if (!level.hasChunkAt(pos) || !WorldPlacement.allowed(p, pos)) continue;
            if (rule.apply(pos, level.getBlockState(pos))) edits++;
        }
    }

    private static final int[] CUBE_1 = cubeOffsets(1), CUBE_2 = cubeOffsets(2);

    private static List<BlockPos> cube(BlockPos center, int radius) {
        int[] offsets = radius == 1 ? CUBE_1 : radius == 2 ? CUBE_2 : cubeOffsets(radius);
        List<BlockPos> positions = new ArrayList<>(offsets.length / 3);
        for (int i = 0; i < offsets.length; i += 3)
            positions.add(center.offset(offsets[i], offsets[i + 1], offsets[i + 2]));
        return positions;
    }

    private static int[] cubeOffsets(int radius) {
        List<int[]> offsets = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    offsets.add(new int[] {dx, dy, dz});
                }
            }
        }
        offsets.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1] + o[2] * o[2]));
        int[] result = new int[offsets.size() * 3];
        for (int i = 0; i < offsets.size(); i++) {
            int[] o = offsets.get(i);
            result[i * 3] = o[0];
            result[i * 3 + 1] = o[1];
            result[i * 3 + 2] = o[2];
        }
        return result;
    }

    private static boolean magma(ServerLevel level, ServerPlayer p, BlockPos pos, BlockState state) {
        if (state.getBlock() != Blocks.WATER || !state.getFluidState().is(FluidTags.WATER))
            return false;
        level.setBlock(
                pos,
                Blocks.STONE.defaultBlockState(),
                net.minecraft.world.level.block.Block.UPDATE_ALL);
        level.sendParticles(
                ParticleTypes.LARGE_SMOKE,
                pos.getX() + .5,
                pos.getY() + .8,
                pos.getZ() + .5,
                4,
                .25,
                .2,
                .25,
                .01);
        return true;
    }
    private static boolean decay(
            ServerLevel level, ServerPlayer p, BlockPos pos, BlockState state) {
        if (state.isAir()) return false;
        BlockState result = null;
        if (state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.MYCELIUM)
                || state.is(Blocks.PODZOL)
                || state.is(Blocks.MOSS_BLOCK)
                || state.is(Blocks.DIRT_PATH)
                || state.is(Blocks.FARMLAND)) result = Blocks.DIRT.defaultBlockState();
        else if (state.getBlock() instanceof LeavesBlock
                || state.is(Blocks.VINE)
                || state.is(Blocks.GLOW_LICHEN)
                || state.is(Blocks.HANGING_ROOTS)
                || state.is(Blocks.MOSS_CARPET)
                || state.is(Blocks.BIG_DRIPLEAF)
                || state.is(Blocks.SMALL_DRIPLEAF)
                || state.is(Blocks.CACTUS)
                || state.is(Blocks.SUGAR_CANE)) result = Blocks.AIR.defaultBlockState();
        else if (state.getBlock() instanceof BushBlock) result = Blocks.AIR.defaultBlockState();
        if (result == null || !WorldMagic.replace(p, pos, result)) return false;
        if (result.isAir())
            level.sendParticles(
                    ParticleTypes.SMOKE,
                    pos.getX() + .5,
                    pos.getY() + .4,
                    pos.getZ() + .5,
                    3,
                    .2,
                    .2,
                    .2,
                    .01);
        return true;
    }

    private static void life(ServerLevel level, ServerPlayer p, Vec3 point) {
        BlockPos center = BlockPos.containing(point), log = null, sapling = null;
        boolean foliage = false;
        for (BlockPos pos : cube(center, 2)) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.LOGS)) {
                log = pos;
                break;
            }
            if (state.getBlock() instanceof LeavesBlock) foliage = true;
            if (sapling == null && state.getBlock() instanceof SaplingBlock) sapling = pos;
        }
        if (log == null && foliage) {
            search:
            for (int dx = -10; dx <= 10; dx++)
                for (int dy = -10; dy <= 10; dy++)
                    for (int dz = -10; dz <= 10; dz++) {
                        BlockPos candidate = center.offset(dx, dy, dz);
                        if (level.getBlockState(candidate).is(BlockTags.LOGS)) {
                            log = candidate;
                            break search;
                        }
                    }
        }
        if (log != null) growTree(level, p, log);
        else if (sapling != null) sproutSapling(level, p, sapling);
        else chargeTree(level, p, center);
        apply(level, p, point, 2, 6, (pos, state) -> grow(level, p, pos, state));
    }

    private static void chargeTree(ServerLevel level, ServerPlayer p, BlockPos center) {
        BlockPos ground = null;
        for (int dy = 1; dy >= -3; dy--) {
            BlockPos pos = center.offset(0, dy, 0);
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.DIRT)
                    || state.is(Blocks.SAND)
                    || state.is(Blocks.RED_SAND)
                    || state.is(Blocks.GRAVEL)
                    || state.is(Blocks.MOSS_BLOCK)) {
                ground = pos;
                break;
            }
        }
        if (ground == null) return;
        Spot spot = new Spot(level.dimension(), ground.immutable());
        int count = LIFE_CHARGE.merge(spot, 1, Integer::sum);
        if (LIFE_CHARGE.size() > 2048) LIFE_CHARGE.clear();
        if (count < TREE_CHARGE) return;
        LIFE_CHARGE.remove(spot);
        BlockPos above = ground.above();
        BlockState at = level.getBlockState(above);
        if ((at.isAir() || at.canBeReplaced() || at.getBlock() instanceof BushBlock)
                && WorldPlacement.allowed(p, above)) {
            if (WorldMagic.replace(p, above, Blocks.OAK_SAPLING.defaultBlockState()))
                level.sendParticles(
                        ParticleTypes.HAPPY_VILLAGER,
                        above.getX() + .5,
                        above.getY() + .4,
                        above.getZ() + .5,
                        8,
                        .3,
                        .3,
                        .3,
                        0);
        }
    }

    private static void sproutSapling(ServerLevel level, ServerPlayer p, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof SaplingBlock)) return;
        Block log = logFor(state.getBlock());
        if (!WorldMagic.replace(p, pos, log.defaultBlockState())) return;
        Spot key = new Spot(level.dimension(), pos.immutable());
        TreeState fresh = new TreeState();
        fresh.width = 2;
        if (TREES.size() > 2048) TREES.clear();
        TREES.put(key, fresh);
        level.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                pos.getX() + .5,
                pos.getY() + .5,
                pos.getZ() + .5,
                12,
                .4,
                .5,
                .4,
                0);
    }

    private static List<BlockPos> treeLogs(ServerLevel level, BlockPos from) {
        List<BlockPos> logs = new ArrayList<>();
        if (!level.getBlockState(from).is(BlockTags.LOGS)) return logs;
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        queue.add(from.immutable());
        seen.add(from.immutable());
        while (!queue.isEmpty() && logs.size() < 4096) {
            BlockPos pos = queue.poll();
            if (!level.getBlockState(pos).is(BlockTags.LOGS)) continue;
            logs.add(pos);
            for (Direction dir : Direction.values()) {
                BlockPos next = pos.relative(dir);
                if (seen.add(next)) queue.add(next);
            }
        }
        return logs;
    }

    private static void growTree(ServerLevel level, ServerPlayer p, BlockPos from) {
        List<BlockPos> logs = treeLogs(level, from);
        if (logs.isEmpty()) return;
        int minY = Integer.MAX_VALUE,
                maxY = Integer.MIN_VALUE,
                bx0 = Integer.MAX_VALUE,
                bx1 = Integer.MIN_VALUE,
                bz0 = Integer.MAX_VALUE,
                bz1 = Integer.MIN_VALUE;
        for (BlockPos pos : logs) {
            minY = Math.min(minY, pos.getY());
            maxY = Math.max(maxY, pos.getY());
            if (pos.getY() == minY) {
                bx0 = Math.min(bx0, pos.getX());
                bx1 = Math.max(bx1, pos.getX());
                bz0 = Math.min(bz0, pos.getZ());
                bz1 = Math.max(bz1, pos.getZ());
            }
        }
        int cx = (bx0 + bx1) / 2, cz = (bz0 + bz1) / 2;
        BlockPos bottom = new BlockPos(cx, minY, cz);
        BlockPos top = null;
        double closest = Double.MAX_VALUE;
        for (BlockPos pos : logs) {
            if (pos.getY() != maxY) continue;
            double dx = pos.getX() - cx, dz = pos.getZ() - cz, d = dx * dx + dz * dz;
            if (d < closest) {
                closest = d;
                top = pos;
            }
        }
        if (top == null) top = logs.getFirst();
        int height = maxY - minY + 1;
        Block logBlock = level.getBlockState(top).getBlock();
        BlockState logState = level.getBlockState(top);
        Spot key = new Spot(level.dimension(), bottom);
        TreeState state = TREES.get(key);
        if (state == null) {
            state = new TreeState();
            state.width = Math.min(MAX_CANOPY_WIDTH, Math.max(2, 1 + height / 3));
            state.steps = 1;
            state.wide = false;
            if (TREES.size() > 2048) TREES.clear();
            TREES.put(key, state);
            canopy(level, p, top, bottom, state.width, leavesFor(logBlock));
            return;
        }
        state.steps++;
        if (state.steps % GROW_REACTS != 0) return;
        boolean grew = false;
        int cap = Math.min(MAX_CANOPY_WIDTH, 2 + height / 3);
        if (state.trunk == 0 && height >= 8) {
            state.trunk = 1;
            thickenTrunk(level, p, bottom, top, logState);
            grew = true;
        } else if (state.wide) {
            if (state.width < cap) {
                state.width++;
                grew = true;
            }
            state.wide = false;
        } else {
            if (height < MAX_TREE_HEIGHT) {
                BlockPos above = top.above();
                BlockState at = level.getBlockState(above);
                if (at.isAir()
                        || at.getBlock() instanceof LeavesBlock
                        || at.getBlock() instanceof BushBlock) {
                    int radius = state.trunk;
                    boolean placed = false;
                    for (int dx = -radius; dx <= radius; dx++)
                        for (int dz = -radius; dz <= radius; dz++) {
                            BlockPos pos = above.offset(dx, 0, dz);
                            BlockState current = level.getBlockState(pos);
                            if (!(current.isAir()
                                    || current.getBlock() instanceof LeavesBlock
                                    || current.getBlock() instanceof BushBlock)) continue;
                            if (!WorldPlacement.allowed(p, pos)) continue;
                            if (WorldMagic.replace(p, pos, logState)) placed = true;
                        }
                    if (placed) {
                        top = above;
                        height++;
                        grew = true;
                        level.sendParticles(
                                ParticleTypes.HAPPY_VILLAGER,
                                top.getX() + .5,
                                top.getY() + .4,
                                top.getZ() + .5,
                                4,
                                .3,
                                .2,
                                .3,
                                0);
                    }
                }
            }
            state.wide = true;
        }
        if (grew) {
            Block leaves = leavesFor(logBlock);
            canopy(level, p, top, bottom, state.width, leaves);
            int actions = state.steps / GROW_REACTS;
            if (actions % 4 == 0 && height >= 9)
                branch(level, p, top, bottom, state, logState, leaves);
            prune(level, p, top, bottom, state.width, state.tips);
        }
    }

    private static void branch(
            ServerLevel level,
            ServerPlayer p,
            BlockPos top,
            BlockPos bottom,
            TreeState state,
            BlockState logState,
            Block leaves) {
        int[] dir = BRANCH_DIRS[state.branches % BRANCH_DIRS.length];
        int sx = dir[0], sz = dir[1], height = top.getY() - bottom.getY() + 1;
        int shift = state.branches % 4;
        int baseY =
                bottom.getY()
                        + Math.max(4, Math.min(height - 3, (int) (height * (.45 + .06 * shift))));
        int length = 4 + (height >= 16 ? 1 : 0) + (height >= 26 ? 1 : 0);
        BlockPos lastLog = null, previousLog = null;
        int placed = 0;
        for (int t = 1; t <= length; t++) {
            int ox = sx == 0 || sz == 0 ? sx * t : sx * ((t + 1) / 2);
            int oz = sx == 0 || sz == 0 ? sz * t : sz * (t / 2);
            int y = baseY + (t >= 2 ? t / 3 : 0);
            if (y > top.getY()) break;
            BlockPos pos = new BlockPos(top.getX() + ox, y, top.getZ() + oz);
            BlockState current = level.getBlockState(pos);
            if (current.is(BlockTags.LOGS)) continue;
            if (!(current.isAir()
                    || current.getBlock() instanceof LeavesBlock
                    || current.getBlock() instanceof BushBlock
                    || current.canBeReplaced())) break;
            if (!WorldPlacement.allowed(p, pos)) break;
            if (!WorldMagic.replace(p, pos, logState)) break;
            if (placed > 0) previousLog = lastLog;
            lastLog = pos;
            placed++;
        }
        if (lastLog == null || placed < 2) return;
        state.branches++;
        state.tips.add(lastLog.immutable());
        if (previousLog != null) state.tips.add(previousLog.immutable());
        BlockState leafState = leavesState(leaves);
        leafCluster(level, p, lastLog, leafState, 2);
        if (previousLog != null) leafCluster(level, p, previousLog, leafState, 1);
        level.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                lastLog.getX() + .5,
                lastLog.getY() + .5,
                lastLog.getZ() + .5,
                5,
                .3,
                .3,
                .3,
                0);
    }

    private static void leafCluster(
            ServerLevel level, ServerPlayer p, BlockPos center, BlockState leafState, int radius) {
        int outer = radius;
        for (int dx = -outer; dx <= outer; dx++)
            for (int dy = -Math.max(1, outer - 1); dy <= Math.max(1, outer - 1); dy++)
                for (int dz = -outer; dz <= outer; dz++) {
                    double dist = Math.sqrt(dx * dx + dy * dy * .6 + dz * dz);
                    if (dist > outer + .25) continue;
                    if (dist > outer - .35 && level.random.nextInt(4) == 0) continue;
                    BlockPos pos = center.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(pos);
                    if (!(state.isAir() || state.getBlock() instanceof BushBlock)) continue;
                    if (!WorldPlacement.allowed(p, pos)) continue;
                    WorldMagic.replace(p, pos, leafState);
                }
    }

    private static void thickenTrunk(
            ServerLevel level, ServerPlayer p, BlockPos bottom, BlockPos top, BlockState logState) {
        for (int y = bottom.getY(); y <= top.getY(); y++)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    BlockPos pos = new BlockPos(top.getX() + dx, y, top.getZ() + dz);
                    BlockState current = level.getBlockState(pos);
                    if (current.is(BlockTags.LOGS)) continue;
                    if (!(current.isAir()
                            || current.getBlock() instanceof LeavesBlock
                            || current.getBlock() instanceof BushBlock)) continue;
                    if (!WorldPlacement.allowed(p, pos)) continue;
                    if (WorldMagic.replace(p, pos, logState))
                        level.sendParticles(
                                ParticleTypes.HAPPY_VILLAGER,
                                pos.getX() + .5,
                                pos.getY() + .5,
                                pos.getZ() + .5,
                                2,
                                .2,
                                .2,
                                .2,
                                0);
                }
    }

    private static BlockState leavesState(Block leaves) {
        return leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    private static void canopy(
            ServerLevel level,
            ServerPlayer p,
            BlockPos top,
            BlockPos bottom,
            int width,
            Block leaves) {
        BlockState leafState = leavesState(leaves);
        int layers = Math.min(9, Math.max(3, width + 2));
        for (int u = 0; u < layers; u++) {
            int y = top.getY() + 1 - u;
            if (y < bottom.getY()) break;
            double f = Math.sin(Math.PI * (u + 1.0) / (layers + 1.0));
            double rad = width * Math.max(.42, f);
            int outer = (int) Math.ceil(rad);
            for (int dx = -outer; dx <= outer; dx++)
                for (int dz = -outer; dz <= outer; dz++) {
                    if (Math.sqrt(dx * dx + dz * dz) > rad) continue;
                    BlockPos leaf = new BlockPos(top.getX() + dx, y, top.getZ() + dz);
                    BlockState state = level.getBlockState(leaf);
                    if (!(state.isAir() || state.getBlock() instanceof BushBlock)) continue;
                    if (!WorldPlacement.allowed(p, leaf)) continue;
                    WorldMagic.replace(p, leaf, leafState);
                }
        }
    }

    private static void prune(
            ServerLevel level,
            ServerPlayer p,
            BlockPos top,
            BlockPos bottom,
            int width,
            List<BlockPos> tips) {
        int layers = Math.min(9, Math.max(3, width + 2));
        int crownBottom = top.getY() + 1 - (layers - 1);
        if (crownBottom <= bottom.getY()) return;
        int outer = width + 1;
        for (int dx = -outer; dx <= outer; dx++)
            for (int dz = -outer; dz <= outer; dz++) {
                if (dx * dx + dz * dz > outer * outer) continue;
                for (int y = bottom.getY(); y < crownBottom; y++) {
                    BlockPos pos = new BlockPos(top.getX() + dx, y, top.getZ() + dz);
                    if (!(level.getBlockState(pos).getBlock() instanceof LeavesBlock)) continue;
                    boolean protectedTip = false;
                    for (BlockPos tip : tips)
                        if (tip.distSqr(pos) <= 9) {
                            protectedTip = true;
                            break;
                        }
                    if (protectedTip) continue;
                    WorldMagic.replace(p, pos, Blocks.AIR.defaultBlockState());
                }
            }
    }

    private static Block logFor(Block sapling) {
        if (sapling == Blocks.SPRUCE_SAPLING) return Blocks.SPRUCE_LOG;
        if (sapling == Blocks.BIRCH_SAPLING) return Blocks.BIRCH_LOG;
        if (sapling == Blocks.JUNGLE_SAPLING) return Blocks.JUNGLE_LOG;
        if (sapling == Blocks.ACACIA_SAPLING) return Blocks.ACACIA_LOG;
        if (sapling == Blocks.DARK_OAK_SAPLING) return Blocks.DARK_OAK_LOG;
        if (sapling == Blocks.CHERRY_SAPLING) return Blocks.CHERRY_LOG;
        if (sapling == Blocks.MANGROVE_PROPAGULE) return Blocks.MANGROVE_LOG;
        return Blocks.OAK_LOG;
    }

    private static Block leavesFor(Block log) {
        if (log == Blocks.SPRUCE_LOG
                || log == Blocks.SPRUCE_WOOD
                || log == Blocks.STRIPPED_SPRUCE_LOG
                || log == Blocks.STRIPPED_SPRUCE_WOOD) return Blocks.SPRUCE_LEAVES;
        if (log == Blocks.BIRCH_LOG
                || log == Blocks.BIRCH_WOOD
                || log == Blocks.STRIPPED_BIRCH_LOG
                || log == Blocks.STRIPPED_BIRCH_WOOD) return Blocks.BIRCH_LEAVES;
        if (log == Blocks.JUNGLE_LOG
                || log == Blocks.JUNGLE_WOOD
                || log == Blocks.STRIPPED_JUNGLE_LOG
                || log == Blocks.STRIPPED_JUNGLE_WOOD) return Blocks.JUNGLE_LEAVES;
        if (log == Blocks.ACACIA_LOG
                || log == Blocks.ACACIA_WOOD
                || log == Blocks.STRIPPED_ACACIA_LOG
                || log == Blocks.STRIPPED_ACACIA_WOOD) return Blocks.ACACIA_LEAVES;
        if (log == Blocks.DARK_OAK_LOG
                || log == Blocks.DARK_OAK_WOOD
                || log == Blocks.STRIPPED_DARK_OAK_LOG
                || log == Blocks.STRIPPED_DARK_OAK_WOOD) return Blocks.DARK_OAK_LEAVES;
        if (log == Blocks.CHERRY_LOG
                || log == Blocks.CHERRY_WOOD
                || log == Blocks.STRIPPED_CHERRY_LOG
                || log == Blocks.STRIPPED_CHERRY_WOOD) return Blocks.CHERRY_LEAVES;
        if (log == Blocks.MANGROVE_LOG
                || log == Blocks.MANGROVE_WOOD
                || log == Blocks.STRIPPED_MANGROVE_LOG
                || log == Blocks.STRIPPED_MANGROVE_WOOD) return Blocks.MANGROVE_LEAVES;
        return Blocks.OAK_LEAVES;
    }

    private static boolean grow(ServerLevel level, ServerPlayer p, BlockPos pos, BlockState state) {
        if (state.isAir()) {
            BlockState below = level.getBlockState(pos.below());
            return (below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.DIRT)) && sprout(level, p, pos);
        }
        if (state.is(BlockTags.LOGS)
                || state.getBlock() instanceof SaplingBlock
                || state.getBlock() instanceof LeavesBlock) return false;
        BlockState result = null;
        if (state.is(Blocks.DIRT)
                || state.is(Blocks.COARSE_DIRT)
                || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.SAND)
                || state.is(Blocks.RED_SAND)
                || state.is(Blocks.GRAVEL)) result = Blocks.GRASS_BLOCK.defaultBlockState();
        else if (state.is(Blocks.STONE)
                || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.STONE_STAIRS)
                || state.is(Blocks.COBBLESTONE_STAIRS))
            result = Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        else if (state.is(Blocks.STONE_BRICKS))
            result = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        else if (state.is(Blocks.DEAD_BUSH)) result = Blocks.SHORT_GRASS.defaultBlockState();
        if (result != null) {
            if (!WorldMagic.replace(p, pos, result)) return false;
            level.sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    pos.getX() + .5,
                    pos.getY() + 1,
                    pos.getZ() + .5,
                    4,
                    .3,
                    .2,
                    .3,
                    0);
            if (result.is(Blocks.GRASS_BLOCK)) sprout(level, p, pos.above());
            return true;
        }
        if (state.getBlock() instanceof BonemealableBlock growable
                && growable.isValidBonemealTarget(level, pos, state)) {
            growable.performBonemeal(level, level.random, pos, state);
            return true;
        }
        return false;
    }

    private static boolean sprout(ServerLevel level, ServerPlayer p, BlockPos pos) {
        if (!level.isEmptyBlock(pos) || !WorldPlacement.allowed(p, pos)) return false;
        BlockState plant = FLOWERS[level.random.nextInt(FLOWERS.length)].defaultBlockState();
        if (!plant.canSurvive(level, pos)) return false;
        if (!WorldMagic.replace(p, pos, plant)) return false;
        level.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                pos.getX() + .5,
                pos.getY() + .4,
                pos.getZ() + .5,
                3,
                .25,
                .2,
                .25,
                0);
        return true;
    }

    private static boolean quench(
            ServerLevel level, ServerPlayer p, BlockPos pos, BlockState state) {
        if (state.is(MagicBlocks.MAGMA_PUDDLE.get())) {
            if (!WorldPlacement.destroy(p, pos)) return false;
            level.setBlockAndUpdate(pos, Blocks.COBBLESTONE.defaultBlockState());
            level.playSound(
                    null,
                    pos,
                    net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH,
                    net.minecraft.sounds.SoundSource.BLOCKS,
                    .45f,
                    1.2f);
            level.sendParticles(
                    ParticleTypes.CLOUD,
                    pos.getX() + .5,
                    pos.getY() + .4,
                    pos.getZ() + .5,
                    6,
                    .3,
                    .2,
                    .3,
                    .02);
            return true;
        }
        if (state.is(Blocks.LAVA) || state.getFluidState().is(FluidTags.LAVA)) {
            if (!WorldMagic.replace(p, pos, Blocks.OBSIDIAN.defaultBlockState())) return false;
            level.playSound(
                    null,
                    pos,
                    net.minecraft.sounds.SoundEvents.LAVA_EXTINGUISH,
                    net.minecraft.sounds.SoundSource.BLOCKS,
                    .5f,
                    1.1f);
            level.sendParticles(
                    ParticleTypes.LARGE_SMOKE,
                    pos.getX() + .5,
                    pos.getY() + .6,
                    pos.getZ() + .5,
                    8,
                    .3,
                    .3,
                    .3,
                    .02);
            return true;
        }
        return false;
    }

    private static void hydrate(ServerLevel level, ServerPlayer p, Vec3 point) {
        Vec3 toward = p.getEyePosition().subtract(point);
        if (toward.lengthSqr() < 1e-6) toward = p.getLookAngle();
        toward = toward.normalize();
        BlockPos anchor = null, preferred = BlockPos.containing(point.subtract(toward.scale(.25)));
        if (waterSolid(level, preferred)) anchor = preferred;
        else {
            double best = Double.MAX_VALUE;
            for (BlockPos pos : cube(BlockPos.containing(point), 1)) {
                if (!waterSolid(level, pos)) continue;
                double distance = pos.getCenter().distanceToSqr(point.subtract(toward.scale(.25)));
                if (distance < best) {
                    best = distance;
                    anchor = pos;
                }
            }
        }
        if (anchor == null) return;
        Spot key = new Spot(level.dimension(), anchor.immutable());
        int count = WATER_POOL.merge(key, 1, Integer::sum);
        if (WATER_POOL.size() > 2048) WATER_POOL.clear();
        if (count % WATER_EVERY != 0) return;
        Vec3 face = point.add(toward.scale(.2));
        BlockPos target = waterCell(level, BlockPos.containing(face), face);
        if (target == null || !WorldMagic.replace(p, target, Blocks.WATER.defaultBlockState()))
            return;
        level.sendParticles(
                ParticleTypes.SPLASH,
                target.getX() + .5,
                target.getY() + .6,
                target.getZ() + .5,
                10,
                .3,
                .25,
                .3,
                .08);
        level.sendParticles(
                ParticleTypes.FALLING_WATER,
                target.getX() + .5,
                target.getY() + 1,
                target.getZ() + .5,
                4,
                .2,
                .3,
                .2,
                0);
        level.playSound(
                null,
                target,
                net.minecraft.sounds.SoundEvents.BUCKET_EMPTY,
                net.minecraft.sounds.SoundSource.PLAYERS,
                .28f,
                1.5f);
    }

    private static boolean waterSolid(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && state.getFluidState().isEmpty() && !state.canBeReplaced();
    }

    private static boolean waterOpen(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getFluidState().isEmpty()
                && (state.isAir() || state.canBeReplaced())
                && !level.getBlockState(pos.below()).getFluidState().is(FluidTags.WATER);
    }

    private static boolean waterAdjacent(ServerLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            BlockState state = level.getBlockState(neighbor);
            if (state.getFluidState().is(FluidTags.WATER) || waterSolid(level, neighbor))
                return true;
        }
        return false;
    }

    private static BlockPos waterCell(ServerLevel level, BlockPos center, Vec3 face) {
        BlockPos best = null;
        double score = Double.MAX_VALUE;
        for (BlockPos pos : cube(center, WATER_RADIUS)) {
            if (!waterOpen(level, pos) || !waterAdjacent(level, pos)) continue;
            double dx = pos.getX() + .5 - face.x,
                    dy = pos.getY() + .5 - face.y,
                    dz = pos.getZ() + .5 - face.z;
            double value = dx * dx + dz * dz + dy * dy * 4;
            if (value < score) {
                score = value;
                best = pos;
            }
        }
        return best;
    }

    private static boolean freeze(
            ServerLevel level, ServerPlayer p, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof FireBlock || state.is(Blocks.SOUL_FIRE))
            return WorldMagic.replace(p, pos, Blocks.AIR.defaultBlockState());
        if (state.is(Blocks.WATER)
                || state.getFluidState().is(FluidTags.WATER)
                        && state.getBlock() instanceof LiquidBlock) {
            BlockState ice =
                    level.random.nextInt(4) == 0
                            ? Blocks.PACKED_ICE.defaultBlockState()
                            : Blocks.ICE.defaultBlockState();
            return WorldMagic.replace(p, pos, ice);
        }
        return false;
    }

    private static void snowPatch(ServerLevel level,ServerPlayer p,Vec3 point,int budget) {
        BlockPos center=moundGround(level,BlockPos.containing(point));
        if(center==null) return;
        int edits=0;
        int[][] offsets={{0,0},{-1,0},{1,0},{0,-1},{0,1},{-1,-1},{1,-1},{-1,1},{1,1}};
        for(int[] offset:offsets) {
            int dx=offset[0],dz=offset[1];
            if(edits>=budget) return;
            BlockPos base=moundGround(level,center.offset(dx,0,dz));
            if(base==null) continue;
            BlockPos cursor=base.above();
            for(int k=0;k<8 && level.getBlockState(cursor).is(Blocks.SNOW_BLOCK);k++) cursor=cursor.above();
            BlockState current=level.getBlockState(cursor);
            if(current.getBlock() instanceof SnowLayerBlock) {
                int layers=current.getValue(SnowLayerBlock.LAYERS);
                if(layers<8 && WorldMagic.replace(p,cursor,current.setValue(SnowLayerBlock.LAYERS,layers+1))) edits++;
                continue;
            }
            if(!(current.isAir()||current.getBlock() instanceof BushBlock||current.canBeReplaced())||!current.getFluidState().isEmpty()) continue;
            BlockState below=level.getBlockState(cursor.below());
            if(!(below.isFaceSturdy(level,cursor.below(),Direction.UP)||below.is(Blocks.SNOW_BLOCK))) continue;
            BlockState snow=Blocks.SNOW.defaultBlockState();
            if(snow.canSurvive(level,cursor)&&WorldMagic.replace(p,cursor,snow)) edits++;
        }
    }
    private static void mound(ServerLevel level, ServerPlayer p, Vec3 point) {
        BlockPos hit = moundGround(level, BlockPos.containing(point));
        if (hit == null) return;
        Spot key = new Spot(level.dimension(), hit.immutable());
        int count = SNOW_MOUND.merge(key, 1, Integer::sum);
        if (SNOW_MOUND.size() > 2048) SNOW_MOUND.clear();
        BlockPos base = key.pos();
        double height = Math.min(10.0, .5 + .25 * count), radius = Math.min(9.0, 1.2 + height * .9);
        int outer = (int) Math.ceil(radius), edits = 0;
        List<int[]> columns = new ArrayList<>();
        for (int dx = -outer; dx <= outer; dx++)
            for (int dz = -outer; dz <= outer; dz++)
                if (dx * dx + dz * dz <= radius * radius) columns.add(new int[] {dx, dz});
        columns.sort(Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        for (int[] column : columns) {
            int dx = column[0], dz = column[1];
            double dist = Math.sqrt(dx * dx + dz * dz);
            double profile = height * Math.max(0, 1 - (dist / radius) * (dist / radius));
            if (profile < .12) continue;
            BlockPos support = base.offset(dx, 0, dz);
            for (int k = 0; k < 5; k++) {
                BlockState state = level.getBlockState(support);
                if (state.isAir()
                        || state.getBlock() instanceof SnowLayerBlock
                        || state.is(Blocks.SNOW_BLOCK)
                        || state.getBlock() instanceof BushBlock
                        || state.canBeReplaced()) support = support.below();
                else break;
            }
            if (!level.getBlockState(support).isFaceSturdy(level, support, Direction.UP)) continue;
            int wantFull = (int) Math.floor(profile);
            int quarter = (int) Math.round((profile - wantFull) * 4);
            if (quarter >= 4) {
                wantFull++;
                quarter = 0;
            }
            int wantLayers = quarter * 2;
            BlockPos cursor = support.above();
            for (int i = 0; i < wantFull; i++) {
                BlockState current = level.getBlockState(cursor);
                if (current.is(Blocks.SNOW_BLOCK)) {
                    cursor = cursor.above();
                    continue;
                }
                if (!(current.isAir()
                        || current.getBlock() instanceof SnowLayerBlock
                        || current.getBlock() instanceof BushBlock
                        || current.canBeReplaced())) break;
                if (!WorldMagic.replace(p, cursor, Blocks.SNOW_BLOCK.defaultBlockState())) break;
                edits++;
                cursor = cursor.above();
                if (edits >= 512) return;
            }
            if (wantLayers > 0) {
                BlockState current = level.getBlockState(cursor);
                if (current.getBlock() instanceof SnowLayerBlock) {
                    if (current.getValue(SnowLayerBlock.LAYERS) < wantLayers
                            && WorldMagic.replace(
                                    p, cursor, current.setValue(SnowLayerBlock.LAYERS, wantLayers)))
                        edits++;
                } else if (current.isAir()
                        || current.getBlock() instanceof BushBlock
                        || current.canBeReplaced()) {
                    BlockState below = level.getBlockState(cursor.below());
                    if (below.isFaceSturdy(level, cursor.below(), Direction.UP)
                            || below.is(Blocks.SNOW_BLOCK)) {
                        BlockState snow =
                                Blocks.SNOW
                                        .defaultBlockState()
                                        .setValue(SnowLayerBlock.LAYERS, wantLayers);
                        if (snow.canSurvive(level, cursor) && WorldMagic.replace(p, cursor, snow))
                            edits++;
                    }
                }
                if (edits >= 512) return;
            }
        }
        if (count % 4 == 0)
            level.sendParticles(
                    ParticleTypes.SNOWFLAKE, point.x, point.y + .3, point.z, 3, .4, .25, .4, .01);
    }

    private static BlockPos moundGround(ServerLevel level, BlockPos center) {
        for (int dy = 1; dy >= -4; dy--) {
            BlockPos pos = center.offset(0, dy, 0);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (state.is(Blocks.SNOW_BLOCK) || state.getBlock() instanceof SnowLayerBlock) {
                BlockPos base = pos;
                for (int k = 0;
                        k < 16
                                && (level.getBlockState(base).is(Blocks.SNOW_BLOCK)
                                        || level.getBlockState(base).getBlock()
                                                instanceof SnowLayerBlock);
                        k++) base = base.below();
                if (level.getBlockState(base).isFaceSturdy(level, base, Direction.UP)) return base;
                continue;
            }
            if (state.isFaceSturdy(level, pos, Direction.UP)) return pos;
        }
        return null;
    }

    private BeamTerrain() {}
}
