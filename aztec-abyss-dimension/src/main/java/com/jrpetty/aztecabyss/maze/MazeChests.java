package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.config.AbyssConfig;
import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

/**
 * Caches scattered through the corridors, moved every night.
 *
 * <p>The maze had exactly one thing in it worth walking toward, and that was the
 * exit. Everything between the Glade and the way out was corridor you crossed as
 * fast as you could, which makes exploring it strictly a cost - and a maze nobody
 * explores is a corridor with a puzzle at the end.
 *
 * <p>Chests give the space a second reason to exist. They are placed fresh with
 * each night's reshape, so yesterday's map of where things were is worth exactly
 * nothing, and a Runner choosing between the known route and the unknown one is
 * making a real decision rather than an obedient one.
 *
 * <p>Dead ends only. A cache on the way to the exit is free; a cache down a passage
 * that goes nowhere costs you the walk back, and the walk back is where the
 * Grievers are. It is also the only place one can stand without being in the way:
 * a Griever is as wide as a corridor, and used to be stopped by a chest.
 *
 * <h2>What they know</h2>
 *
 * <p>Somebody was here before, and kept notes. One of the eight landmarks always
 * has a page saying whether the gate past it is open today; a few of the chests
 * out in the corridors have one that rules out two sections, and one chest, a long
 * way out, says which. The gate moves every night, so a page is worth exactly a
 * day - but on that day it turns looking for the way out into working it out.
 *
 * <p>Where they are is kept with the maze. It used to be remembered only for as
 * long as the server stayed up, so every restart laid another twenty-eight on top
 * of the last lot and never came back for them.
 */
public final class MazeChests extends SavedData {

    private static final String NAME = "aztecabyss_maze_chests";

    /** How many go out each night, landmarks aside. */
    private static final int COUNT = 28;
    /** How many of those rule out two sections. */
    private static final int HINTS = 7;
    /** Cells between one and the next, so that a lucky corner is not three of them. */
    private static final int APART = 7;
    /** How far out an apple has to be: far enough that its lamp is never seen from the Glade's doors. */
    private static final int DEEP = 14;

    private final List<BlockPos> placed = new ArrayList<>();
    /** The game and the day these were laid for. */
    private String laid = "";

    public MazeChests() {
    }

    /**
     * Clears yesterday's and lays today's, once for each day's walls.
     *
     * <p>Only ever takes back what it put down itself.
     */
    public void reshuffle(ServerLevel level, MazeData.Layout layout, int session, int day) {
        String key = session + "/" + (layout == null ? "?" : layout.name());
        if (layout == null || key.equals(laid)) {
            return;
        }
        for (BlockPos old : placed) {
            BlockState was = level.getBlockState(old);
            if (was.is(Blocks.CHEST) || was.is(Blocks.BARREL) || was.is(Blocks.LANTERN)) {
                // Emptied first, or everything in it ends up on the floor.
                if (level.getBlockEntity(old) instanceof Container full) {
                    full.clearContent();
                }
                level.setBlock(old, Blocks.AIR.defaultBlockState(), 2);
                if (was.is(Blocks.LANTERN)) {
                    Bulk.changed(old);
                }
            }
        }
        placed.clear();
        laid = key;
        setDirty();

        RandomSource rng = RandomSource.create(Deco.hash(session, day, 0xC4E5, 11));
        for (int i = 0; i < 8; i++) {
            rng.nextInt();
        }
        MazeData.Exit gate = MazeData.exit(layout.exit());
        int truth = gate == null ? -1 : MazePlan.sectionOfExit(gate);

        for (int s = 0; s < MazePlan.SECTIONS; s++) {
            landmark(level, rng, s, truth, day);
        }
        List<int[]> ends = deadEnds(layout, rng);
        List<int[]> taken = new ArrayList<>();
        for (int[] end : ends) {
            if (taken.size() >= COUNT) {
                break;
            }
            if (near(taken, end, APART)) {
                continue;
            }
            BlockPos at = clear(level, end, 0);
            if (at == null) {
                continue;
            }
            put(level, at, Blocks.CHEST, end[2]);
            fill(level, at, rng, end[0], end[1]);
            taken.add(end);
        }
        // Clues go in last, by how far out the chest is: the furthest of them all
        // has the answer in it.
        int far = -1;
        for (int i = 0; i < taken.size(); i++) {
            if (far < 0 || out(taken.get(i)) > out(taken.get(far))) {
                far = i;
            }
        }
        for (int i = 0; truth >= 0 && i < taken.size(); i++) {
            if (i == far) {
                slip(level, clear(level, taken.get(i), 0, false), page(day,
                        "It is " + MazePlan.name(truth) + ".\n\nIt has to be. I stood in front of it and"
                                + " watched it open, and there was nobody left to tell."));
            } else if (i < HINTS + (far >= 0 && far < HINTS ? 1 : 0)) {
                int a = wrong(rng, truth, -1);
                int b = wrong(rng, truth, a);
                slip(level, clear(level, taken.get(i), 0, false), page(day,
                        "Not " + MazePlan.name(a) + ".\nNot " + MazePlan.name(b)
                                + ".\n\nWe walked both to the end before the light went."));
            }
        }
        apples(level, rng, ends, taken);
    }

