package com.cartoonhero;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Right-click to transform into Hero Mode (see {@link HeroAbilities#transform}).
 * The tooltip teaches the controls, naming whatever keys the player has bound.
 */
public class HeroEmblemItem extends Item {
    public HeroEmblemItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            HeroAbilities.transform(player, this);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.cartoonhero.hero_emblem").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.cartoonhero.hero_emblem.moves").withStyle(ChatFormatting.AQUA));
        tooltip.add(move("double_jump", Component.keybind("key.jump")));
        tooltip.add(move("dash", Component.keybind(HeroAbilities.DASH_KEY_NAME)));
        tooltip.add(move("ground_pound", Component.keybind("key.sneak")));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    private static Component move(String name, Component key) {
        return Component.translatable("tooltip.cartoonhero.hero_emblem." + name, key.copy().withStyle(ChatFormatting.YELLOW))
                .withStyle(ChatFormatting.GRAY);
    }
}
