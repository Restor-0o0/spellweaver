package com.restor.magicka.compat.event;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public class MobEffectEvent extends LivingEvent {
    private final Holder<MobEffect> effect;
    private final MobEffectInstance effectInstance;

    public MobEffectEvent(LivingEntity entity, Holder<MobEffect> effect, MobEffectInstance instance) {
        super(entity);
        this.effect = effect;
        this.effectInstance = instance;
    }

    public Holder<MobEffect> getEffect() {
        return effect;
    }

    public MobEffectInstance getEffectInstance() {
        return effectInstance;
    }

    public static class Added extends MobEffectEvent {
        public Added(LivingEntity entity, Holder<MobEffect> effect, MobEffectInstance instance) {
            super(entity, effect, instance);
        }
    }

    public static class Remove extends MobEffectEvent {
        public Remove(LivingEntity entity, Holder<MobEffect> effect, MobEffectInstance instance) {
            super(entity, effect, instance);
        }
    }

    public static class Expired extends MobEffectEvent {
        public Expired(LivingEntity entity, Holder<MobEffect> effect, MobEffectInstance instance) {
            super(entity, effect, instance);
        }
    }
}
