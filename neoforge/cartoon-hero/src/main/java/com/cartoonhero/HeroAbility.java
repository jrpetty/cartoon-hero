package com.cartoonhero;

/** The moves a hero can request from the server. Ordinals are the wire format, so append only. */
public enum HeroAbility {
    DOUBLE_JUMP,
    DASH,
    GROUND_POUND;

    public float cost() {
        return switch (this) {
            case DOUBLE_JUMP -> HeroConfig.DOUBLE_JUMP_COST.getAsInt();
            case DASH -> HeroConfig.DASH_COST.getAsInt();
            case GROUND_POUND -> HeroConfig.GROUND_POUND_COST.getAsInt();
        };
    }
}
