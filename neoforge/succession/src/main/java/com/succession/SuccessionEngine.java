package com.succession;

import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.lighting.LightEngine;

/**
 * Ecological succession on the open ground around players:
 * <pre>
 *   bare dirt --(grass creeps in from a neighbour, in daylight)----------> grass
 *   grass     --(the biome's own grasses, ferns and flowers)------------> meadow
 *   meadow    --(once established: tall grass, the biome's shrubs)------> scrub
 *   scrub     --(saplings of the biome's trees, spaced, seeded nearby)--> woodland
 * </pre>
 * Each round samples a few random surface columns per player, only in chunks that are
 * already ticking, so cost scales with players, never with world size. Neighbourhood
 * checks reach at most {@link #REACH} blocks, and a column is only tended when everything
 * within that reach is loaded — nothing here ever loads a chunk.
 *
 * <p>Every stage is a public method acting on one position, deterministic apart from the
 * random source it's handed, so it can be driven directly (see the game tests).
 */
public final class SuccessionEngine {

    /** Daylight needed for grass to creep and plants to sprout: vanilla's threshold for both. */
    public static final int MIN_DAYLIGHT = 9;
    /** The furthest any check looks from the spot being tended (tree spacing, seed probes). */
    public static final int REACH = 10;
    /** Of what sprouts on bare grass, the share that's one of the biome's flowers (bone meal: 1 in 8). */
    private static final float FLOWER_SHARE = 0.15F;
    /** Chance a sampled tuft in an established meadow grows tall. */
    private static final float THICKEN_CHANCE = 0.05F;
    /** Tall grass stays this far apart, so it reads as tufts dotting the meadow (~6% of it), not a carpet. */
    private static final int TUFT_SPACING = 2;
    /** Chance a sampled spot in an established meadow sprouts one of the biome's shrubs. */
    private static final double SCRUB_CHANCE = 0.002;
    /** Shrubs stay this far apart: a few berry bushes per chunk, not a thicket that hurts to cross. */
    private static final int SCRUB_SPACING = 6;
    /**
     * Seeds rarely travel far: with no parent tree in range a sapling is at most this likely,
     * scaled again by how wooded the biome is, so open plains don't fill with stray trees.
     */
    private static final float LONE_SEED_CHANCE = 0.25F;
    /** The meadow check looks at the 7x7 of columns around a spot: 48 neighbours. */
    private static final int MEADOW_RADIUS = 3;
    private static final int SEED_PROBES = 6;
    /** Column offsets tried when following the ground over a one-block step. */
    private static final int[] SLOPE = {0, 1, -1};

    private SuccessionEngine() {}

