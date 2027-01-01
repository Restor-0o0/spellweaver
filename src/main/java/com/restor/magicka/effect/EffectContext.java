package com.restor.magicka.effect;

import com.restor.magicka.SpellDefinition;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Immutable input for one effect evaluation; entity and world graphs share the spell and caster.
 */
public interface EffectContext {
    ServerPlayer caster();

    SpellDefinition spell();

    record Entity(
            ServerPlayer caster,
            LivingEntity target,
            SpellDefinition spell,
            Vec3 origin,
            boolean self,
            boolean frozen)
            implements EffectContext {}

    record World(
            ServerPlayer caster,
            SpellDefinition spell,
            Vec3 point,
            boolean self,
            boolean allowSpawn,
            double fraction)
            implements EffectContext {
        public World(
                ServerPlayer caster,
                SpellDefinition spell,
                Vec3 point,
                boolean self,
                boolean allowSpawn) {
            this(caster, spell, point, self, allowSpawn, 1.0);
        }
    }
}
