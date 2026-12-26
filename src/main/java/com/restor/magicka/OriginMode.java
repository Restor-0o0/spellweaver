package com.restor.magicka;

/** Where a cast originates relative to the caster or aimed target. */
public enum OriginMode {
    CASTER,
    CASTER_FEET,
    CASTER_FRONT,
    AIM_HIT,
    AIM_BLOCK,
    AIM_POINT,
    TARGET_ENTITY,
    UNDER_TARGET,
    CORPSE_TARGET,
    AIM_SURFACE,
    AIM_GROUND
}
