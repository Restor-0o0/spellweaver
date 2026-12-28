package com.restor.magicka.mixin;

import com.restor.magicka.PolymorphManager;
import com.restor.magicka.ScrollDrops;
import com.restor.magicka.UndeadMinions;
import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.LivingAttackEvent;
import com.restor.magicka.compat.event.LivingEvent;
import com.restor.magicka.compat.event.LivingExperienceDropEvent;
import com.restor.magicka.compat.event.LivingHurtEvent;
import com.restor.magicka.compat.event.MobEffectEvent;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    private static final ThreadLocal<Boolean> MAGICKA_IN_DAMAGE = ThreadLocal.withInitial(() -> false);

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void magicka$incomingDamage(
            DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (MAGICKA_IN_DAMAGE.get()) return;
        LivingEntity self = (LivingEntity) (Object) this;
        LivingAttackEvent attack = new LivingAttackEvent(self, source, amount);
        MAGICKA_IN_DAMAGE.set(true);
        try {
            NeoForge.EVENT_BUS.post(attack);
        } finally {
            MAGICKA_IN_DAMAGE.set(false);
        }
        if (attack.isCanceled()) {
            cir.setReturnValue(false);
            return;
        }
        LivingHurtEvent hurt = new LivingHurtEvent(self, source, amount);
        MAGICKA_IN_DAMAGE.set(true);
        try {
            NeoForge.EVENT_BUS.post(hurt);
        } finally {
            MAGICKA_IN_DAMAGE.set(false);
        }
        if (hurt.isCanceled()) {
            cir.setReturnValue(false);
            return;
        }
        if (hurt.getAmount() != amount) {
            MAGICKA_IN_DAMAGE.set(true);
            try {
                cir.setReturnValue(self.hurt(source, hurt.getAmount()));
            } finally {
                MAGICKA_IN_DAMAGE.set(false);
            }
        }
    }

    @Inject(method = "actuallyHurt", at = @At("TAIL"))
    private void magicka$damaged(DamageSource source, float amount, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(
                new com.restor.magicka.compat.event.LivingDamageEvent.Post(
                        (LivingEntity) (Object) this, source, amount));
    }

    @Inject(method = "getExperienceReward", at = @At("RETURN"), cancellable = true)
    private void magicka$experience(CallbackInfoReturnable<Integer> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        LivingExperienceDropEvent event =
                new LivingExperienceDropEvent(self, null, cir.getReturnValue());
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) cir.setReturnValue(0);
        else if (event.getDroppedExperience() != cir.getReturnValue())
            cir.setReturnValue(event.getDroppedExperience());
    }

    @Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
    private void magicka$deathDrops(DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (PolymorphManager.blocksDrops(self) || UndeadMinions.blocksDrops(self)) {
            ci.cancel();
            return;
        }
        ScrollDrops.dropAtDeath(self, source);
    }

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"))
    private void magicka$effectAdded(MobEffectInstance instance, Entity source, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue()) && instance != null)
            NeoForge.EVENT_BUS.post(new MobEffectEvent.Added((LivingEntity) (Object) this, instance.getEffect(), instance));
    }

    @Inject(method = "removeEffect(Lnet/minecraft/world/effect/MobEffect;)Z", at = @At("RETURN"))
    private void magicka$effectRemoved(MobEffect effect, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue()))
            NeoForge.EVENT_BUS.post(new MobEffectEvent.Remove((LivingEntity) (Object) this, effect, null));
    }

    @Inject(method = "onEffectRemoved", at = @At("HEAD"))
    private void magicka$effectExpired(MobEffectInstance instance, CallbackInfo ci) {
        if (instance != null)
            NeoForge.EVENT_BUS.post(new MobEffectEvent.Expired((LivingEntity) (Object) this, instance.getEffect(), instance));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void magicka$tick(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent((LivingEntity) (Object) this));
    }
}
