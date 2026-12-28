package com.restor.magicka.compat.event;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

public class LivingChangeTargetEvent extends LivingEvent {
    private final LivingEntity newTarget;

    public LivingChangeTargetEvent(Mob entity, LivingEntity newTarget) {
        super(entity);
        this.newTarget = newTarget;
    }

    public LivingEntity getNewAboutToBeSetTarget() {
        return newTarget;
    }

    public LivingEntity getNewTarget() {
        return newTarget;
    }
}
// alias added separately
