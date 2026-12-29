package com.cartoonhero;

import java.util.function.Supplier;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, CartoonHero.MODID);

    // Not copied on death: a respawned hero starts with a full meter.
    public static final Supplier<AttachmentType<HeroData>> HERO = ATTACHMENTS.register("hero",
            () -> AttachmentType.builder(() -> new HeroData()).serialize(HeroData.CODEC).build());

    private ModAttachments() {
    }
}