    /** They went with the walls they were standing against. */
    void lost() {
        placed.clear();
        laid = "";
        setDirty();
    }

    /** A section that is not the one, and not the one already said. The Hive never has a gate, and saying so is no help. */
    private static int wrong(RandomSource rng, int truth, int but) {
        int s;
        do {
            s = 1 + rng.nextInt(MazePlan.SECTIONS - 1);
        } while (s == truth || s == but);
        return s;
    }

    /** The chest at a landmark, and what it says about the gate beyond it. */
    private void landmark(ServerLevel level, RandomSource rng, int section, int truth, int day) {
        BlockPos at = MazeCourts.cache(section);
        if (!level.getBlockState(at).canBeReplaced() || !level.getBlockState(at.above()).canBeReplaced()) {
            return;
        }
        BlockPos lamp = at.north();
        wipe(level, at);
        put(level, at, Blocks.CHEST, Direction.WEST.get2DDataValue());
        if (level.getBlockState(lamp).canBeReplaced() && stands(level, lamp)) {
            wipe(level, lamp);
            level.setBlock(lamp, Blocks.LANTERN.defaultBlockState(), 2);
            Bulk.changed(lamp);
            placed.add(lamp);
        }
        int[] court = MazePlan.court(section);
        fill(level, at, rng, court[0], court[1]);
        slip(level, at, page(day, section == MazePlan.HIVE
                ? "There is no gate past here. There never was.\n\nWhatever the lights are for, they are"
                        + " not for us."
                : section == truth
                        ? "The gate past here is standing OPEN.\n\nGo. Now. Do not stop to read the rest of"
                                + " this."
                        : "The gate past here is shut.\n\nWe checked. It will open some other morning, and"
                                + " today is not it."));
    }

    /**
     * The apple caches, and the light that gives them away.
     *
     * <p>The golden apple came off the requisition sheet, which is the right call
     * - it was the one line that sold the answer rather than the stock - but a
     * thing you can no longer buy has to be a thing you can find. A lamp burning
     * at the end of a dead end is visible from the junction, and the whole point
     * is the moment where somebody stops, looks down a side corridor they were
     * going to ignore, and says there is something down there.
     */
    private void apples(ServerLevel level, RandomSource rng, List<int[]> ends, List<int[]> taken) {
        int want = AbyssConfig.MAZE_APPLE_CACHES.get();
        List<int[]> mine = new ArrayList<>();
        for (int[] end : ends) {
            if (mine.size() >= want) {
                return;
            }
            if (out(end) < DEEP || near(taken, end, 1) || near(mine, end, 12)) {
                continue;
            }
            BlockPos at = clear(level, end, 0);
            BlockPos lamp = clear(level, end, 1);
            if (at == null || lamp == null) {
                continue;
            }
            put(level, at, Blocks.BARREL, end[2]);
            if (level.getBlockEntity(at) instanceof Container barrel) {
                // One in eight is the enchanted one. Rare enough that the story
                // is about that specific morning rather than about barrels.
                barrel.setItem(0, new ItemStack(rng.nextInt(8) == 0
                        ? Items.ENCHANTED_GOLDEN_APPLE : Items.GOLDEN_APPLE));
            }
            wipe(level, lamp);
            level.setBlock(lamp, Blocks.LANTERN.defaultBlockState(), 2);
            Bulk.changed(lamp);
            placed.add(lamp);
            mine.add(end);
        }
    }

