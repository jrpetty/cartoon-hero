package com.jrpetty.mobtrumps.qa;

import com.jrpetty.mobtrumps.MobTrumps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Starts the QA robot once the real client reaches its title screen.
 *
 * <p>This source set is compiled only for the {@code clientQa} run. It is not
 * part of the {@code main} source set, so none of it can reach the shipped jar.
 */
@EventBusSubscriber(modid = MobTrumps.MODID, value = Dist.CLIENT)
public final class QaBoot {

    private static boolean started;

    private QaBoot() {
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (started || !(Minecraft.getInstance().screen instanceof TitleScreen)) {
            return;
        }
        started = true;
        Thread robot = new Thread(new QaScript(), "mobtrumps-qa");
        robot.setDaemon(true);
        robot.start();
    }
}
