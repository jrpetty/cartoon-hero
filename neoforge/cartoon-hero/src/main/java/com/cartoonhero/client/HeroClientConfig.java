package com.cartoonhero.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Per-player presentation options; gameplay balance lives in the server config. */
public final class HeroClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue SCREEN_SHAKE;
    public static final ModConfigSpec.BooleanValue SPEED_LINES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        SCREEN_SHAKE = builder
                .comment("Shake the camera briefly when your ground pound lands.")
                .define("screen_shake", true);
        SPEED_LINES = builder
                .comment("Draw comic speed lines at the screen edges when you dash or transform.")
                .define("speed_lines", true);
        SPEC = builder.build();
    }

    private HeroClientConfig() {
    }
}