    // ------------------------------------------------------------------
    // Where
    // ------------------------------------------------------------------

    /**
     * Every cell with one way in, in an order of its own each day: x, z and the
     * way out of it as a direction. Read off the plan, not off the blocks, which
     * a tuft of grass was enough to confuse.
     */
    static List<int[]> deadEnds(MazeData.Layout layout, RandomSource rng) {
        List<int[]> out = new ArrayList<>();
        for (int cx = 0; cx < MazeData.GRID; cx++) {
            for (int cz = 0; cz < MazeData.GRID; cz++) {
                if (!MazePlan.walkable(cx, cz) || DeadGlade.coversCell(cx, cz) || MazePlan.courtAt(cx, cz) >= 0
                        || GrieverHoles.isHole(cx, cz) || MazeBuilder.isRuin(cx, cz)
                        || MazePlan.roadAt(cx, cz) > 0 || special(cx, cz)) {
                    continue;
                }
                int ways = 0;
                Direction way = Direction.NORTH;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    // Against either of the two walls that can be broken through,
                    // it would be standing in the hole.
                    if (MazeData.inGlade(cx + d.getStepX(), cz + d.getStepZ())
                            || DeadGlade.coversCell(cx + d.getStepX(), cz + d.getStepZ())) {
                        ways = 9;
                    }
                    if (MazeData.isOpen(cx, cz, cx + d.getStepX(), cz + d.getStepZ(), layout)) {
                        ways++;
                        way = d;
                    }
                }
                if (ways == 1) {
                    out.add(new int[]{cx, cz, way.get2DDataValue()});
                }
            }
        }
        for (int i = out.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int[] swap = out.get(i);
            out.set(i, out.get(j));
            out.set(j, swap);
        }
        return out;
    }

    /** A door of the Glade, or the cell inside one of the gates. */
    private static boolean special(int cx, int cz) {
        for (int[] d : MazeBuilder.DOOR_CELLS) {
            if (d[0] == cx && d[1] == cz) {
                return true;
            }
        }
        for (String id : PortalAnnex.EXIT_IDS) {
            MazeData.Exit e = MazeData.exit(id);
            if (e != null && e.cellX() == cx && e.cellZ() == cz) {
                return true;
            }
        }
        return false;
    }

    private static int out(int[] end) {
        int centre = (MazeData.GLADE_MIN_CELL + MazeData.GLADE_MAX_CELL) / 2;
        return Math.max(Math.abs(end[0] - centre), Math.abs(end[1] - centre));
    }

    private static boolean near(List<int[]> others, int[] end, int apart) {
        for (int[] o : others) {
            if (Math.max(Math.abs(o[0] - end[0]), Math.abs(o[1] - end[1])) < apart) {
                return true;
            }
        }
        return false;
    }

    /** The middle of the wall at the back of a dead end, {@code along} to one side; null if something is there. */
    private static BlockPos clear(ServerLevel level, int[] end, int along) {
        return clear(level, end, along, true);
    }

    private static BlockPos clear(ServerLevel level, int[] end, int along, boolean check) {
        Direction way = Direction.from2DDataValue(end[2]);
        int x = end[0] * MazeData.CELL + (way.getStepX() == 0 ? 2 + along
                : way.getStepX() > 0 ? MazeData.CORRIDOR_MIN : MazeData.CORRIDOR_MAX);
        int z = end[1] * MazeData.CELL + (way.getStepZ() == 0 ? 2 + along
                : way.getStepZ() > 0 ? MazeData.CORRIDOR_MIN : MazeData.CORRIDOR_MAX);
        BlockPos at = new BlockPos(x, MazeData.FLOOR_Y + 1, z);
        if (!check) {
            return at;
        }
        return level.getBlockState(at).canBeReplaced() && level.getFluidState(at).isEmpty()
                && level.getBlockState(at.above()).canBeReplaced() && stands(level, at) ? at : null;
    }

    private static boolean stands(ServerLevel level, BlockPos at) {
        return level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP);
    }

    // ------------------------------------------------------------------
    // Putting it down
    // ------------------------------------------------------------------

    /** Clears the grass out of the way, both halves of it if it was tall. */
    private static void wipe(ServerLevel level, BlockPos at) {
        if (!level.getBlockState(at.above()).isAir()
                && level.getBlockState(at.above()).hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            level.setBlock(at.above(), Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        level.setBlock(at, Blocks.AIR.defaultBlockState(), 2 | 16);
    }

    private void put(ServerLevel level, BlockPos at, net.minecraft.world.level.block.Block kind, int facing) {
        wipe(level, at);
        BlockState state = kind.defaultBlockState();
        Direction way = Direction.from2DDataValue(facing);
        state = kind == Blocks.CHEST ? state.setValue(BlockStateProperties.HORIZONTAL_FACING, way)
                : state.setValue(BlockStateProperties.FACING, way);
        level.setBlock(at, state, 2);
        placed.add(at);
    }

    private static void slip(ServerLevel level, BlockPos at, ItemStack page) {
        if (!(level.getBlockEntity(at) instanceof Container chest)) {
            return;
        }
        // In the middle, where it is the first thing anybody sees.
        ItemStack there = chest.getItem(13);
        chest.setItem(13, page);
        for (int i = 0; !there.isEmpty() && i < chest.getContainerSize(); i++) {
            if (chest.getItem(i).isEmpty()) {
                chest.setItem(i, there);
                break;
            }
        }
        chest.setChanged();
    }

    /** A page out of somebody's notebook. */
    private static ItemStack page(int day, String text) {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("Torn Page, Day " + (day + 1)), "one of the last lot", 0,
                List.of(Filterable.passThrough(Component.literal("DAY " + (day + 1) + "\n\n" + text))), true));
        return stack;
    }

    private static net.minecraft.world.item.Item ironPiece(RandomSource rng) {
        return switch (rng.nextInt(4)) {
            case 0 -> Items.IRON_HELMET;
            case 1 -> Items.IRON_CHESTPLATE;
            case 2 -> Items.IRON_LEGGINGS;
            default -> Items.IRON_BOOTS;
        };
    }

    private static net.minecraft.world.item.Item diamondPiece(RandomSource rng) {
        return switch (rng.nextInt(4)) {
            case 0 -> Items.DIAMOND_HELMET;
            case 1 -> Items.DIAMOND_CHESTPLATE;
            case 2 -> Items.DIAMOND_LEGGINGS;
            default -> Items.DIAMOND_BOOTS;
        };
    }

    /**
     * What is in one.
     *
     * <p>Better the further out it is. A cache twenty cells from the Glade is a
     * lucky find on the way past; one in the far corner is worth the walk, and
     * should be, because the walk is through everything the maze has.
     */
    private static void fill(ServerLevel level, BlockPos at, RandomSource rng, int cellX, int cellZ) {
        BlockEntity be = level.getBlockEntity(at);
        if (!(be instanceof Container chest)) {
            return;
        }
        int centre = (MazeData.GLADE_MIN_CELL + MazeData.GLADE_MAX_CELL) / 2;
        int distance = Math.max(Math.abs(cellX - centre), Math.abs(cellZ - centre));
        int tier = distance > 32 ? 3 : distance > 18 ? 2 : 1;

        List<ItemStack> loot = new ArrayList<>();
        loot.add(new ItemStack(Items.COOKED_BEEF, 2 + rng.nextInt(3 * tier)));
        if (rng.nextInt(2) == 0) {
            loot.add(new ItemStack(Items.TORCH, 4 + rng.nextInt(8)));
        }
        if (rng.nextInt(3) == 0) {
            loot.add(new ItemStack(Items.OAK_SIGN, 2 + rng.nextInt(3)));
        }
        if (tier >= 2 && rng.nextInt(2) == 0) {
            loot.add(new ItemStack(Items.GOLDEN_APPLE, tier - 1));
        }
        if (tier >= 2) {
            loot.add(new ItemStack(Items.IRON_INGOT, 2 + rng.nextInt(4 * tier)));
        }
        // Materials the dimension cannot produce. A cache that only ever holds
        // food is a cache you stop opening; these are the ones that change what
        // the Glade is able to build tomorrow.
        if (rng.nextInt(3) == 0) {
            loot.add(new ItemStack(Items.STRING, 2 + rng.nextInt(4 * tier)));
        }
        if (rng.nextInt(3) == 0) {
            loot.add(new ItemStack(Items.ARROW, 4 + rng.nextInt(6 * tier)));
        }
        if (rng.nextInt(4) == 0) {
            loot.add(new ItemStack(Items.LEATHER, 1 + rng.nextInt(3)));
        }
        if (rng.nextInt(4) == 0) {
            loot.add(new ItemStack(Items.COAL, 3 + rng.nextInt(5 * tier)));
        }
        if (tier >= 2 && rng.nextInt(3) == 0) {
            loot.add(new ItemStack(Items.WHEAT_SEEDS, 2 + rng.nextInt(5)));
        }
        // Armour, because walking four hundred cells to find two steaks is not
        // a reason to walk four hundred cells. Iron is the honest reward for a
        // long trip; diamond is the story you tell about the one time.
        if (tier >= 2 && rng.nextInt(3) == 0) {
            loot.add(new ItemStack(ironPiece(rng)));
        }
        if (tier >= 3) {
            loot.add(new ItemStack(Items.DIAMOND, 1 + rng.nextInt(3)));
            if (rng.nextInt(3) == 0) {
                loot.add(new ItemStack(ironPiece(rng)));
            }
            if (rng.nextInt(8) == 0) {
                loot.add(new ItemStack(diamondPiece(rng)));
            }
            if (rng.nextInt(6) == 0) {
                loot.add(new ItemStack(Items.IRON_SWORD));
            }
            if (rng.nextInt(4) == 0) {
                loot.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
            }
        }
        // The serum is the one thing in here that can change how a night ends.
        if (rng.nextInt(tier >= 3 ? 3 : 6) == 0) {
            loot.add(MazeSerum.create());
        }

        for (ItemStack stack : loot) {
            int slot = rng.nextInt(chest.getContainerSize());
            for (int i = 0; i < chest.getContainerSize(); i++) {
                int s = (slot + i) % chest.getContainerSize();
                if (chest.getItem(s).isEmpty()) {
                    chest.setItem(s, stack);
                    break;
                }
            }
        }
        chest.setChanged();
    }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("Laid", laid);
        tag.putLongArray("Placed", placed.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }

    private static MazeChests load(CompoundTag tag, HolderLookup.Provider registries) {
        MazeChests out = new MazeChests();
        out.laid = tag.getString("Laid");
        for (long at : tag.getLongArray("Placed")) {
            out.placed.add(BlockPos.of(at));
        }
        return out;
    }

    /** Kept in the maze's own folder, so that deleting the maze deletes this along with it. */
    public static MazeChests get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(MazeChests::new, MazeChests::load, null), NAME);
    }
}
