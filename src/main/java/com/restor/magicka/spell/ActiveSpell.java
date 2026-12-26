package com.restor.magicka.spell;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** One server-owned runtime instance advanced once per level tick. */
public interface ActiveSpell {
    ServerPlayer caster();

    boolean tick();

    default void dispose() {}

    default void charge(Vec3 point, double radius) {}
}
