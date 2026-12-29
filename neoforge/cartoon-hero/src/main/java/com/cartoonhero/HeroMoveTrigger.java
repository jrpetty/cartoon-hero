package com.cartoonhero;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;

/**
 * Advancement criterion {@code cartoonhero:hero_move}: fires when a hero
 * transforms or lands a move. The advancements built on it double as an
 * in-game tutorial for the controls.
 */
public class HeroMoveTrigger extends SimpleCriterionTrigger<HeroMoveTrigger.TriggerInstance> {
    public enum Move implements StringRepresentable {
        TRANSFORM("transform"),
        DOUBLE_JUMP("double_jump"),
        DASH("dash"),
        GROUND_POUND("ground_pound");

        public static final Codec<Move> CODEC = StringRepresentable.fromEnum(Move::values);
        private final String name;

        Move(String name) {
            this.name = name;
        }

        static Move of(HeroAbility ability) {
            return switch (ability) {
                case DOUBLE_JUMP -> DOUBLE_JUMP;
                case DASH -> DASH;
                case GROUND_POUND -> GROUND_POUND;
            };
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    @Override
    public Codec<TriggerInstance> codec() {
        return TriggerInstance.CODEC;
    }

    /** @param hits enemies struck by the move (0 for moves that don't hit) */
    public void trigger(ServerPlayer player, Move move, int hits) {
        trigger(player, instance -> instance.matches(move, hits));
    }

    public record TriggerInstance(Optional<ContextAwarePredicate> player, Optional<Move> move, MinMaxBounds.Ints hits)
            implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<TriggerInstance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(TriggerInstance::player),
                Move.CODEC.optionalFieldOf("move").forGetter(TriggerInstance::move),
                MinMaxBounds.Ints.CODEC.optionalFieldOf("hits", MinMaxBounds.Ints.ANY).forGetter(TriggerInstance::hits)
        ).apply(instance, TriggerInstance::new));

        boolean matches(Move move, int hits) {
            return this.move.map(m -> m == move).orElse(true) && this.hits.matches(hits);
        }
    }
}
