package com.voxelia.mmo.skill;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.KelpPlantBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

import java.util.List;

/**
 * Every source of skill XP and what it pays, in one place. The server's event
 * handlers award from here and the Skill Detail screen lists the same rows, so the
 * numbers a player reads are the numbers they get — before the server's XP rate and
 * the skill's Prodigy talent, which the screen applies on top.
 *
 * <p>Shared by both sides: nothing here touches a level or a player.
 */
public final class XpRates {
    private XpRates() {}

    /** A block-break award: which skill trains and the base XP it pays. */
    public record Grant(Skill skill, int xp) {}

    // ── per-action constants ────────────────────────────────────────────────
    public static final int FISH_CATCH = 40;
    public static final int FISH_TREASURE = 60;
    public static final int EAT_PER_HUNGER = 4;     // per hunger point actually restored
    public static final int COOKED_PER_ITEM = 4;    // per cooked food item taken from a furnace
    public static final int BREW = 45;              // per potion brewed and taken from the stand
    public static final int DRINK = 20;             // per potion with real effects drunk
    public static final int BERRY_HARVEST = 4;
    public static final int HOSTILE_BONUS = 4;

    /**
     * XP for breaking this block, or null when breaking it trains nothing. Crops
     * that ripen in place (wheat, nether wart, cocoa, berries…) only pay when ripe,
     * so planting and breaking a seed is worth nothing.
     */
    public static Grant forBreak(BlockState state) {
        Block b = state.getBlock();
        // Never real digging, and all made without a placement event the tracker could
        // see: a piston's head, water frozen into ice (or Frost Walker's trail), and the
        // snow layers that snowfall and snow golems leave. Each would be a farm.
        if (b instanceof PistonHeadBlock || b instanceof MovingPistonBlock) return null;
        if (state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE) || state.is(Blocks.SNOW)) return null;

