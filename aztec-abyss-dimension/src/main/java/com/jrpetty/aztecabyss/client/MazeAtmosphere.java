package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.maze.GladeLand;
import com.jrpetty.aztecabyss.maze.MazeData;
import com.jrpetty.aztecabyss.maze.MazeLight;
import com.jrpetty.aztecabyss.maze.MazePlan;
import com.jrpetty.aztecabyss.network.MazeStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The air in the Maze: how far you can see through it, what is hanging in it,
 * what you can hear in it, and the name of the place you have just walked into.
 *
 * <p>Eight sections in eight kinds of stone are only eight places if they are
 * different to stand in with your eyes shut as well. So each has something
 * drifting in it and something making a noise a long way off, and the haze takes
 * the colour of the walls it is between.
 *
 * <p>None of this is the server's business and none of it knows anything the
 * player has not been told.
 */
@EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, value = Dist.CLIENT)
public final class MazeAtmosphere {

    /** Long enough inside a place to have arrived in it, rather than to have clipped its corner. */
    private static final int SETTLED = 14;
    private static final int CARD_FIRST = 110;
    private static final int CARD_AGAIN = 56;

    private static int soundIn = 120;
    private static int nextPlace = Integer.MIN_VALUE;
    private static int nextFor;
    private static int shownPlace = Integer.MIN_VALUE;
    private static int cardLeft;
    private static int cardLength;
    private static final java.util.Set<Integer> SEEN = new java.util.HashSet<>();

    private MazeAtmosphere() {
    }

