package com.gadgets.showcase;

import net.neoforged.fml.common.Mod;

/**
 * Dev-only companion mod that photographs Gadgets in a real client.
 *
 * <p>Loaded by the {@code showcase} Gradle run and nothing else; the Gadgets
 * jar never contains it. All behaviour lives in {@link ShowcaseDriver}, which
 * does nothing unless the {@code GADGETS_SHOWCASE} environment variable is set,
 * so an accidental load is harmless.
 */
@Mod(ShowcaseMod.MODID)
public class ShowcaseMod {
    public static final String MODID = "gadgets_showcase";
}
