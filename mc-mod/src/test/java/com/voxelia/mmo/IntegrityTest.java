package com.voxelia.mmo;

import com.voxelia.mmo.progression.FarmGuards;
import com.voxelia.mmo.skill.PlacedBlocks;
import com.voxelia.mmo.skill.PlayerSkills;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.SkillCurve;
import com.voxelia.mmo.skill.XpRates;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The anti-farming rules: who pays, who doesn't, and the memory behind them. */
class IntegrityTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void cropsPayOnlyWhenRipe() {
        CropBlock wheat = (CropBlock) Blocks.WHEAT;
        assertNull(XpRates.forBreak(wheat.getStateForAge(0)), "a freshly planted seed pays nothing");
        assertNull(XpRates.forBreak(wheat.getStateForAge(wheat.getMaxAge() - 1)), "an almost-ripe crop pays nothing");
        XpRates.Grant ripe = XpRates.forBreak(wheat.getStateForAge(wheat.getMaxAge()));
        assertNotNull(ripe, "a ripe crop pays");
        assertEquals(Skill.FARMING, ripe.skill());

        BlockState wart = Blocks.NETHER_WART.defaultBlockState();
        assertNull(XpRates.forBreak(wart), "unripe nether wart pays nothing");
        assertNotNull(XpRates.forBreak(wart.setValue(NetherWartBlock.AGE, NetherWartBlock.MAX_AGE)));

