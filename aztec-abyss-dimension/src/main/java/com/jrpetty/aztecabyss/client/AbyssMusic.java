package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.maze.MazeData;
import com.jrpetty.aztecabyss.network.MazeStatePayload;
import com.jrpetty.aztecabyss.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;

/**
 * Music that follows the fight.
 *
 * <p>Three loops of exactly the same length: a drone and a distant flute, a war
 * band, and the fury that goes on top of it for a boss. All three start on the
 * same tick and never stop; what changes is only how loud each one is. So a
 * round does not cut from one track to another - the drums walk in on the beat
 * of a tune that was already playing, and when the last of the wave falls they
 * walk out again and the flute is still there. The Maze has three of its own,
 * worked the same way by the doors and by how near the nearest Griever is.
 *
 * <p>It all plays on the Music slider, so it is turned down or off where a
 * player would look for that, and the game's own music is held back while it
 * is up.
 */
@EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class AbyssMusic {

    /** How far a layer's volume moves in a tick: about three seconds from silence to full. */
    private static final float FADE = 1.0f / 60.0f;

    /** Inside this many blocks a Griever is all you can hear. */
    private static final double GRIEVER_ON_YOU = 7.0;
    /** Past this many it is not in the music at all. */
    private static final double GRIEVER_GONE = 30.0;

    /** The three layers now playing, quietest first; empty when none are. */
    private static List<Layer> band = List.of();
    /** Which place they belong to. */
    private static ResourceKey<Level> place;
    /** How close the nearest Griever is, 0 to 1. Looked up twice a second. */
    private static float griever;

    private AbyssMusic() {
    }

    private static final class Layer extends AbstractTickableSoundInstance {

        private float target;

        Layer(SoundEvent sound) {
            super(sound, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.0f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        void aim(float level) {
            target = level;
        }

        void end() {
            stop();
        }

        /** Started silent, so that it is already in time when it is wanted. */
        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume = Mth.approach(volume, target, FADE);
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ResourceKey<Level> here = mc.level == null || mc.player == null ? null : mc.level.dimension();
        boolean abyss = AztecAbyssConstants.ABYSS_LEVEL_KEY.equals(here);
        boolean maze = AztecAbyssConstants.MAZE_LEVEL_KEY.equals(here);
        if (!abyss && !maze) {
            silence();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (band.isEmpty() || !here.equals(place) || !mc.getSoundManager().isActive(band.get(0))) {
            // Nothing playing, somewhere new, or the sound engine dropped them:
            // a resource reload, a device change, the slider at zero. In the
            // last case start again together, and not on every tick.
            boolean dropped = !band.isEmpty() && here.equals(place);
            if (dropped && mc.player.tickCount % 40 != 0) {
                return;
            }
            silence();
            place = here;
            band = maze
                    ? List.of(new Layer(ModSounds.MAZE_DAY.get()), new Layer(ModSounds.MAZE_NIGHT.get()),
                            new Layer(ModSounds.MAZE_CHASE.get()))
                    : List.of(new Layer(ModSounds.MUSIC_CALM.get()), new Layer(ModSounds.MUSIC_DRUMS.get()),
                            new Layer(ModSounds.MUSIC_FURY.get()));
            band.forEach(mc.getSoundManager()::play);
        }
        mc.getMusicManager().stopPlaying();
        if (maze) {
            aimMaze(mc);
        } else {
            aimAbyss(mc);
        }
    }

    private static void silence() {
        band.forEach(Layer::end);
        band = List.of();
        place = null;
        griever = 0.0f;
    }

    private static void aim(float quiet, float busy, float worst) {
        band.get(0).aim(quiet);
        band.get(1).aim(busy);
        band.get(2).aim(worst);
    }

    private static void aimAbyss(Minecraft mc) {
        boolean boss = ClientAbyssState.isBossRound();
        boolean fighting = ClientAbyssState.isInRun() && ClientAbyssState.getEnemiesRemaining() > 0;
        boolean custom = EngineHud.showing();
        float heat = Math.min(1.0f, ClientAbyssState.getRound() / 20.0f);
        boolean choosing = mc.screen instanceof BlessingScreen;

        aim(boss ? 0.25f : fighting ? 0.45f : 0.75f,
                boss ? 0.85f : choosing ? 0.0f : fighting ? 0.50f + heat * 0.30f : custom ? 0.45f : 0.0f,
                boss ? 0.90f : fighting && heat > 0.55f ? (heat - 0.55f) * 0.9f : 0.0f);
    }

    /**
     * The Glade has a tune while the doors are open; the walls have one once
     * they are not; and a Griever near you drowns both. That last one is not
     * only mood: it is the warning you get before you can see it, and it is
     * quieter inside the Glade, where there is a wall in the way.
     */
    private static void aimMaze(Minecraft mc) {
        MazeStatePayload state = ClientMazeState.active() ? ClientMazeState.state() : null;
        if (mc.player.tickCount % 10 == 0) {
            double nearest = GRIEVER_GONE;
            for (Spider s : mc.level.getEntitiesOfClass(Spider.class,
                    mc.player.getBoundingBox().inflate(GRIEVER_GONE), Creatures::isGriever)) {
                if (s.isAlive()) {
                    nearest = Math.min(nearest, s.distanceTo(mc.player));
                }
            }
            griever = (float) Mth.clamp((GRIEVER_GONE - nearest) / (GRIEVER_GONE - GRIEVER_ON_YOU), 0.0, 1.0);
        }
        boolean out = !MazeData.inGlade(Math.floorDiv(mc.player.getBlockX(), MazeData.CELL),
                Math.floorDiv(mc.player.getBlockZ(), MazeData.CELL));
        boolean shut = state != null && !state.doorsOpen();
        float hunted = griever * (out ? 1.0f : 0.4f);
        float rest = 1.0f - hunted * 0.7f;

        aim((shut ? 0.0f : out ? 0.25f : 0.60f) * rest,
                (shut ? 0.75f : out ? 0.45f : 0.0f) * rest,
                hunted * 0.90f);
    }
}
