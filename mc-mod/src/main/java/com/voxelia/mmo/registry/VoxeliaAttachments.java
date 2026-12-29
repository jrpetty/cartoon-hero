package com.voxelia.mmo.registry;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.skill.MobMastery;
import com.voxelia.mmo.skill.PlacedBlocks;
import com.voxelia.mmo.skill.PlayerSkills;
import com.voxelia.mmo.skill.PlayerTalents;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/** Registers the mod's data attachments: per-player progression and per-chunk placed blocks. */
public final class VoxeliaAttachments {
    private VoxeliaAttachments() {}

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, VoxeliaMMO.MOD_ID);

    public static final Supplier<AttachmentType<PlayerSkills>> PLAYER_SKILLS =
        ATTACHMENTS.register("player_skills", () ->
            AttachmentType.builder(PlayerSkills::new)
                .serialize(PlayerSkills.CODEC)
                .copyOnDeath()
                .build());

    public static final Supplier<AttachmentType<MobMastery>> MOB_MASTERY =
        ATTACHMENTS.register("mob_mastery", () ->
            AttachmentType.builder(MobMastery::new)
                .serialize(MobMastery.CODEC)
                .copyOnDeath()
                .build());

    /**
     * Per-chunk record of player-placed blocks that would otherwise pay XP when broken.
     * Empty records aren't written, so untouched chunks carry nothing.
     */
    public static final Supplier<AttachmentType<PlacedBlocks>> PLACED_BLOCKS =
        ATTACHMENTS.register("placed_blocks", () ->
            AttachmentType.builder(PlacedBlocks::new)
                .serialize(PlacedBlocks.CODEC, placed -> !placed.isEmpty())
                .build());

    public static final Supplier<AttachmentType<PlayerTalents>> PLAYER_TALENTS =
        ATTACHMENTS.register("player_talents", () ->
            AttachmentType.builder(PlayerTalents::new)
                .serialize(PlayerTalents.CODEC)
                .copyOnDeath()
                .build());
}
