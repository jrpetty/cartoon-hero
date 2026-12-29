package com.cartoonhero.gametest;

import java.util.List;

import com.cartoonhero.CartoonHero;
import com.cartoonhero.HeroAbilities;
import com.cartoonhero.HeroAbility;
import com.cartoonhero.HeroConfig;
import com.cartoonhero.HeroData;
import com.cartoonhero.HeroTargets;
import com.cartoonhero.ModEffects;
import com.cartoonhero.ModItems;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.EffectCures;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Server-side hero rules, exercised in a real server world. Every test runs on
 * the 15x15 "arena" floor with the hero standing at its centre; mobs have their
 * AI switched off so nothing wanders between setup and assertion.
 */
@GameTestHolder(CartoonHero.MODID)
@PrefixGameTestTemplate(false)
public class HeroGameTests {
    private static final String ARENA = "arena";
    private static final Vec3 CENTER = new Vec3(7.5, 1.0, 7.5);

    // ---- transforming -----------------------------------------------------------

    @GameTest(template = ARENA)
    public static void transformGrantsHeroModeCooldownAndFullEnergy(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack emblem = new ItemStack(ModItems.HERO_EMBLEM.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, emblem);
        HeroAbilities.data(player).setEnergy(5.0F);
        double baseSpeed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);

