package com.jrpetty.aztecabyss.worldgen;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.blessing.God;
import com.jrpetty.aztecabyss.config.AbyssConfig;
import com.jrpetty.aztecabyss.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The gods on the Temple's wall: eight faces, each forty-eight blocks high,
 * two between every pair of gates.
 *
 * <p>The wall is the largest thing in the arena and it had nothing on it. Now
 * it is what the blessings are chosen from, and it keeps the run's time. The
 * faces are dark when a run begins and wake one after another as the rounds
 * climb, so that how far you have come can be read off the walls, and by the
 * last round all of them are watching.
 *
 * <p>A face is painted once and never touched again. Waking is only light:
 * unseen lamps standing a block in front of the stone, turned up.
 */
public final class WallMurals {

    private static final int RADIUS = AztecAbyssConstants.ARENA_RADIUS;
    private static final int FLOOR = AztecAbyssConstants.ARENA_FLOOR_Y;
    private static final int THICKNESS = 2;

    /** One face, in the order they wake. */
    private record Mural(String[] art, God god, int octant, String wall) {
    }

    // An octant is an eighth of the circle, counted from due east by way of
    // south. You arrive in the south looking north, so the first to wake are
    // the two in front of you, and the two behind you are kept for last.
    private static final Mural[] MURALS = {
            new Mural(MuralArt.SUN, God.SUN, 4, "west"),
            new Mural(MuralArt.STORM, God.STORM, 7, "east"),
            new Mural(MuralArt.WIND, God.WIND, 3, "west"),
            new Mural(MuralArt.RENEWAL, God.RENEWAL, 0, "east"),
            new Mural(MuralArt.NIGHT, God.NIGHT, 5, "north"),
            new Mural(MuralArt.DEATH, God.DEATH, 6, "north"),
            new Mural(MuralArt.FIFTH_SUN, null, 1, "south"),
            new Mural(MuralArt.FIFTH_SUN, null, 2, "south"),
    };

    /** Enough to see that something is there. */
    private static final int ASLEEP = 4;
    private static final int AWAKE = 15;
    private static final int LAMP_SPACING = 5;

    /** How bright each face is, and how bright it is going to be. Minus one is not known yet. */
    private static final int[] shown = new int[MURALS.length];
    private static final int[] wanted = new int[MURALS.length];
    private static WeakReference<ServerLevel> lit = new WeakReference<>(null);

    static {
        Arrays.fill(shown, -1);
        Arrays.fill(wanted, ASLEEP);
    }

    private WallMurals() {
    }

    // ------------------------------------------------------------------
    // Paint
    // ------------------------------------------------------------------

    /** Paints any wall that has not been, including the walls of worlds older than the paint. */
    static void paintIfNeeded(ServerLevel level) {
        int middle = MuralArt.SIZE / 2;
        for (Mural m : MURALS) {
            Block want = MuralArt.block(m.art()[middle].charAt(middle));
            if (want != null && !level.getBlockState(stone(m.octant(), middle, middle)).is(want)) {
                paint(level, m);
            }
        }
    }

