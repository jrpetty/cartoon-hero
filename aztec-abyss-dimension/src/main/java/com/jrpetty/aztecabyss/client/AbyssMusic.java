package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Music that follows the fight.
 *
 * <p>Three loops of exactly the same length: a drone and a distant flute, a war
 * band, and the fury that goes on top of it for a boss. All three start on the
 * same tick and never stop; what changes is only how loud each one is. So a
 * round does not cut from one track to another - the drums walk in on the beat
 * of a tune that was already playing, and when the last of the wave falls they
 * walk out again and the flute is still there.
 *
 * <p>It all plays on the Music slider, so it is turned down or off where a
 * player would look for that, and the game's own music is held back while it
 * is up.
 */
@EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class AbyssMusic {

    /** How far a layer's volume moves in a tick: about three seconds from silence to full. */
    private static final float FADE = 1.0f / 60.0f;

    private static Layer calm;
    private static Layer drums;
    private static Layer fury;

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
        boolean here = mc.level != null && mc.player != null
                && mc.level.dimension().equals(AztecAbyssConstants.ABYSS_LEVEL_KEY);
        if (!here) {
            if (calm != null) {
                calm.end();
                drums.end();
                fury.end();
                calm = null;
            }
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (calm == null || !mc.getSoundManager().isActive(calm)) {
            if (calm != null) {
                // The sound engine dropped them - a resource reload, a device
                // change, the slider at zero. Start again together or not at all.
                calm.end();
                drums.end();
                fury.end();
                if (mc.player.tickCount % 40 != 0) {
                    return;
                }
            }
            calm = new Layer(ModSounds.MUSIC_CALM.get());
            drums = new Layer(ModSounds.MUSIC_DRUMS.get());
            fury = new Layer(ModSounds.MUSIC_FURY.get());
            mc.getSoundManager().play(calm);
            mc.getSoundManager().play(drums);
            mc.getSoundManager().play(fury);
        }
        mc.getMusicManager().stopPlaying();

        boolean boss = ClientAbyssState.isBossRound();
        boolean fighting = ClientAbyssState.isInRun() && ClientAbyssState.getEnemiesRemaining() > 0;
        boolean custom = EngineHud.showing();
        float heat = Math.min(1.0f, ClientAbyssState.getRound() / 20.0f);
        boolean choosing = mc.screen instanceof BlessingScreen;

        calm.aim(boss ? 0.25f : fighting ? 0.45f : 0.75f);
        drums.aim(boss ? 0.85f : choosing ? 0.0f : fighting ? 0.50f + heat * 0.30f : custom ? 0.45f : 0.0f);
        fury.aim(boss ? 0.90f : fighting && heat > 0.55f ? (heat - 0.55f) * 0.9f : 0.0f);
    }
}
