package com.restor.magicka.enemy;

import net.minecraft.world.damagesource.DamageSource;

/** Implemented by enemies that modify non-spell damage before it is applied. */
public interface PhysicalDamageModifier {
    float physicalDamage(DamageSource source, float amount);
}
