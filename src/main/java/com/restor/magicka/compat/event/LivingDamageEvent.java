package com.restor.magicka.compat.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

public class LivingDamageEvent extends LivingEvent {
    private final DamageSource source;
    private final float amount;

    public LivingDamageEvent(LivingEntity entity, DamageSource source, float amount) {
        super(entity);
        this.source = source;
        this.amount = amount;
    }

    public DamageSource getSource() {
        return source;
    }

    public float getAmount() {
        return amount;
    }

    public static class Post extends LivingDamageEvent {
        public Post(LivingEntity entity, DamageSource source, float amount) {
            super(entity, source, amount);
        }
    }

    public static class Pre extends LivingDamageEvent {
        public Pre(LivingEntity entity, DamageSource source, float amount) {
            super(entity, source, amount);
        }
    }
}