    static boolean here() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.level != null
                && mc.level.dimension().equals(AztecAbyssConstants.MAZE_LEVEL_KEY);
    }

    /** Sees that the light being drawn is the light there ought to be. */
    private static MazeLight.Watch light;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!here()) {
            MazeMood.reset();
            shownPlace = Integer.MIN_VALUE;
            nextPlace = Integer.MIN_VALUE;
            cardLeft = 0;
            light = null;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        MazeMood.tick();
        if (light == null || !light.isFor(mc.level)) {
            light = new MazeLight.Watch(mc.level);
        }
        light.tick(mc.player.chunkPosition());
        // The weather in here is the maze's own, whatever it is doing at home.
        mc.level.setRainLevel(MazeMood.rain());
        mc.level.setThunderLevel(0.0f);
        arrive(mc);
        drift(mc, mc.player);
        listen(mc, mc.player);
    }

    // ------------------------------------------------------------------
    // The haze
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        // Water has its own fog, and so has being blind.
        if (!here() || event.getType() != FogType.NONE) {
            return;
        }
        float far = MazeMood.far();
        float near = far * (MazeMood.place() == MazeMood.GLADE ? 0.45f : 0.06f) * (1.0f - MazeMood.murk() * 0.8f);
        if (far >= event.getFarPlaneDistance()) {
            return;
        }
        event.setFarPlaneDistance(far);
        event.setNearPlaneDistance(Math.min(near, event.getNearPlaneDistance()));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (!here() || event.getCamera().getFluidInCamera() != FogType.NONE || MazeSkyEffects.blind()) {
            return;
        }
        float[] fog = MazeMood.fog();
        event.setRed(fog[0]);
        event.setGreen(fog[1]);
        event.setBlue(fog[2]);
    }

    // ------------------------------------------------------------------
    // What is hanging in it
    // ------------------------------------------------------------------

    private static void drift(Minecraft mc, LocalPlayer p) {
        RandomSource rng = mc.level.random;
        boolean night = MazeMood.day() < 0.35f;
        switch (MazeMood.place()) {
            case MazeMood.GLADE -> {
                if (night) {
                    // Fireflies, down in the grass.
                    float a = rng.nextFloat();
                    mote(mc, p, rng, a < 0.35f ? ParticleTypes.GLOW : null, 1, 26, 0.2, 3.0, 0.0);
                } else {
                    mote(mc, p, rng, rng.nextInt(3) == 0 ? ParticleTypes.SPORE_BLOSSOM_AIR : null, 1, 30, 1, 8, 0.0);
                }
            }
            case MazePlan.HIVE -> {
                mote(mc, p, rng, ParticleTypes.CRIMSON_SPORE, 5, 18, 0, 9, 0.0);
                mote(mc, p, rng, rng.nextInt(40) == 0 ? ParticleTypes.SMOKE : null, 3, 12, 0, 2, 0.01);
            }
            case MazePlan.RUSTWORKS -> {
                mote(mc, p, rng, ParticleTypes.ASH, 6, 20, 0, 12, 0.0);
                mote(mc, p, rng, rng.nextInt(60) == 0 ? ParticleTypes.ELECTRIC_SPARK : null, 6, 14, 3, 12, 0.02);
            }
            case MazePlan.OVERGROWTH -> mote(mc, p, rng, ParticleTypes.SPORE_BLOSSOM_AIR, 3, 18, 1, 10, 0.0);
            case MazePlan.BONEYARD -> {
                mote(mc, p, rng, ParticleTypes.WHITE_ASH, 5, 20, 0, 10, 0.0);
                mote(mc, p, rng, night && rng.nextInt(50) == 0 ? ParticleTypes.SOUL : null, 1, 16, 0, 1, 0.03);
            }
            case MazePlan.CISTERN -> {
                mote(mc, p, rng, rng.nextInt(2) == 0 ? ParticleTypes.FALLING_DRIPSTONE_WATER : null, 1, 16, 5, 18, 0.0);
                mote(mc, p, rng, rng.nextInt(24) == 0 ? ParticleTypes.CLOUD : null, 1, 14, 0, 1, 0.0);
            }
            case MazePlan.FROST -> mote(mc, p, rng, ParticleTypes.SNOWFLAKE, 4, 18, 3, 14, -0.04);
            case MazePlan.HOLLOW -> {
                mote(mc, p, rng, ParticleTypes.WARPED_SPORE, 3, 18, 0, 9, 0.0);
                mote(mc, p, rng, rng.nextInt(12) == 0 ? ParticleTypes.END_ROD : null, 1, 18, 1, 12, 0.004);
            }
            case MazePlan.BLOOM -> mote(mc, p, rng, rng.nextInt(2) == 0 ? ParticleTypes.CHERRY_LEAVES : null, 2, 18, 4, 16, 0.0);
            case MazeMood.DEAD_GLADE -> mote(mc, p, rng, ParticleTypes.WHITE_ASH, 4, 20, 0, 8, 0.0);
            default -> mote(mc, p, rng, rng.nextInt(3) == 0 ? ParticleTypes.END_ROD : null, 1, 20, 0, 9, 0.01);
        }
        if (MazeMood.rain() > 0.2f && MazeMood.place() >= 0) {
            // Between the walls it comes down them more than between them.
            mote(mc, p, rng, ParticleTypes.RAIN, 5, 14, 0, 0.3, 0.0);
            mote(mc, p, rng, ParticleTypes.FALLING_WATER, 4, 16, 6, 18, 0.0);
        }
        if (MazeMood.shift() > 0.3f && MazeMood.place() >= 0) {
            mote(mc, p, rng, ParticleTypes.ASH, 14, 16, 0, 12, 0.0);
        }
    }

    /** A few of something, somewhere in the open air round the player. */
    private static void mote(Minecraft mc, LocalPlayer p, RandomSource rng, ParticleOptions kind, int count,
                             double wide, double low, double high, double rise) {
        if (kind == null) {
            return;
        }
        for (int i = 0; i < count; i++) {
            double x = p.getX() + (rng.nextDouble() - 0.5) * 2 * wide;
            double y = p.getY() + low + rng.nextDouble() * (high - low);
            double z = p.getZ() + (rng.nextDouble() - 0.5) * 2 * wide;
            if (mc.level.getBlockState(BlockPos.containing(x, y, z)).isAir()) {
                mc.level.addParticle(kind, x, y, z, 0.0, rise, 0.0);
            }
        }
    }

    // ------------------------------------------------------------------
    // What you can hear
    // ------------------------------------------------------------------

    private static void listen(Minecraft mc, LocalPlayer p) {
        RandomSource rng = mc.level.random;
        if (MazeMood.rain() > 0.4f && MazeMood.place() >= 0 && mc.level.getGameTime() % 14 == 0) {
            mc.level.playLocalSound(p.getX(), p.getY() + 6, p.getZ(), SoundEvents.WEATHER_RAIN_ABOVE,
                    SoundSource.WEATHER, 0.35f * MazeMood.rain(), 0.55f + rng.nextFloat() * 0.1f, false);
        }
        if (--soundIn > 0) {
            return;
        }
        soundIn = 90 + rng.nextInt(190);
        boolean night = MazeMood.day() < 0.35f;
        SoundEvent what;
        float volume = 0.5f;
        float pitch = 0.8f + rng.nextFloat() * 0.3f;
        switch (MazeMood.place()) {
            case MazePlan.HIVE -> what = SoundEvents.AMBIENT_CRIMSON_FOREST_ADDITIONS.value();
            case MazePlan.RUSTWORKS -> what = SoundEvents.AMBIENT_BASALT_DELTAS_ADDITIONS.value();
            case MazePlan.OVERGROWTH -> {
                what = rng.nextBoolean() ? SoundEvents.AZALEA_LEAVES_FALL : SoundEvents.CAVE_VINES_STEP;
                pitch *= 0.7f;
            }
            case MazePlan.BONEYARD -> what = SoundEvents.AMBIENT_SOUL_SAND_VALLEY_ADDITIONS.value();
            case MazePlan.CISTERN -> {
                what = SoundEvents.POINTED_DRIPSTONE_DRIP_WATER;
                volume = 1.0f;
                soundIn = 14 + rng.nextInt(50);
            }
            case MazePlan.FROST -> {
                what = SoundEvents.AMETHYST_BLOCK_CHIME;
                volume = 0.35f;
                pitch = 0.5f + rng.nextFloat() * 0.25f;
            }
            case MazePlan.HOLLOW -> {
                what = rng.nextInt(3) == 0 ? SoundEvents.AMBIENT_WARPED_FOREST_ADDITIONS.value()
                        : SoundEvents.AMETHYST_BLOCK_RESONATE;
                pitch *= 0.8f;
            }
            case MazePlan.BLOOM -> what = SoundEvents.CHERRY_LEAVES_FALL;
            case MazeMood.GLADE -> {
                double water = GladeLand.shore(p.getBlockX(), p.getBlockZ());
                if (water < 14.0) {
                    // Down by the lake: it laps in the day, and there are frogs in it at night.
                    what = night ? SoundEvents.FROG_AMBIENT : SoundEvents.WATER_AMBIENT;
                    volume = night ? 0.22f : 0.12f;
                    soundIn = night ? 50 + rng.nextInt(120) : 40 + rng.nextInt(60);
                } else if (night) {
                    what = SoundEvents.CAMPFIRE_CRACKLE;
                    volume = 0.15f;
                } else {
                    return;
                }
            }
            default -> what = SoundEvents.AMBIENT_CAVE.value();
        }
        // The night is the same everywhere.
        if (night && MazeMood.place() >= 0 && rng.nextInt(4) == 0) {
            what = SoundEvents.AMBIENT_CAVE.value();
        }
        // Somewhere over the walls, never beside you.
        double turn = rng.nextDouble() * Mth.TWO_PI;
        mc.level.playLocalSound(p.getX() + Math.cos(turn) * 9, p.getY() + 3, p.getZ() + Math.sin(turn) * 9,
                what, SoundSource.AMBIENT, volume, pitch, false);
    }

    // ------------------------------------------------------------------
    // Where you are
    // ------------------------------------------------------------------

    private static void arrive(Minecraft mc) {
        if (cardLeft > 0 && mc.screen == null) {
            cardLeft--;
        }
        int now = MazeMood.place();
        if (now != nextPlace) {
            nextPlace = now;
            nextFor = 0;
            return;
        }
        // The lane has an announcement of its own, and it is a good deal louder.
        if (++nextFor != SETTLED || now == shownPlace || now == MazeMood.WAY_OUT) {
            return;
        }
        boolean first = SEEN.add(now);
        if (now == MazeMood.GLADE && !first) {
            shownPlace = now;
            return;
        }
        shownPlace = now;
        cardLength = first ? CARD_FIRST : CARD_AGAIN;
        cardLeft = cardLength;
        if (first && now != MazeMood.GLADE) {
            mc.player.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5f, 0.5f);
        }
    }

    private static String lineOf(int place) {
        return switch (place) {
            case MazeMood.GLADE -> "Home. The doors shut at dusk.";
            case MazeMood.DEAD_GLADE -> "Somebody was here before you.";
            default -> MazePlan.line(place);
        };
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!here() || mc.options.hideGui) {
            return;
        }
        MazeStatePayload s = ClientMazeState.active() ? ClientMazeState.state() : null;
        GuiGraphics g = event.getGuiGraphics();
        if (s != null && s.changingSeconds() >= 0) {
            // What the Changing looks like from the inside.
            float beat = 0.5f + 0.5f * Mth.sin(mc.level.getGameTime() * 0.25f);
            vignette(g, 0x3FA02A, 0.30f + 0.25f * beat);
        }
        if (cardLeft <= 0 || mc.screen != null || !ClientAbyssState.isHudVisible()) {
            return;
        }
        float t = (cardLength - cardLeft + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / cardLength;
        float a = Mth.clamp(Math.min(t / 0.14f, (1.0f - t) / 0.22f), 0.0f, 1.0f);
        if (a <= 0.03f) {
            return;
        }
        boolean first = cardLength == CARD_FIRST;
        int cx = g.guiWidth() / 2;
        int y = (int) (g.guiHeight() * 0.27f);
        int hue = UiKit.alpha(MazeMood.hueOf(shownPlace), (int) (a * 255));
        String name = spaced(MazeMood.nameOf(shownPlace).toUpperCase(java.util.Locale.ROOT));
        float scale = first ? 2.0f : 1.4f;
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1.0f);
        g.drawCenteredString(mc.font, name, 0, 0, hue);
        g.pose().popPose();
        int half = (int) (mc.font.width(name) * scale / 2 * Mth.clamp(t / 0.2f, 0.0f, 1.0f));
        int rule = y + (int) (11 * scale);
        g.fill(cx - half, rule, cx + half, rule + 1, UiKit.alpha(MazeMood.hueOf(shownPlace), (int) (a * 150)));
        if (first) {
            g.drawCenteredString(mc.font, lineOf(shownPlace), cx, rule + 7,
                    UiKit.alpha(UiKit.TEXT_DIM, (int) (a * 255)));
        }
    }

    private static String spaced(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            out.append(i > 0 ? " " : "").append(s.charAt(i));
        }
        return out.toString();
    }

    private static void vignette(GuiGraphics g, int rgb, float strength) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        int a = (int) (Mth.clamp(strength, 0, 1) * 200) << 24;
        int edge = Math.min(w, h) / 4;
        g.fillGradient(0, 0, w, edge, a | rgb, rgb);
        g.fillGradient(0, h - edge, w, h, rgb, a | rgb);
        UiKit.hGradient(g, 0, 0, edge, h, a | rgb, rgb);
        UiKit.hGradient(g, w - edge, 0, w, h, rgb, a | rgb);
    }

    /** Which wall the raid is at. */
    static String wall(int raid) {
        return switch ((raid - 1) % 4) {
            case 0 -> "north";
            case 1 -> "east";
            case 2 -> "south";
            default -> "west";
        };
    }

    /** One short line on what to be doing about it. */
    static String objective(MazeStatePayload s) {
        BlockPos at = Minecraft.getInstance().player.blockPosition();
        boolean home = MazeData.inGlade(Math.floorDiv(at.getX(), MazeData.CELL), Math.floorDiv(at.getZ(), MazeData.CELL));
        if (s.escapeSeconds() >= 0) {
            return "Follow the light out";
        }
        if (s.changingSeconds() >= 0) {
            return "Serum, or a Med-jack";
        }
        if (s.raid() != 0) {
            return !home ? "They are at the Glade"
                    : s.raid() > 4 ? "Block up the hole" : "Get to the " + wall(s.raid()) + " wall";
        }
        if (s.job().isEmpty()) {
            return "Take a trade";
        }
        if (!s.doorsOpen()) {
            return home ? "Sleep, or keep watch" : "Crouch. They can hear";
        }
        if (ClientMazeState.doorSeconds() <= 150) {
            return home ? "Stay in. File orders" : "Get back to the Glade";
        }
        return home ? "Out by any door" : "Find the open gate";
    }
}
