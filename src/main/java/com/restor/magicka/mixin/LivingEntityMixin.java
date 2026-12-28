package com.restor.magicka.mixin;

import com.restor.magicka.PolymorphManager;
import com.restor.magicka.ScrollDrops;
import com.restor.magicka.UndeadMinions;
import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.LivingExperienceDropEvent;
import com.restor.magicka.compat.event.LivingIncomingDamageEvent;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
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

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void magicka$incomingDamage(
            ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (MAGICKA_IN_DAMAGE.get()) return;
        LivingEntity self = (LivingEntity) (Object) this;
        LivingIncomingDamageEvent event = new LivingIncomingDamageEvent(self, source, amount);
        MAGICKA_IN_DAMAGE.set(true);
        try {
            NeoForge.EVENT_BUS.post(event);
        } finally {
            MAGICKA_IN_DAMAGE.set(false);
        }
        if (event.isCanceled()) {
            cir.setReturnValue(false);
            return;
        }
        if (event.getAmount() != amount) {
            MAGICKA_IN_DAMAGE.set(true);
            try {
                cir.setReturnValue(self.hurtServer(level, source, event.getAmount()));
            } finally {
                MAGICKA_IN_DAMAGE.set(false);
            }
        }
    }

    @Inject(
            method = "getExperienceReward(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)I",
            at = @At("RETURN"),
            cancellable = true)
    private void magicka$experience(
            ServerLevel level, Entity killer, CallbackInfoReturnable<Integer> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        LivingExperienceDropEvent event =
                new LivingExperienceDropEvent(
                        self,
                        killer instanceof net.minecraft.world.entity.player.Player p ? p : null,
                        cir.getReturnValue());
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) cir.setReturnValue(0);
        else if (event.getDroppedExperience() != cir.getReturnValue())
            cir.setReturnValue(event.getDroppedExperience());
    }

    @Inject(
            method = "dropAllDeathLoot(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void magicka$deathDrops(ServerLevel level, DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (PolymorphManager.blocksDrops(self) || UndeadMinions.blocksDrops(self)) {
            ci.cancel();
            return;
        }
        ScrollDrops.dropAtDeath(self, source);
    }
}