    public static void onLevelTick(ServerLevel level) {
        if (level.getGameTime() % SuccessionConfig.INTERVAL_TICKS.getAsInt() != 0L || !SuccessionConfig.isActiveIn(level)) {
            return;
        }
        int samples = SuccessionConfig.SAMPLES_PER_PLAYER.getAsInt();
        int radius = SuccessionConfig.RADIUS.getAsInt();
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator()) { // spectators aren't really there
                sampleAround(level, player.blockPosition(), samples, radius, level.random);
            }
        }
    }

    /** Tends {@code samples} random surface columns within {@code radius} of {@code centre}, in ticking chunks only. */
    public static void sampleAround(ServerLevel level, BlockPos centre, int samples, int radius, RandomSource random) {
        for (int i = 0; i < samples; i++) {
            int x = centre.getX() + random.nextInt(radius * 2 + 1) - radius;
            int z = centre.getZ() + random.nextInt(radius * 2 + 1) - radius;
            if (!level.shouldTickBlocksAt(ChunkPos.asLong(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)))) {
                continue;
            }
            // This heightmap ignores canopies and plants, so it lands on the soil itself.
            BlockPos soil = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
            if (level.isAreaLoaded(soil, REACH)) {
                tend(level, soil, random);
            }
        }
    }

    /** One succession step for the surface block at {@code soil}. */
    public static void tend(ServerLevel level, BlockPos soil, RandomSource random) {
        BlockState ground = level.getBlockState(soil);
        if (ground.is(Blocks.DIRT)) {
            spreadGrass(level, soil);
            return;
        }
        // Paths, farmland, coarse dirt, podzol, sand: never touched. Coarse dirt is either natural
        // terrain (old-growth taiga, savanna) or a trail mid-wear, so healing it would fight both.
        if (!ground.is(Blocks.GRASS_BLOCK)) {
            return;
        }
        BlockPos spot = soil.above();
        BlockState cover = level.getBlockState(spot);
        if (!isOpenGround(cover) || !isWild(level, spot)) {
            return;
        }
        BiomeFlora flora = BiomeFlora.at(level, soil);
        if (tryWoodyGrowth(level, soil, flora, random)) {
            return;
        }
        if (cover.isAir()) {
            if (random.nextFloat() < SuccessionConfig.SPROUT_CHANCE.getAsDouble()) {
                sprout(level, soil, flora, random);
            }
        } else if (random.nextFloat() < THICKEN_CHANCE) {
            thicken(level, soil, random);
        }
    }

    /** Bare dirt beside grass greens over, by day, if the sky reaches it and nothing smothers it. */
    public static boolean spreadGrass(ServerLevel level, BlockPos dirt) {
        if (!level.getBlockState(dirt).is(Blocks.DIRT)) {
            return false;
        }
        BlockPos above = dirt.above();
        if (!isWild(level, above) || !canHoldGrass(level, dirt) || !hasGrassNeighbour(level, dirt)) {
            return false;
        }
        boolean snowy = level.getBlockState(above).is(BlockTags.SNOW);
        level.setBlockAndUpdate(dirt, Blocks.GRASS_BLOCK.defaultBlockState().setValue(SnowyDirtBlock.SNOWY, snowy));
        return true;
    }

    /** Bare, sunlit grass sprouts the biome's ground cover or, now and then, one of its own flowers. */
    public static boolean sprout(ServerLevel level, BlockPos soil, BiomeFlora flora, RandomSource random) {
        BlockPos spot = soil.above();
        if (!level.getBlockState(soil).is(Blocks.GRASS_BLOCK) || !level.getBlockState(spot).isAir() || !isWild(level, spot)) {
            return false;
        }
        Holder<PlacedFeature> flower = random.nextFloat() < FLOWER_SHARE ? flora.pickFlower(random) : null;
        // Exactly what bone meal does: place the biome's flower feature, so plains get tulip
        // drifts, swamps blue orchids, cherry groves pink petals, modded biomes their own.
        if (flower != null
                && flower.value().place(level, level.getChunkSource().getGenerator(), random, spot)
                && !level.getBlockState(spot).isAir()) {
            sparkle(level, spot, 3);
            return true;
        }
        BlockState cover = flora.groundCover(random).defaultBlockState();
        if (!cover.canSurvive(level, spot)) {
            return false;
        }
        level.setBlockAndUpdate(spot, cover);
        sparkle(level, spot, 1);
        return true;
    }

    /** A tuft in an established meadow grows tall, as bone meal would make it — scattered, never a carpet. */
    public static boolean thicken(ServerLevel level, BlockPos soil, RandomSource random) {
        BlockPos tuft = soil.above();
        BlockState cover = level.getBlockState(tuft);
        if (!(cover.getBlock() instanceof TallGrassBlock grass) || !isWild(level, tuft)
                || !isMeadowEstablished(level, soil)
                || !hasRoom(level, tuft, TUFT_SPACING, s -> s.getBlock() instanceof DoublePlantBlock)) {
            return false;
        }
        grass.performBonemeal(level, random, tuft, cover); // short grass -> tall grass, fern -> large fern
        boolean grew = level.getBlockState(tuft).getBlock() instanceof DoublePlantBlock;
        if (grew) {
            sparkle(level, tuft, 2);
        }
        return grew;
    }

    /** One of the biome's shrubs takes hold in an established meadow, apart from others and clear of players' things. */
    public static boolean plantScrub(ServerLevel level, BlockPos soil, Block shrub) {
        if (!canHost(level, soil, shrub) || !isMeadowEstablished(level, soil)
                || !hasRoom(level, soil.above(), SCRUB_SPACING, s -> s.is(BiomeFlora.SCRUB))) {
            return false;
        }
        place(level, soil.above(), shrub.defaultBlockState(), 4);
        return true;
    }

    /**
     * Plants {@code sapling} on {@code soil} if the spot is ready for woodland: an established
     * meadow, wild ground, no trunk or sapling within {@code spacing}, nothing players keep
     * clear nearby. Dark oak — and mega spruce or jungle when {@code pair} — goes in as a 2x2.
     */
    public static boolean plantSapling(ServerLevel level, BlockPos soil, Block sapling, boolean pair, int spacing) {
        if (!canHost(level, soil, sapling) || !isMeadowEstablished(level, soil)
                || !hasRoom(level, soil.above(), spacing, s -> s.is(BlockTags.LOGS) || s.is(BlockTags.SAPLINGS))) {
            return false;
        }
        if (pair) {
            BlockPos corner = findFourSquare(level, soil, sapling);
            if (corner != null) {
                for (BlockPos cell : BlockPos.betweenClosed(corner, corner.offset(1, 0, 1))) {
                    place(level, cell.above(), sapling.defaultBlockState(), 4);
                }
                return true;
            }
            if (Saplings.needsFour(sapling)) {
                return false;
            }
        }
        place(level, soil.above(), sapling.defaultBlockState(), 6);
        return true;
    }

    /**
     * Whether enough of the 48 surrounding grass blocks already carry plants for scrub and
     * trees to follow. Stateless: the meadow itself is the record of how far succession got.
     */
    public static boolean isMeadowEstablished(ServerLevel level, BlockPos soil) {
        int needed = SuccessionConfig.MEADOW_THRESHOLD.getAsInt();
        int vegetated = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -MEADOW_RADIUS; dx <= MEADOW_RADIUS && vegetated < needed; dx++) {
            for (int dz = -MEADOW_RADIUS; dz <= MEADOW_RADIUS && vegetated < needed; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                for (int dy : SLOPE) {
                    cursor.set(soil.getX() + dx, soil.getY() + dy, soil.getZ() + dz);
                    if (level.getBlockState(cursor).is(Blocks.GRASS_BLOCK)) {
                        if (level.getBlockState(cursor.move(Direction.UP)).getBlock() instanceof BushBlock) {
                            vegetated++;
                        }
                        break;
                    }
                }
            }
        }
        return vegetated >= needed;
    }

    /** Air, or grass and ferns that taller growth may take over. */
    public static boolean isOpenGround(BlockState cover) {
        return cover.isAir() || cover.is(Blocks.SHORT_GRASS) || cover.is(Blocks.FERN);
    }

    /**
     * In daylight, and not lit up by a player. Daylight is sky light dimmed for the hour and
     * weather, as vanilla judges grass and saplings, so the wild works by day and rests at night.
     */
    public static boolean isWild(ServerLevel level, BlockPos spot) {
        return level.getBrightness(LightLayer.SKY, spot) - level.getSkyDarken() >= MIN_DAYLIGHT && !Claims.isClaimed(level, spot);
    }

    public static void sparkle(ServerLevel level, BlockPos pos, int count) {
        if (SuccessionConfig.PARTICLES.getAsBoolean()) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5, count, 0.3, 0.25, 0.3, 0.0);
        }
    }

    private static boolean tryWoodyGrowth(ServerLevel level, BlockPos soil, BiomeFlora flora, RandomSource random) {
        double roll = random.nextDouble();
        double saplingOdds = SuccessionConfig.SAPLING_CHANCE.getAsDouble() * flora.woodland();
        if (roll < saplingOdds) {
            return tryWoodland(level, soil, flora, random);
        }
        if (roll < saplingOdds + SCRUB_CHANCE && flora.hasScrub()) {
            Block shrub = flora.pickScrub(random);
            return shrub != null && plantScrub(level, soil, shrub);
        }
        return false;
    }

    private static boolean tryWoodland(ServerLevel level, BlockPos soil, BiomeFlora flora, RandomSource random) {
        Block parent = seedTreeNear(level, soil, flora, random);
        if (parent == null && random.nextFloat() >= LONE_SEED_CHANCE * flora.woodland()) {
            return false;
        }
        Block sapling = parent != null ? parent : flora.pickTree(random, true);
        if (sapling == null) {
            return false;
        }
        boolean pair = Saplings.needsFour(sapling) || random.nextDouble() < flora.pairedShare(sapling);
        if (plantSapling(level, soil, sapling, pair, flora.treeSpacing())) {
            return true;
        }
        if (Saplings.needsFour(sapling)) {
            // No room for a 2x2 here: one of the biome's single-trunk trees takes the gap instead.
            Block understorey = flora.pickTree(random, false);
            return understorey != null && plantSapling(level, soil, understorey, false, flora.treeSpacing());
        }
        return false;
    }

    /**
     * Probes a few columns within seed range for a natural canopy (player-placed leaves are
     * persistent and don't count) and returns its sapling if the biome grows that tree, so
     * regrowth spreads from the stand next to it: birch beside birch, dark oak beside dark oak.
     */
    @Nullable
    public static Block seedTreeNear(ServerLevel level, BlockPos soil, BiomeFlora flora, RandomSource random) {
        for (int i = 0; i < SEED_PROBES; i++) {
            int x = soil.getX() + random.nextInt(REACH * 2 + 1) - REACH;
            int z = soil.getZ() + random.nextInt(REACH * 2 + 1) - REACH;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (top <= level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)) {
                continue; // no leaves crown this column
            }
            BlockState leaves = level.getBlockState(new BlockPos(x, top - 1, z));
            if (!Saplings.isNaturalLeaves(leaves)) {
                continue;
            }
            Block sapling = Saplings.forLeaves(leaves.getBlock());
            if (sapling != null && flora.grows(sapling)) {
                return sapling;
            }
        }
        return null;
    }

    /** Whether {@code plant} could take root on {@code soil}: open, sunlit, unclaimed, clear of players' things. */
    private static boolean canHost(ServerLevel level, BlockPos soil, Block plant) {
        BlockPos spot = soil.above();
        return level.getBlockState(soil).is(Blocks.GRASS_BLOCK)
                && isOpenGround(level.getBlockState(spot))
                && isWild(level, spot)
                && plant.defaultBlockState().canSurvive(level, spot)
                && !Claims.keepsClearNear(level, spot);
    }

    /** Whether nothing {@code crowding} stands within {@code radius} of {@code spot}, a block up or down. */
    private static boolean hasRoom(ServerLevel level, BlockPos spot, int radius, Predicate<BlockState> crowding) {
        for (BlockPos pos : BlockPos.betweenClosed(spot.offset(-radius, -1, -radius), spot.offset(radius, 1, radius))) {
            if (crowding.test(level.getBlockState(pos))) {
                return false;
            }
        }
        return true;
    }

    /** The north-west soil corner of a 2x2 including {@code soil} where all four cells can host the sapling. */
    @Nullable
    private static BlockPos findFourSquare(ServerLevel level, BlockPos soil, Block sapling) {
        for (int ox = -1; ox <= 0; ox++) {
            for (int oz = -1; oz <= 0; oz++) {
                BlockPos corner = soil.offset(ox, 0, oz);
                boolean fits = true;
                for (BlockPos cell : BlockPos.betweenClosed(corner, corner.offset(1, 0, 1))) {
                    if (!canHost(level, cell, sapling)) {
                        fits = false;
                        break;
                    }
                }
                if (fits) {
                    return corner;
                }
            }
        }
        return null;
    }

    private static boolean hasGrassNeighbour(ServerLevel level, BlockPos pos) {
        for (int dy : SLOPE) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (level.getBlockState(pos.relative(dir).above(dy)).is(Blocks.GRASS_BLOCK)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Vanilla's rule for when dirt can carry grass: light must pass through what's on top, and no water. */
    private static boolean canHoldGrass(ServerLevel level, BlockPos dirt) {
        BlockPos above = dirt.above();
        BlockState cover = level.getBlockState(above);
        if (cover.is(Blocks.SNOW) && cover.getValue(SnowLayerBlock.LAYERS) == 1) {
            return true;
        }
        if (!cover.getFluidState().isEmpty()) {
            return false;
        }
        int blocked = LightEngine.getLightBlockInto(level, Blocks.GRASS_BLOCK.defaultBlockState(), dirt,
                cover, above, Direction.UP, cover.getLightBlock(level, above));
        return blocked < level.getMaxLightLevel();
    }

    private static void place(ServerLevel level, BlockPos pos, BlockState state, int sparkles) {
        level.setBlockAndUpdate(pos, state);
        sparkle(level, pos, sparkles);
    }
}