    private static void paint(ServerLevel level, Mural m) {
        for (int row = 0; row < MuralArt.SIZE; row++) {
            for (int col = 0; col < MuralArt.SIZE; col++) {
                Block block = MuralArt.block(m.art()[row].charAt(col));
                if (block == null || behindGate(m.octant(), col, row)) {
                    continue;
                }
                int face = face(m.octant(), col);
                int along = along(m.octant(), col);
                // Whatever hangs in front of it would be hanging in front of a face.
                for (int d = face - 2; d < face; d++) {
                    BlockPos p = place(m.octant(), along, d, height(row));
                    if (!level.getBlockState(p).isAir()) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                if (worn(m.octant(), col, row)) {
                    continue; // the paint has come off, and the wall shows
                }
                BlockState state = block.defaultBlockState();
                int outer = (RADIUS + THICKNESS) * (RADIUS + THICKNESS);
                for (int d = face; d * d + along * along <= outer; d++) {
                    BlockPos p = place(m.octant(), along, d, height(row));
                    if (!level.getBlockState(p).isAir()) {
                        level.setBlock(p, state, 2);
                    }
                }
            }
        }
    }

    /** The gatehouses run back through the wall, and nothing is painted across their mouths. */
    private static boolean behindGate(int octant, int col, int row) {
        return along(octant, col) <= 6 && height(row) <= FLOOR + 13;
    }

    /** One stone in thirty has lost its paint. Always the same ones, and never the middle. */
    private static boolean worn(int octant, int col, int row) {
        int middle = MuralArt.SIZE / 2;
        if (col == middle && row == middle) {
            return false;
        }
        long h = (octant * 73856093L) ^ (col * 19349663L) ^ (row * 83492791L);
        h = (h ^ (h >>> 13)) * 1274126177L;
        return Math.floorMod(h ^ (h >>> 16), 30L) == 0L;
    }

    // ------------------------------------------------------------------
    // Where things are
    // ------------------------------------------------------------------

    /** How far a column stands from the gate at its octant's edge. */
    private static int along(int octant, int col) {
        // Seen from inside, left to right is east to south to west: the way the
        // octants are counted. In every other one that is towards the gate.
        return octant % 2 == 0 ? col : MuralArt.SIZE - 1 - col;
    }

    /** How far out the wall's first stone is, on the line {@code along} blocks from the axis. */
    private static int face(int octant, int col) {
        int along = along(octant, col);
        return (int) Math.ceil(Math.sqrt(RADIUS * RADIUS - along * along));
    }

    private static int height(int row) {
        return FLOOR + MuralArt.SIZE - row;
    }

    private static BlockPos stone(int octant, int col, int row) {
        return place(octant, along(octant, col), face(octant, col), height(row));
    }

    private static BlockPos place(int octant, int along, int out, int y) {
        return switch (octant) {
            case 0 -> new BlockPos(out, y, along);
            case 1 -> new BlockPos(along, y, out);
            case 2 -> new BlockPos(-along, y, out);
            case 3 -> new BlockPos(-out, y, along);
            case 4 -> new BlockPos(-out, y, -along);
            case 5 -> new BlockPos(-along, y, -out);
            case 6 -> new BlockPos(along, y, -out);
            default -> new BlockPos(out, y, -along);
        };
    }

    // ------------------------------------------------------------------
    // Light
    // ------------------------------------------------------------------

    /** A new run: all of them close their eyes. */
    public static void sleep() {
        Arrays.fill(wanted, ASLEEP);
    }

    /** The round at which a face wakes: the first with the first round, the last with the last. */
    static int wakesAt(int index, int lastRound) {
        return 1 + Math.round(index * (lastRound - 1) / (float) (MURALS.length - 1));
    }

    /** Round {@code round} is beginning; whoever wakes for it wakes. */
    public static void wake(ServerLevel level, int round) {
        int last = AbyssConfig.MAX_ROUND.get();
        Mural woke = null;
        for (int i = 0; i < MURALS.length; i++) {
            if (wanted[i] != AWAKE && round >= wakesAt(i, last)) {
                wanted[i] = AWAKE;
                woke = MURALS[i];
            }
        }
        if (woke == null) {
            return;
        }
        int middle = MuralArt.SIZE / 2;
        level.playSound(null, place(woke.octant(), middle, face(woke.octant(), middle) - 6, FLOOR + 12),
                ModSounds.OMEN.get(), SoundSource.AMBIENT, 5.0F, 0.62F);
        God god = woke.god();
        String name = god == null ? "THE FIFTH SUN" : god.title();
        int colour = (god == null ? God.SUN : god).colour() & 0xFFFFFF;
        Component line = Component.literal(name).withStyle(s -> s.withColor(colour).withBold(true))
                .append(Component.literal(" wakes on the " + woke.wall() + " wall").withStyle(s -> s.withColor(0xB6B2CA).withBold(false)));
        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(line, true);
        }
    }

    /** Turns the lamps towards what is wanted of them, a step at a time and two faces at once. */
    static void tick(ServerLevel level) {
        if (lit.get() != level) {
            lit = new WeakReference<>(level);
            Arrays.fill(shown, -1);
        }
        int turned = 0;
        for (int i = 0; i < MURALS.length && turned < 2; i++) {
            if (shown[i] == wanted[i]) {
                continue;
            }
            int next = shown[i] < 0 || shown[i] > wanted[i] ? wanted[i] : Math.min(wanted[i], shown[i] + 4);
            if (light(level, MURALS[i].octant(), next)) {
                shown[i] = next;
                turned++;
            }
        }
    }

    private static boolean light(ServerLevel level, int octant, int brightness) {
        List<BlockPos> lamps = lamps(octant);
        for (BlockPos p : lamps) {
            if (!level.isLoaded(p)) {
                return false; // the arena is still being fetched; next time
            }
        }
        BlockState lamp = Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL, brightness);
        for (BlockPos p : lamps) {
            BlockState there = level.getBlockState(p);
            if (there.isAir() || there.is(Blocks.LIGHT)) {
                level.setBlock(p, lamp, 2);
            }
        }
        return true;
    }

    private static List<BlockPos> lamps(int octant) {
        List<BlockPos> out = new ArrayList<>();
        int line = 0;
        for (int row = 2; row < MuralArt.SIZE - 3; row += LAMP_SPACING, line++) {
            for (int col = 2 + (line % 2) * (LAMP_SPACING / 2); col < MuralArt.SIZE; col += LAMP_SPACING) {
                if (!behindGate(octant, col, row)) {
                    out.add(place(octant, along(octant, col), face(octant, col) - 2, height(row)));
                }
            }
        }
        return out;
    }
}
