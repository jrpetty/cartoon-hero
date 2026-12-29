package com.jrpetty.aztecabyss.registry;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;

/**
 * Custom sound events for the Abyss. Each maps to an .ogg under
 * {@code assets/aztecabyss/sounds/} declared in {@code sounds.json}. All of
 * them are the mod's own, synthesised by {@code tools/art/sounds.py}; replace a
 * file with another of the same name to use different audio without any code
 * changes.
 */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, AztecAbyssConstants.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> ROUND_START = register("round_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROUND_CLEAR = register("round_clear");
    public static final DeferredHolder<SoundEvent, SoundEvent> AMBIENT_DREAD = register("ambient_dread");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEARTBEAT = register("heartbeat");
    public static final DeferredHolder<SoundEvent, SoundEvent> RITUAL_PROGRESS = register("ritual_progress");
    public static final DeferredHolder<SoundEvent, SoundEvent> RITUAL_COMPLETE = register("ritual_complete");
    public static final DeferredHolder<SoundEvent, SoundEvent> PLAYER_DOWNED = register("player_downed");
    public static final DeferredHolder<SoundEvent, SoundEvent> PLAYER_REVIVED = register("player_revived");

    /** The skull whistle: a boss is here, or something as bad. */
    public static final DeferredHolder<SoundEvent, SoundEvent> DEATH_WHISTLE = register("death_whistle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLAM = register("slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> OMEN = register("omen");
    public static final DeferredHolder<SoundEvent, SoundEvent> NOVA = register("nova");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLESSING_OFFER = register("blessing_offer");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLESSING_TAKE = register("blessing_take");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLESSING_LEGEND = register("blessing_legend");
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT = register("hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRIT = register("crit");
    public static final DeferredHolder<SoundEvent, SoundEvent> KILL = register("kill");
    public static final DeferredHolder<SoundEvent, SoundEvent> STREAK = register("streak");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRIEVER_IDLE = register("griever_idle");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRIEVER_ROAR = register("griever_roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRIEVER_DEATH = register("griever_death");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRIEVER_STEP = register("griever_step");
    /** Three loops of one length, played together; see the client's AbyssMusic. */
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CALM = register("music_calm");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DRUMS = register("music_drums");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_FURY = register("music_fury");
    /** The Maze's three: the Glade by day, the walls by night, a Griever close by. */
    public static final DeferredHolder<SoundEvent, SoundEvent> MAZE_DAY = register("maze_day");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAZE_NIGHT = register("maze_night");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAZE_CHASE = register("maze_chase");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUND_EVENTS.register(name, () ->
                SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, name)));
    }

    private ModSounds() {
    }

    public static void register(IEventBus modEventBus) {
        SOUND_EVENTS.register(modEventBus);
    }
}
