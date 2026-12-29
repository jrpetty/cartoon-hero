package com.voxelia.mmo.progression;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.registry.VoxeliaAttachments;
import com.voxelia.mmo.skill.PlayerSkills;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.SkillCurve;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The level-milestone advancements (Awakened, Seasoned, Veteran, Grandmaster,
 * Renaissance). Their JSON uses the "impossible" trigger; the mod awards them here
 * on level-up and at login, so players who were already past a milestone when this
 * shipped still get theirs.
 */
public final class VoxeliaAdvancements {
    private VoxeliaAdvancements() {}

    /** Awards every milestone the player has reached and doesn't have yet. */
    public static void checkLevels(ServerPlayer player) {
        PlayerSkills skills = player.getData(VoxeliaAttachments.PLAYER_SKILLS.get());
        int best = 1, lowest = SkillCurve.MAX_LEVEL;
        boolean anyAbility = false;
        for (Skill s : Skill.values()) {
            int lvl = skills.getLevel(s);
            best = Math.max(best, lvl);
            lowest = Math.min(lowest, lvl);
            int at = Milestones.abilityLevel(s);
            if (at > 0 && lvl >= at) anyAbility = true;
        }
        if (anyAbility) award(player, "awakened");
        if (best >= 100) award(player, "seasoned");
        if (best >= 250) award(player, "veteran");
        if (best >= SkillCurve.MAX_LEVEL) award(player, "grandmaster");
        if (lowest >= 100) award(player, "renaissance");
    }

    private static void award(ServerPlayer player, String path) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        AdvancementHolder holder = server.getAdvancements()
            .get(ResourceLocation.fromNamespaceAndPath(VoxeliaMMO.MOD_ID, path));
        if (holder == null) return;
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(holder);
        if (progress.isDone()) return;
        for (String criterion : progress.getRemainingCriteria()) {
            player.getAdvancements().award(holder, criterion);
        }
    }
}