        BlockState bush = Blocks.SWEET_BERRY_BUSH.defaultBlockState();
        assertNull(XpRates.forBreak(bush.setValue(SweetBerryBushBlock.AGE, 1)));
        assertNotNull(XpRates.forBreak(bush.setValue(SweetBerryBushBlock.AGE, 3)));
        assertNull(XpRates.forBreak(Blocks.MELON_STEM.defaultBlockState()), "stems never pay");
    }

    @Test
    void ripeningCropsAreNotTrackedButHarvestBlocksAre() {
        BlockState seed = ((CropBlock) Blocks.WHEAT).getStateForAge(0);
        assertTrue(XpRates.ripensInPlace(seed));
        assertFalse(XpRates.trackWhenPlaced(seed), "a planted seed must still pay once it ripens");
        assertTrue(XpRates.trackWhenPlaced(Blocks.MELON.defaultBlockState()), "a placed melon pays nothing");
        assertTrue(XpRates.trackWhenPlaced(Blocks.SUGAR_CANE.defaultBlockState()));
        assertTrue(XpRates.growsUpward(Blocks.SUGAR_CANE.defaultBlockState()));
        assertFalse(XpRates.trackWhenPlaced(Blocks.TORCH.defaultBlockState()), "blocks that pay nothing aren't tracked");
    }

    @Test
    void formulasStayInTheirBands() {
        assertEquals(20, XpRates.archery(1000f), "archery caps at 20 a hit");
        assertEquals(2, XpRates.archery(0.1f), "archery pays at least 2");
        assertEquals(1, XpRates.defense(0.2f));
        assertEquals(20, XpRates.defense(500f));
        assertEquals(5, XpRates.acrobatics(0.3f), "a small fall still pays the minimum");
        assertEquals(60, XpRates.acrobatics(10f));
        assertEquals(0, XpRates.eating(0), "eating on a full stomach pays nothing");
        assertEquals(32, XpRates.eating(8));
        assertEquals(14, XpRates.combat(20f, true), "a zombie: half its 20 HP plus the hostile bonus");
        assertEquals(5, XpRates.combat(10f, false), "a cow: half its 10 HP");
        for (Skill s : Skill.values()) {
            assertFalse(XpRates.guide(s).isEmpty(), "every skill explains how to train it: " + s);
        }
    }

    @Test
    void placedBlocksRoundTripThroughCodec() {
        PlacedBlocks placed = new PlacedBlocks();
        long a = new BlockPos(3, 64, -7).asLong(), b = new BlockPos(15, -40, 0).asLong();
        assertTrue(placed.add(a));
        assertFalse(placed.add(a), "adding twice is a no-op");
        placed.add(b);

        Tag encoded = PlacedBlocks.CODEC.encodeStart(NbtOps.INSTANCE, placed).getOrThrow();
        PlacedBlocks restored = PlacedBlocks.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
        assertEquals(2, restored.size());
        assertTrue(restored.contains(a) && restored.contains(b));
        assertTrue(restored.remove(a));
        assertFalse(restored.contains(a), "a broken block is forgotten");
    }

    @Test
    void overfishingCountsRecentCatchesInOneSpot() {
        FarmGuards.FishingSpot spot = new FarmGuards.FishingSpot();
        long t = 1000;
        for (int i = 1; i <= 12; i++) {
            assertEquals(i, spot.record(10.0 + (i % 2) * 0.5, 62.0, 4.0, t += 100), "same spot, catch " + i);
        }
        assertEquals(1, spot.record(30.0, 62.0, 4.0, t += 100), "a new spot starts its own count");
        // Hopping back and forth doesn't reset the first spot (it did when only the last spot was kept).
        assertEquals(13, spot.record(10.0, 62.0, 4.0, t += 100), "back at the first spot, its catches still count");
        assertEquals(2, spot.record(31.0, 62.0, 5.0, t += 100));
        // Twenty minutes later the water has recovered.
        assertEquals(1, spot.record(10.0, 62.0, 4.0, t + FarmGuards.FishingSpot.WINDOW_TICKS + 1),
            "old catches age out");
    }

    @Test
    void repeatLandingsWithinAMinuteAreFlagged() {
        FarmGuards.Landings landings = new FarmGuards.Landings();
        assertFalse(landings.landAndCheckRepeat(0, 70, 0, 100), "first landing is fine");
        assertTrue(landings.landAndCheckRepeat(1, 70, 1, 200), "the same spot again is a repeat");
        assertFalse(landings.landAndCheckRepeat(40, 70, 40, 300), "a new place is fine");
        assertFalse(landings.landAndCheckRepeat(0, 70, 0, 100 + FarmGuards.Landings.WINDOW_TICKS + 200),
            "the old spot is fine again once a minute has passed");
    }

    @Test
    void landingsAreCappedPerMinuteWherever() {
        // A ring of landing pads, each far from the last, still can't pay more than the quota.
        FarmGuards.Landings landings = new FarmGuards.Landings();
        int paid = 0;
        for (int i = 0; i < 20; i++) {
            if (!landings.landAndCheckRepeat(i * 50.0, 70, 0, 100 + i * 40L)) paid++;
        }
        assertEquals(FarmGuards.Landings.MAX_PER_WINDOW, paid, "at most the quota pays in a minute");
        assertFalse(landings.landAndCheckRepeat(5000, 70, 0, 100 + 19 * 40L + FarmGuards.Landings.WINDOW_TICKS + 1),
            "a minute after the run, a landing pays again");
    }

    @Test
    void brewingPaysAtMostTheLimitPerMinute() {
        FarmGuards.Brews brews = new FarmGuards.Brews();
        int paid = 0;
        for (int i = 0; i < 40; i++) if (brews.tryPay(1000 + i, 27)) paid++;
        assertEquals(27, paid, "a wall of stands is capped at the limit");
        assertTrue(brews.tryPay(1000 + 39 + FarmGuards.Brews.WINDOW_TICKS + 1, 27), "pays again after a minute");
        FarmGuards.Brews unlimited = new FarmGuards.Brews();
        for (int i = 0; i < 100; i++) assertTrue(unlimited.tryPay(i, 0), "0 means no limit");
    }

    @Test
    void progressPenaltyNeverCostsALevel() {
        PlayerSkills skills = new PlayerSkills();
        int base = SkillCurve.xpForLevel(300);
        int span = SkillCurve.xpForLevel(301) - base;
        skills.addXp(Skill.MINING, base + span / 2);   // halfway to 301
        skills.addXp(Skill.COMBAT, SkillCurve.xpForLevel(120)); // exactly on a level boundary

        skills.loseProgressFraction(0.20);

        assertEquals(300, skills.getLevel(Skill.MINING), "progress loss keeps the level");
        assertEquals(base + span / 2 - (int) Math.floor((span / 2) * 0.20), skills.getXp(Skill.MINING),
            "loses 20% of the progress into the level, not of the whole total");
        assertEquals(SkillCurve.xpForLevel(120), skills.getXp(Skill.COMBAT), "nothing to lose on a fresh level");

        skills.loseProgressFraction(1.0);
        assertEquals(300, skills.getLevel(Skill.MINING), "even a 100% progress penalty stops at the level floor");
    }
}