        emblem.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);

        MobEffectInstance heroMode = player.getEffect(ModEffects.HERO_MODE);
        helper.assertTrue(heroMode != null, "Transforming should grant Hero Mode");
        helper.assertValueEqual(heroMode.getDuration(), HeroConfig.HERO_MODE_SECONDS.getAsInt() * 20, "Hero Mode duration");
        helper.assertTrue(player.getCooldowns().isOnCooldown(ModItems.HERO_EMBLEM.get()), "The emblem should go on cooldown");
        helper.assertValueEqual(HeroAbilities.data(player).energy(), HeroData.MAX_ENERGY, "energy after transforming");
        helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) > baseSpeed, "Hero Mode should make the hero faster");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void heroModeSurvivesMilk(GameTestHelper helper) {
        Player hero = hero(helper);
        hero.removeEffectsCuredBy(EffectCures.MILK);
        helper.assertTrue(HeroAbilities.isHero(hero), "Milk must not undo a transformation");
        helper.succeed();
    }

    // ---- energy -------------------------------------------------------------------

    @GameTest(template = ARENA)
    public static void movesSpendEnergyAndAreRefusedWhenShort(GameTestHelper helper) {
        Player hero = hero(helper);
        HeroData data = HeroAbilities.data(hero);
        float jumpCost = HeroAbility.DOUBLE_JUMP.cost();

        helper.assertTrue(HeroAbilities.activate(hero, HeroAbility.DOUBLE_JUMP), "A hero in mid-air with full energy can double jump");
        helper.assertValueEqual(data.energy(), HeroData.MAX_ENERGY - jumpCost, "energy after a double jump");
        helper.assertFalse(HeroAbilities.activate(hero, HeroAbility.DOUBLE_JUMP), "Only one double jump per airtime");
        helper.assertValueEqual(data.energy(), HeroData.MAX_ENERGY - jumpCost, "energy after a refused double jump");

        data.setEnergy(HeroAbility.GROUND_POUND.cost() - 1.0F);
        helper.assertFalse(HeroAbilities.activate(hero, HeroAbility.GROUND_POUND), "A ground pound needs enough energy");
        helper.assertFalse(data.isPounding(), "A refused ground pound must not start");
        helper.assertValueEqual(data.energy(), HeroAbility.GROUND_POUND.cost() - 1.0F, "energy after a refused pound");

        data.setEnergy(HeroData.MAX_ENERGY);
        helper.assertTrue(HeroAbilities.activate(hero, HeroAbility.GROUND_POUND), "With energy restored the pound goes off");
        helper.assertTrue(data.isPounding(), "The hero should now be mid-pound");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void movesNeedHeroMode(GameTestHelper helper) {
        Player civilian = player(helper);
        helper.assertFalse(HeroAbilities.activate(civilian, HeroAbility.DASH), "No dashing outside Hero Mode");
        helper.assertValueEqual(HeroAbilities.data(civilian).energy(), HeroData.MAX_ENERGY, "energy of a civilian");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void energyRefillsAfterAPause(GameTestHelper helper) {
        Player hero = hero(helper);
        HeroData data = HeroAbilities.data(hero);
        data.setEnergy(HeroAbility.DASH.cost());
        helper.assertTrue(HeroAbilities.activate(hero, HeroAbility.DASH), "Dash with exactly enough energy");
        helper.assertValueEqual(data.energy(), 0.0F, "energy right after the dash");

        for (int tick = 0; tick < HeroData.REGEN_DELAY_TICKS - 1; tick++) {
            HeroAbilities.serverTick(hero);
        }
        helper.assertValueEqual(data.energy(), 0.0F, "energy during the post-move pause");
        for (int tick = 0; tick < 20; tick++) {
            HeroAbilities.serverTick(hero);
        }
        helper.assertTrue(data.energy() > 0.0F, "Energy should refill once the pause is over");
        helper.succeed();
    }

    // ---- ground pound -------------------------------------------------------------

    @GameTest(template = ARENA)
    public static void shockwaveHitsOnlyEnemiesInRange(GameTestHelper helper) {
        Player hero = hero(helper);
        double radius = HeroConfig.SHOCKWAVE_RADIUS.getAsDouble();
        Zombie near = place(helper, EntityType.ZOMBIE, 2.0, 0.0);
        Zombie far = place(helper, EntityType.ZOMBIE, radius + 2.0, 0.0);
        Villager villager = place(helper, EntityType.VILLAGER, -2.0, 0.0);
        Wolf pet = place(helper, EntityType.WOLF, 0.0, 2.0);
        pet.tame(hero);
        ZombifiedPiglin calm = place(helper, EntityType.ZOMBIFIED_PIGLIN, 0.0, -2.0);

        int hits = HeroAbilities.shockwave(hero, helper.absoluteVec(CENTER), 0.0, false);

        helper.assertValueEqual(hits, 1, "targets hit by the shockwave");
        helper.assertTrue(near.getHealth() < near.getMaxHealth(), "The zombie inside the radius should be hurt");
        helper.assertTrue(near.getDeltaMovement().y > 0.0, "The zombie inside the radius should be knocked into the air");
        for (LivingEntity spared : List.of(far, villager, pet, calm)) {
            helper.assertValueEqual(spared.getHealth(), spared.getMaxHealth(), spared.getName().getString() + "'s health");
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void poundLandingIsSafeAndHitsHarderFromHigher(GameTestHelper helper) {
        Player hero = hero(helper);
        Vec3 ground = helper.absoluteVec(CENTER);
        // Baseline: what a shockwave with no drop does to a zombie at this distance.
        Zombie control = place(helper, EntityType.ZOMBIE, 2.0, 0.0);
        HeroAbilities.shockwave(hero, ground, 0.0, false);
        float flatDamage = control.getMaxHealth() - control.getHealth();
        control.discard();
        Zombie zombie = place(helper, EntityType.ZOMBIE, 2.0, 0.0);

        hero.moveTo(ground.x, ground.y + 10.0, ground.z);
        helper.assertTrue(HeroAbilities.activate(hero, HeroAbility.GROUND_POUND), "Pound from ten blocks up");
        hero.moveTo(ground.x, ground.y, ground.z);
        hero.setOnGround(true);

        // A real server often notices the landing in its own physics tick, ending the pound,
        // one tick before the client's landing packet runs the fall-damage check.
        float healthBefore = hero.getHealth();
        HeroAbilities.serverTick(hero);
        helper.assertFalse(HeroAbilities.data(hero).isPounding(), "Landing should end the pound");
        hero.causeFallDamage(10.0F, 1.0F, hero.damageSources().fall());
        helper.assertValueEqual(hero.getHealth(), healthBefore, "hero health after a ten-block pound landing");
        float poundDamage = zombie.getMaxHealth() - zombie.getHealth();
        helper.assertTrue(poundDamage > flatDamage, "A pound from ten blocks should hit harder (" + poundDamage + ") than one from the ground (" + flatDamage + ")");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void poundAbsorbsFallDamageReportedBeforeTheLanding(GameTestHelper helper) {
        Player hero = hero(helper);
        helper.assertTrue(HeroAbilities.activate(hero, HeroAbility.GROUND_POUND), "Pound");
        float healthBefore = hero.getHealth();
        hero.causeFallDamage(12.0F, 1.0F, hero.damageSources().fall());
        helper.assertValueEqual(hero.getHealth(), healthBefore, "hero health when the fall check arrives mid-pound");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void fallDamageReturnsOnceThePoundIsLongOver(GameTestHelper helper) {
        Player hero = hero(helper);
        helper.assertTrue(HeroAbilities.activate(hero, HeroAbility.GROUND_POUND), "Pound");
        hero.setOnGround(true);
        for (int tick = 0; tick < 40; tick++) {
            HeroAbilities.serverTick(hero);
        }
        float healthBefore = hero.getHealth();
        hero.causeFallDamage(12.0F, 1.0F, hero.damageSources().fall());
        helper.assertTrue(hero.getHealth() < healthBefore, "An ordinary fall two seconds after a pound should hurt again");
        helper.succeed();
    }

    // ---- dash ---------------------------------------------------------------------

    @GameTest(template = ARENA)
    public static void dashBowlsOverEnemiesInItsPathOnly(GameTestHelper helper) {
        Player hero = hero(helper);
        Vec3 start = helper.absoluteVec(CENTER.add(-3.0, 0.0, 0.0));
        hero.moveTo(start.x, start.y, start.z);
        Zombie inPath = place(helper, EntityType.ZOMBIE, -1.0, 0.0);
        Villager bystander = place(helper, EntityType.VILLAGER, 0.0, 0.0);
        Zombie offPath = place(helper, EntityType.ZOMBIE, -1.0, 4.0);

        // Two dash ticks whose swept paths both cover the zombie and the villager.
        helper.assertTrue(HeroAbilities.activate(hero, HeroAbility.DASH), "Dash");
        hero.moveTo(start.x + 1.5, start.y, start.z);
        HeroAbilities.serverTick(hero);
        float afterFirstHit = inPath.getHealth();
        hero.moveTo(start.x + 2.5, start.y, start.z);
        HeroAbilities.serverTick(hero);

        helper.assertTrue(afterFirstHit < inPath.getMaxHealth(), "The zombie in the dash path should be hit");
        helper.assertValueEqual(inPath.getHealth(), afterFirstHit, "zombie health after the second dash tick (one hit per dash)");
        helper.assertValueEqual(bystander.getHealth(), bystander.getMaxHealth(), "villager's health");
        helper.assertValueEqual(offPath.getHealth(), offPath.getMaxHealth(), "off-path zombie's health");
        helper.succeed();
    }

    // ---- targeting ----------------------------------------------------------------

    @GameTest(template = ARENA)
    public static void targetingProtectsTheInnocent(GameTestHelper helper) {
        Player hero = hero(helper);
        Wolf stray = place(helper, EntityType.WOLF, 1.0, 1.0);
        ZombifiedPiglin calm = place(helper, EntityType.ZOMBIFIED_PIGLIN, 2.0, 1.0);
        ZombifiedPiglin angry = place(helper, EntityType.ZOMBIFIED_PIGLIN, 3.0, 1.0);
        angry.setRemainingPersistentAngerTime(400);
        Player bystander = player(helper);

        helper.assertTrue(HeroTargets.canHit(hero, place(helper, EntityType.ZOMBIE, -1.0, 1.0), false), "zombies are fair game");
        helper.assertFalse(HeroTargets.canHit(hero, place(helper, EntityType.VILLAGER, -2.0, 1.0), false), "villagers are protected");
        helper.assertFalse(HeroTargets.canHit(hero, stray, false), "a calm wolf is left alone");
        helper.assertFalse(HeroTargets.canHit(hero, calm, false), "a calm zombified piglin is left alone");
        helper.assertTrue(HeroTargets.canHit(hero, angry, false), "an angry zombified piglin is fair game");
        helper.assertFalse(HeroTargets.canHit(hero, bystander, false), "players are safe while PvP hits are off");
        helper.assertTrue(HeroTargets.canHit(hero, bystander, true), "players can be hit when PvP hits are on");
        helper.assertFalse(HeroTargets.canHit(hero, hero, true), "a hero never hits themself");
        helper.succeed();
    }

    // ---- helpers --------------------------------------------------------------------

    /** A survival-mode mock player standing at the arena centre, in mid-air as far as the rules know. */
    private static Player player(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(CENTER);
        player.moveTo(at.x, at.y, at.z);
        return player;
    }

    private static Player hero(GameTestHelper helper) {
        Player hero = player(helper);
        hero.addEffect(new MobEffectInstance(ModEffects.HERO_MODE, 600));
        return hero;
    }

    /** A mob with its AI off, {@code dx}/{@code dz} blocks from the arena centre. */
    private static <T extends Mob> T place(GameTestHelper helper, EntityType<T> type, double dx, double dz) {
        return helper.spawnWithNoFreeWill(type, CENTER.add(dx, 0.0, dz));
    }
}
