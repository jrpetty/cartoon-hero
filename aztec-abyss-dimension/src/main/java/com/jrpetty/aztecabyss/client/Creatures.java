package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.client.model.CreatureRig;
import com.jrpetty.aztecabyss.client.model.DevourerMesh;
import com.jrpetty.aztecabyss.client.model.DevourerRig;
import com.jrpetty.aztecabyss.client.model.GrieverMesh;
import com.jrpetty.aztecabyss.client.model.GrieverRig;
import com.jrpetty.aztecabyss.client.model.WarlordMesh;
import com.jrpetty.aztecabyss.client.model.WarlordRig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.warden.Warden;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

/**
 * Which mobs are really the mod's own creatures, and the bodies to draw them with.
 *
 * <p>A Griever is a spider on the server and a boss is a ravager or a warden,
 * and the only mark of it a client can see is the scoreboard team each is put
 * on: the server's own tags on an entity are never sent. Anything not on one of
 * those teams is left entirely to vanilla, so a cave spider in the overworld is
 * still a cave spider.
 */
public final class Creatures {

    /** The team every Griever is put on when it is dressed. */
    private static final String GRIEVER_TEAM = "aztecabyss_griever";
    /** The team a boss is put on when it arrives. */
    public static final String BOSS_TEAM = "aztecabyss_boss";

    private static final ModelLayerLocation GRIEVER = layer("griever");
    private static final ModelLayerLocation WARLORD = layer("warlord");
    private static final ModelLayerLocation DEVOURER = layer("devourer");

    private static CreatureRig griever;
    private static CreatureRig warlord;
    private static CreatureRig devourer;

    private Creatures() {
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(
                ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, name), "main");
    }

    /** The body for this mob, or null if it is an ordinary one. */
    private static CreatureRig rigFor(LivingEntity e) {
        if (e instanceof Spider s) {
            return isGriever(s) ? griever : null;
        }
        if (e instanceof Ravager && onTeam(e, BOSS_TEAM)) {
            return warlord;
        }
        if (e instanceof Warden && onTeam(e, BOSS_TEAM)) {
            return devourer;
        }
        return null;
    }

    private static boolean onTeam(LivingEntity e, String name) {
        var team = e.getTeam();
        return team != null && name.equals(team.getName());
    }

    /**
     * Whether a spider, as the client knows it, is one of the maze's. The team
     * first; the name as a fallback for a server where something else has
     * reshuffled the scoreboard - "GRIEVER" is the name every one is given.
     */
    static boolean isGriever(Spider entity) {
        if (onTeam(entity, GRIEVER_TEAM)) {
            return true;
        }
        var name = entity.getCustomName();
        return name != null && name.getString().contains("GRIEVER");
    }

    @EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {

        private Setup() {
        }

        @SubscribeEvent
        public static void onLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(GRIEVER, GrieverMesh::create);
            event.registerLayerDefinition(WARLORD, WarlordMesh::create);
            event.registerLayerDefinition(DEVOURER, DevourerMesh::create);
        }

        /** Baked here because this runs again on every resource reload, when old meshes go stale. */
        @SubscribeEvent
        public static void onBake(EntityRenderersEvent.AddLayers event) {
            var models = event.getEntityModels();
            griever = new GrieverRig(models.bakeLayer(GRIEVER));
            warlord = new WarlordRig(models.bakeLayer(WARLORD));
            devourer = new DevourerRig(models.bakeLayer(DEVOURER));
        }
    }

    @EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static final class Draw {

        private Draw() {
        }

        /** How far each Griever's legs had swung when last looked at. */
        private static final java.util.Map<Integer, Float> SWUNG = new java.util.HashMap<>();

        /**
         * Footfalls, heard as the legs that make them come down.
         *
         * <p>Worked out here rather than sent: the server does not know where a
         * leg is, and a step a tenth of a second off the leg you are looking at
         * is worse than no step. Half a dozen feet land in every full swing.
         */
        @SubscribeEvent
        public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null || mc.isPaused()) {
                SWUNG.clear();
                return;
            }
            java.util.Set<Integer> seen = new java.util.HashSet<>();
            for (Spider s : mc.level.getEntitiesOfClass(Spider.class, mc.player.getBoundingBox().inflate(30.0),
                    Creatures::isGriever)) {
                seen.add(s.getId());
                float now = s.walkAnimation.position();
                Float before = SWUNG.put(s.getId(), now);
                if (before != null && s.walkAnimation.speed() > 0.08F && Math.floor(now / 1.15F) != Math.floor(before / 1.15F)) {
                    float big = s.getScale();
                    mc.level.playLocalSound(s.getX(), s.getY(), s.getZ(),
                            com.jrpetty.aztecabyss.registry.ModSounds.GRIEVER_STEP.get(),
                            net.minecraft.sounds.SoundSource.HOSTILE, Math.min(1.0F, 0.25F + big * 0.15F),
                            1.35F - big * 0.15F + mc.level.random.nextFloat() * 0.12F, false);
                }
            }
            SWUNG.keySet().retainAll(seen);
        }

        @SubscribeEvent
        public static void onRender(RenderLivingEvent.Pre<?, ?> event) {
            LivingEntity e = event.getEntity();
            CreatureRig rig = rigFor(e);
            if (rig == null) {
                return;
            }
            event.setCanceled(true);
            if (e.isInvisibleTo(Minecraft.getInstance().player)) {
                return;
            }
            rig.draw(e, event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(),
                    event.getPackedLight());
        }
    }
}
