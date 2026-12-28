package com.restor.magicka.mixin;

import com.restor.magicka.PolymorphManager;
import com.restor.magicka.ScrollDrops;
import com.restor.magicka.UndeadMinions;
import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.LivingAttackEvent;
import com.restor.magicka.compat.event.LivingDamageEvent;
import com.restor.magicka.compat.event.LivingDeathEvent;
import com.restor.magicka.compat.event.LivingDropsEvent;
import com.restor.magicka.compat.event.LivingEvent;
import com.restor.magicka.compat.event.LivingExperienceDropEvent;
import com.restor.magicka.compat.event.LivingHurtEvent;
import com.restor.magicka.compat.event.MobEffectEvent;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Unique private static final ThreadLocal<Boolean> MAGICKA_IN_DAMAGE = ThreadLocal.withInitial(() -> false);
    @Unique private List<ItemEntity> magicka$drops;

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void magicka$hurt(
            DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (MAGICKA_IN_DAMAGE.get()) return;
        LivingEntity self = (LivingEntity) (Object) this;
        MAGICKA_IN_DAMAGE.set(true);
        try {
            LivingAttackEvent attack = new LivingAttackEvent(self, source, amount);
            NeoForge.EVENT_BUS.post(attack);
            if (attack.isCanceled()) {
                cir.setReturnValue(false);
                return;
            }
            LivingHurtEvent hurt = new LivingHurtEvent(self, source, amount);
            NeoForge.EVENT_BUS.post(hurt);
            if (hurt.isCanceled()) {
                cir.setReturnValue(false);
                return;
            }
            if (hurt.getAmount() != amount) {
                cir.setReturnValue(self.hurt(source, hurt.getAmount()));
            }
        } finally {
            MAGICKA_IN_DAMAGE.set(false);
        }
    }

    @Inject(method = "actuallyHurt", at = @At("TAIL"))
    private void magicka$afterDamage(DamageSource source, float amount, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(
                new LivingDamageEvent.Post((LivingEntity) (Object) this, source, amount));
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void magicka$death(DamageSource source, CallbackInfo ci) {
        LivingDeathEvent event = new LivingDeathEvent((LivingEntity) (Object) this, source);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) ci.cancel();
    }

    @Inject(method = "dropExperience", at = @At("HEAD"), cancellable = true)
    private void magicka$experience(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        LivingExperienceDropEvent event =
                new LivingExperienceDropEvent(self, null, self.getExperienceReward());
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) ci.cancel();
    }

    @Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
    private void magicka$dropHead(DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        List<ItemEntity> drops = new ArrayList<>();
        LivingDropsEvent event = new LivingDropsEvent(self, source, drops);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            ci.cancel();
            return;
        }
        magicka$drops = drops;
    }

    @Inject(method = "dropAllDeathLoot", at = @At("TAIL"))
    private void magicka$dropTail(DamageSource source, CallbackInfo ci) {
        if (magicka$drops == null) return;
        LivingEntity self = (LivingEntity) (Object) this;
        for (ItemEntity item : magicka$drops) {
            if (!item.isRemoved()) self.level().addFreshEntity(item);
        }
        magicka$drops = null;
    }

    @Inject(
            method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("RETURN"))
    private void magicka$effectAdded(
            MobEffectInstance instance, Entity source, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue()) && instance != null)
            NeoForge.EVENT_BUS.post(
                    new MobEffectEvent.Added(
                            (LivingEntity) (Object) this, instance.getEffect(), instance));
    }

    @Inject(method = "removeEffect(Lnet/minecraft/world/effect/MobEffect;)Z", at = @At("RETURN"))
    private void magicka$effectRemoved(MobEffect effect, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue()))
            NeoForge.EVENT_BUS.post(
                    new MobEffectEvent.Remove((LivingEntity) (Object) this, effect, null));
    }

    @Inject(method = "onEffectRemoved", at = @At("HEAD"))
    private void magicka$effectExpired(MobEffectInstance instance, CallbackInfo ci) {
        if (instance != null)
            NeoForge.EVENT_BUS.post(
                    new MobEffectEvent.Expired(
                            (LivingEntity) (Object) this, instance.getEffect(), instance));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void magicka$tick(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent((LivingEntity) (Object) this));
    }
}
