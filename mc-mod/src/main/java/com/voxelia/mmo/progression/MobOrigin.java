package com.voxelia.mmo.progression;

import com.voxelia.mmo.config.VoxeliaConfig;
import net.minecraft.world.entity.Entity;

/**
 * Where a mob came from, saved in its own NBT so it survives chunk reloads. Mobs from
 * spawners and breeding pay reduced XP (they're what XP farms are built from), mobs
 * from spawn eggs, dispensers and /summon pay nothing, and everything else — natural
 * spawns, trial spawners, raids, structures — pays in full.
 */
public final class MobOrigin {
    private MobOrigin() {}

    private static final String KEY = "voxelia_origin";
    /** Spawner, breeding, released from a bucket. */
    public static final String FARMED = "farmed";
    /** Spawn egg, dispenser, /summon. */
    public static final String CONJURED = "conjured";

    public static void mark(Entity entity, String origin) {
        entity.getPersistentData().putString(KEY, origin);
    }

    /** Carries a mob's origin over to what it became (a conversion, or a slime's split). */
    public static void copy(Entity from, Entity to) {
        String origin = from.getPersistentData().getString(KEY);
        if (!origin.isEmpty()) to.getPersistentData().putString(KEY, origin);
    }

    /** The share of normal XP this mob is worth: 1 for wild mobs, less for farmed ones. */
    public static double xpMultiplier(Entity entity) {
        String origin = entity.getPersistentData().getString(KEY);
        if (FARMED.equals(origin)) return VoxeliaConfig.farmedMobXpMultiplier();
        if (CONJURED.equals(origin)) return 0.0;
        return 1.0;
    }
}
