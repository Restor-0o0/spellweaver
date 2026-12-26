package com.restor.magicka.enemy;

import com.restor.magicka.SpellDefinition;

import net.minecraft.server.level.ServerPlayer;

/** Implemented by enemies that can react to incoming player spells. */
public interface SpellDamageModifier {
    float spellDamage(ServerPlayer caster, SpellDefinition spell, float amount, boolean brittle);
}