        // ── Farming: ripeness-gated crops ──
        if (b instanceof CropBlock crop) return crop.isMaxAge(state) ? new Grant(Skill.FARMING, 6) : null;
        if (b instanceof StemBlock || b instanceof AttachedStemBlock) return null;
        if (b instanceof NetherWartBlock) {
            return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE ? new Grant(Skill.FARMING, 8) : null;
        }
        if (b instanceof CocoaBlock) {
            return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE ? new Grant(Skill.FARMING, 8) : null;
        }
        if (b instanceof SweetBerryBushBlock) {
            return state.getValue(SweetBerryBushBlock.AGE) >= 2 ? new Grant(Skill.FARMING, BERRY_HARVEST) : null;
        }
        if (b instanceof CaveVines) {
            return CaveVines.hasGlowBerries(state) ? new Grant(Skill.FARMING, BERRY_HARVEST) : null;
        }
        // ── Farming: whole-block harvests and plants that grow upward ──
        if (state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)) return new Grant(Skill.FARMING, 8);
        if (b instanceof SugarCaneBlock || b instanceof CactusBlock) return new Grant(Skill.FARMING, 3);
        if (b instanceof BambooStalkBlock || b instanceof KelpBlock || b instanceof KelpPlantBlock) {
            return new Grant(Skill.FARMING, 1);
        }

        // ── Foraging ──
        if (state.is(BlockTags.LOGS)) return new Grant(Skill.FORAGING, 8);
        if (state.is(BlockTags.LEAVES)) return new Grant(Skill.FORAGING, 1);
        if (state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK)
            || state.is(Blocks.MUSHROOM_STEM)) return new Grant(Skill.FORAGING, 3);
        if (state.is(BlockTags.WART_BLOCKS)) return new Grant(Skill.FORAGING, 2);

        // ── Mining: ores by rarity, then the stone you dig through ──
        if (state.is(Tags.Blocks.ORES)) return new Grant(Skill.MINING, oreXp(state));
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            if (state.is(Tags.Blocks.NETHERRACKS)) return new Grant(Skill.MINING, 1); // mines instantly
            if (state.is(Tags.Blocks.OBSIDIANS)) return new Grant(Skill.MINING, 15);
            if (state.is(Blocks.DEEPSLATE) || state.is(Blocks.COBBLED_DEEPSLATE) || state.is(Blocks.TUFF)) {
                return new Grant(Skill.MINING, 6);
            }
            return new Grant(Skill.MINING, 5);
        }

        // ── Excavation ──
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            if (state.is(Blocks.SNOW_BLOCK)) return new Grant(Skill.EXCAVATION, 1);
            if (state.is(Blocks.CLAY)) return new Grant(Skill.EXCAVATION, 8);
            if (state.is(Blocks.MYCELIUM) || state.is(Blocks.PODZOL)) return new Grant(Skill.EXCAVATION, 6);
            return new Grant(Skill.EXCAVATION, 5);
        }
        return null;
    }

    private static int oreXp(BlockState state) {
        if (state.is(Tags.Blocks.ORES_NETHERITE_SCRAP)) return 80;
        if (state.is(Tags.Blocks.ORES_DIAMOND)) return 60;
        if (state.is(Tags.Blocks.ORES_EMERALD)) return 50;
        if (state.is(Blocks.NETHER_GOLD_ORE)) return 12; // common, and it drops nuggets
        if (state.is(Tags.Blocks.ORES_GOLD) || state.is(Tags.Blocks.ORES_LAPIS)) return 25;
        if (state.is(Tags.Blocks.ORES_IRON) || state.is(Tags.Blocks.ORES_REDSTONE)) return 18;
        if (state.is(Tags.Blocks.ORES_COAL) || state.is(Tags.Blocks.ORES_COPPER)
            || state.is(Tags.Blocks.ORES_QUARTZ)) return 12;
        return 15; // another mod's ore
    }

    /**
     * True for blocks that ripen in place. These pay by ripeness, not by who placed
     * them — a planted seed is "placed", but the crop it grows into is a fair harvest.
     */
    public static boolean ripensInPlace(BlockState state) {
        Block b = state.getBlock();
        return b instanceof CropBlock || b instanceof StemBlock || b instanceof AttachedStemBlock
            || b instanceof NetherWartBlock || b instanceof CocoaBlock || b instanceof SweetBerryBushBlock
            || b instanceof CaveVines;
    }

    /**
     * True for plants that grow by stacking new blocks on top (sugar cane, cactus,
     * bamboo, kelp). Breaking one pops everything above it, so the whole grown
     * column above pays too — except any piece a player placed.
     */
    public static boolean growsUpward(BlockState state) {
        Block b = state.getBlock();
        return b instanceof SugarCaneBlock || b instanceof CactusBlock || b instanceof BambooStalkBlock
            || b instanceof KelpBlock || b instanceof KelpPlantBlock;
    }

    /**
     * Whether a player placing this block should be remembered, so breaking it again
     * pays nothing. Anything that pays on break counts, except crops that ripen in
     * place (their pay is gated on ripeness instead).
     */
    public static boolean trackWhenPlaced(BlockState state) {
        return !ripensInPlace(state) && forBreak(state) != null;
    }

    // ── formulas for the non-block sources ──────────────────────────────────

    /** Combat: half the victim's max health (at least 2), plus a bonus for hostile mobs. */
    public static int combat(float victimMaxHealth, boolean hostile) {
        int base = (int) Math.max(2, Math.ceil(victimMaxHealth / 2.0));
        return hostile ? base + HOSTILE_BONUS : base;
    }

    /** Archery: half the damage actually dealt, 2–20 per hit. */
    public static int archery(float damageDealt) {
        return Math.min(20, Math.max(2, (int) Math.ceil(damageDealt / 2.0)));
    }

    /** Defense: the damage taken from a creature, 1–20 per hit. */
    public static int defense(float damageTaken) {
        return Math.min(20, Math.max(1, (int) Math.ceil(damageTaken)));
    }

    /** Acrobatics: six times the fall damage, at least 5. Falls are slow, risky XP. */
    public static int acrobatics(float fallDamage) {
        return Math.max(5, (int) Math.ceil(fallDamage * 6.0));
    }

    /** Cooking from eating: per hunger point actually restored, so eating while full pays nothing. */
    public static int eating(int hungerRestored) {
        return Math.max(0, hungerRestored) * EAT_PER_HUNGER;
    }

    // ── the Skill Detail screen's "How to train" table ──────────────────────

    /**
     * One row of the training table: what you do, what it pays, and — for simple
     * per-action sources — the plural noun used in "≈ 75 hunger points eaten".
     */
    public record Row(String source, String xp, String unit) {
        public Row(String source, String xp) { this(source, xp, null); }
    }

    public static List<Row> guide(Skill skill) {
        return switch (skill) {
            case MINING -> List.of(
                new Row("Stone, granite, basalt…", "5"),
                new Row("Deepslate and tuff", "6"),
                new Row("Coal, copper, quartz ore", "12"),
                new Row("Iron and redstone ore", "18"),
                new Row("Gold and lapis ore", "25"),
                new Row("Emerald / diamond ore", "50 / 60"),
                new Row("Ancient debris", "80"),
                new Row("Obsidian / netherrack", "15 / 1"));
            case FORAGING -> List.of(
                new Row("Logs and stems", "8", "logs"),
                new Row("Mushroom blocks", "3", "mushroom blocks"),
                new Row("Nether wart blocks", "2", "wart blocks"),
                new Row("Leaves", "1", "leaves"));
            case FARMING -> List.of(
                new Row("Ripe wheat, carrots, potatoes", "6"),
                new Row("Ripe beetroot", "6"),
                new Row("Melons and pumpkins", "8"),
                new Row("Ripe nether wart, cocoa", "8"),
                new Row("Picking berries", "4"),
                new Row("Grown sugar cane, cactus", "3"),
                new Row("Grown bamboo, kelp", "1"));
            case EXCAVATION -> List.of(
                new Row("Dirt, grass, sand, gravel, mud…", "5", "blocks of dirt or sand"),
                new Row("Mycelium and podzol", "6", "mycelium blocks"),
                new Row("Clay", "8", "clay blocks"),
                new Row("Snow blocks", "1", "snow blocks"));
            case COMBAT -> List.of(
                new Row("Killing a hostile mob", "4 + ½ HP"),
                new Row("Killing anything else", "½ max HP"),
                new Row("Spawner or bred mobs", "reduced"));
            case ARCHERY -> List.of(
                new Row("Landing an arrow", "½ damage dealt"),
                new Row("Per hit", "2–20"));
            case DEFENSE -> List.of(
                new Row("Hit by a creature", "damage taken"),
                new Row("Per hit", "1–20"));
            case ACROBATICS -> List.of(
                new Row("Taking fall damage", "6 × damage"),
                new Row("Per fall, at least", "5"));
            case FISHING -> List.of(
                new Row("Any catch", String.valueOf(FISH_CATCH), "catches"),
                new Row("Treasure catch, on top", "+" + FISH_TREASURE));
            case COOKING -> List.of(
                new Row("Eating, per hunger point", String.valueOf(EAT_PER_HUNGER), "hunger points eaten"),
                new Row("Furnace or smoker food", String.valueOf(COOKED_PER_ITEM), "cooked foods"));
            case ALCHEMY -> List.of(
                new Row("Brewing a potion", String.valueOf(BREW), "potions brewed"),
                new Row("Drinking a real potion", String.valueOf(DRINK), "potions drunk"));
        };
    }

    /** A one-line caution under the table, where a skill has an anti-farming rule. */
    public static String guideNote(Skill skill) {
        return switch (skill) {
            case MINING, FORAGING, EXCAVATION -> "Placed blocks pay nothing.";
            case FARMING -> "Crops pay only when fully grown.";
            case FISHING -> "Fish a new spot every 10 catches.";
            case ACROBATICS -> "Repeat landings in one spot pay nothing.";
            case DEFENSE -> "Only hits from creatures count.";
            case COOKING -> "Eating while full pays nothing.";
            case ALCHEMY -> "Only potions you brew pay out.";
            default -> "";
        };
    }
}
