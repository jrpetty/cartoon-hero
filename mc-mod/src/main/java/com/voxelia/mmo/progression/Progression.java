package com.voxelia.mmo.progression;

import com.voxelia.mmo.config.VoxeliaConfig;
import com.voxelia.mmo.network.MilestonePacket;
import com.voxelia.mmo.network.VoxeliaNetwork;
import com.voxelia.mmo.registry.VoxeliaAttachments;
import com.voxelia.mmo.skill.PlayerSkills;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.SkillCurve;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** The single entry point for awarding skill XP and reacting to level-ups. */
public final class Progression {
    private Progression() {}

    // Players whose XP changed this tick. They're synced once at the end of it, so a
    // burst of awards (Excavate breaking a hundred blocks) is one update, not a hundred.
    private static final Set<UUID> UNSYNCED = new LinkedHashSet<>();

    public static void grant(ServerPlayer player, Skill skill, int baseXp) {
        if (baseXp <= 0) return;
        // Creative and spectator play never trains skills (or tops a leaderboard), and
        // neither does a machine acting as a player — another mod's block breaker or
        // deployer — which would otherwise farm XP into a leaderboard entry of its own.
        if (player.isCreative() || player.isSpectator() || player instanceof FakePlayer) return;
        double mult = VoxeliaConfig.xpMultiplier() * TalentLogic.xpBonus(player, skill);
        int amount = Math.max(1, (int) Math.round(baseXp * mult));

        PlayerSkills skills = player.getData(VoxeliaAttachments.PLAYER_SKILLS.get());
        int before = skills.getLevel(skill);
        skills.addXp(skill, amount);
        // re-set to flag the attachment dirty for persistence
        player.setData(VoxeliaAttachments.PLAYER_SKILLS.get(), skills);

        int after = skills.getLevel(skill);
        if (after > before) onLevelUp(player, skill, before, after);

        UNSYNCED.add(player.getUUID());
    }

    /** End of each server tick: sends everyone whose XP changed their new totals. */
    public static void flushSyncs(MinecraftServer server) {
        if (UNSYNCED.isEmpty()) return;
        for (UUID id : UNSYNCED) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) VoxeliaNetwork.syncTo(p);
        }
        UNSYNCED.clear();
    }

    /** Drops pending syncs (when the server stops). */
    public static void clearAll() {
        UNSYNCED.clear();
    }

    /**
     * One big XP grant can jump several levels at once (low levels, treasure, admin
     * grants). The level-up line is said once, for the new level; everything tied to a
     * specific level — milestones, talent points, perk unlocks — is checked for every
     * level crossed, so a jump past one can't swallow its announcement.
     */
    private static void onLevelUp(ServerPlayer player, Skill skill, int from, int level) {
        SkillEffects.apply(player);
        LeaderboardStore.record(player);
        VoxeliaNetwork.syncPerks(player);
        // Hover the line to see what the skill gives you now. Every 50th level is a
        // milestone: gold stars and a bigger sound. Level 500 tells the whole server.
        boolean milestone = level / 50 > from / 50; // crossed a multiple of 50
        Component perks = Component.literal(skill.display() + " " + level).withStyle(ChatFormatting.GOLD)
            .append(Component.literal("\n" + SkillStats.describe(player, skill, level).replace(", ", "\n"))
                .withStyle(ChatFormatting.AQUA));
        Component line = Component.literal(milestone
                ? "★ " + skill.display() + " reached level " + level + "! ★"
                : skill.display() + " reached level " + level + "!")
            .withStyle(style -> style.withColor(milestone ? ChatFormatting.GOLD : ChatFormatting.YELLOW)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, perks)));
        player.sendSystemMessage(Component.literal("")
            .append(Component.literal("[Voxelia] ").withStyle(ChatFormatting.GOLD))
            .append(line));
        if (milestone) {
            player.level().playSound(null, player.blockPosition(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7f, 1.0f);
        } else {
            player.level().playSound(null, player.blockPosition(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.2f);
        }
        if (level >= SkillCurve.MAX_LEVEL && from < SkillCurve.MAX_LEVEL && player.getServer() != null) {
            Component mastered = Component.literal("")
                .append(Component.literal("✦ ").withStyle(ChatFormatting.GOLD))
                .append(Component.literal(player.getGameProfile().getName()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" has mastered " + skill.display() + " — level " + level + "! ✦")
                    .withStyle(ChatFormatting.GOLD));
            for (ServerPlayer other : player.getServer().getPlayerList().getPlayers()) {
                other.sendSystemMessage(mastered);
            }
        }
        VoxeliaAdvancements.checkLevels(player);

        // A talent point lands every N levels — say so, or it sits unnoticed.
        int per = TalentLogic.levelsPerPoint();
        int points = per > 0 ? level / per - from / per : 0;
        if (points > 0) {
            String earned = points == 1 ? "Talent point" : points + " talent points";
            player.sendSystemMessage(Component.literal("")
                .append(Component.literal("[Voxelia] ").withStyle(ChatFormatting.GOLD))
                .append(Component.literal(earned + " earned in " + skill.display() + "! ")
                    .withStyle(ChatFormatting.GREEN))
                .append(Component.literal("Open your skills and pick Menu ▸ Talent Tree to spend "
                        + (points == 1 ? "it." : "them."))
                    .withStyle(ChatFormatting.GRAY)));
            player.displayClientMessage(
                Component.literal("✦ +" + points + " " + skill.display() + " talent point" + (points == 1 ? "" : "s"))
                    .withStyle(ChatFormatting.GREEN), true);
            player.level().playSound(null, player.blockPosition(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.9f);
        }

        // Level-gated perks used to arrive in silence — announce each one.
        for (int lv = from + 1; lv <= level; lv++) {
            for (Milestones.Kind kind : Milestones.at(skill, lv)) {
                PacketDistributor.sendToPlayer(player, new MilestonePacket(skill.ordinal(), kind.ordinal(), lv));
                player.sendSystemMessage(Component.literal("")
                    .append(Component.literal("[Voxelia] ").withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(perkName(skill, kind) + " unlocked! ")
                        .withStyle(ChatFormatting.AQUA))
                    .append(Component.literal("(" + skill.display() + " " + lv + ")")
                        .withStyle(ChatFormatting.GRAY)));
            }
        }

        // celebratory particles
        if (player.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                player.getX(), player.getY() + 1.0, player.getZ(), 24, 0.5, 0.7, 0.5, 0.05);
        }
    }

    /** Chat-side name for a perk; the toast builds its own richer wording client-side. */
    private static String perkName(Skill skill, Milestones.Kind kind) {
        return switch (kind) {
            case ABILITY -> skill.abilityName();
            case HASTE -> "Haste";
            case TELEKINESIS -> "Telekinesis";
            case LAST_STAND -> "Last Stand";
            case WELL_FED -> "Well Fed";
        };
    }
}
