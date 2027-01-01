package com.restor.magicka;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.restor.magicka.effect.Effect;
import com.restor.magicka.effect.EffectContext;
import com.restor.magicka.effect.EffectRegistry;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Public facade over the effect registry: validation, graph streaming and target/world dispatch.
 */
public final class EffectGraph {
    public static void validate(JsonObject node, int depth) {
        String type = text(node, "type", "");
        Effect effect = EffectRegistry.get(type);
        if (effect == null || depth > 6)
            throw new IllegalArgumentException("Invalid effect graph node " + type);
        if (node.has("status"))
            MagicStatuses.Status.valueOf(
                    text(node, "status", "").toUpperCase(java.util.Locale.ROOT));
        effect.validate(node);
        for (var field : node.entrySet())
            if (field.getValue().isJsonPrimitive()
                    && field.getValue().getAsJsonPrimitive().isNumber()) {
                double value = field.getValue().getAsDouble();
                if (!Double.isFinite(value) || Math.abs(value) > 72000)
                    throw new IllegalArgumentException("Invalid effect number " + field.getKey());
            }
        if (node.has("effects")) {
            if (node.getAsJsonArray("effects").size() > 64)
                throw new IllegalArgumentException("Effect graph too large");
            for (JsonElement child : node.getAsJsonArray("effects"))
                validate(child.getAsJsonObject(), depth + 1);
        }
    }

    public static String text(JsonObject n, String key, String fallback) {
        return n.has(key) ? n.get(key).getAsString() : fallback;
    }

    public static double number(JsonObject n, String key, double fallback) {
        return n.has(key) ? n.get(key).getAsDouble() : fallback;
    }

    public static List<JsonObject> children(JsonObject node) {
        return node.has("effects")
                ? node.getAsJsonArray("effects").asList().stream()
                        .map(JsonElement::getAsJsonObject)
                        .toList()
                : List.of();
    }

    public static boolean canHarm(ServerPlayer caster, LivingEntity target) {
        if (caster == target) return true;
        if (target instanceof Player other && !caster.canHarmPlayer(other)) return false;
        return MagicConfig.FRIENDLY_FIRE.get()
                || (!(target instanceof Player)
                        && !caster.isAlliedTo(target)
                        && !target.isAlliedTo(caster));
    }

    public static boolean ally(ServerPlayer caster, LivingEntity target) {
        return target == caster
                || UndeadMinions.ownedBy(target, caster)
                || LegendMagic.charmedBy(target, caster)
                || target.isAlliedTo(caster)
                || caster.isAlliedTo(target)
                || target instanceof Player;
    }

    public static void entity(
            ServerPlayer caster,
            LivingEntity target,
            SpellDefinition spell,
            List<JsonObject> graph,
            Vec3 origin,
            boolean self) {
        if (!target.isAlive() || target.isSpectator()) return;
        boolean frozen =
                MagicStatuses.has(target, MagicStatuses.Status.FROZEN)
                        || MagicStatuses.has(target, MagicStatuses.Status.BRITTLE);
        float damage = executeEntity(caster, target, spell, graph, origin, self, frozen);
        manaRegen(target, spell);
        if (damage > 0 && canHarm(caster, target)) {
            if (target instanceof Player && (target != caster || !self))
                damage *= MagicConfig.PLAYER_DAMAGE.get().floatValue();
            if (target == caster && !self) damage *= MagicConfig.selfHarmScale();
            com.restor.magicka.enemy.MagicEnemies.hurt(
                    target,
                    target == caster
                            ? caster.damageSources().magic()
                            : caster.damageSources().indirectMagic(caster, caster),
                    damage,
                    caster,
                    spell,
                    frozen);
            if (!target.isAlive()) DeathFx.play(target, spell.formula());
            Conduction.puddle(caster, target, spell, graph, origin);
        }
    }

    private static void manaRegen(LivingEntity target, SpellDefinition spell) {
        int life = spell.formula().life();
        if (life > 0 && target instanceof ServerPlayer player && target.isAlive())
            MagicStatuses.apply(
                    player,
                    MagicStatuses.Status.MANA_REGENERATING,
                    140 + 40 * Math.min(3, life),
                    Math.min(5, life));
    }

    private static final Set<String> STREAM_DAMAGE = Set.of("deal_damage", "drain_life", "heal");

    public static void stream(
            ServerPlayer caster,
            LivingEntity target,
            SpellDefinition spell,
            List<JsonObject> graph,
            Vec3 origin,
            double fraction,
            boolean periodic) {
        if (!target.isAlive() || target.isSpectator()) return;
        List<JsonObject> streamed = streamGraph(graph, fraction, periodic);
        if (streamed.isEmpty()) return;
        boolean frozen =
                MagicStatuses.has(target, MagicStatuses.Status.FROZEN)
                        || MagicStatuses.has(target, MagicStatuses.Status.BRITTLE);
        float damage = executeEntity(caster, target, spell, streamed, origin, false, frozen);
        if (periodic) manaRegen(target, spell);
        if (damage > 0 && canHarm(caster, target)) {
            if (target instanceof Player) damage *= MagicConfig.PLAYER_DAMAGE.get().floatValue();
            if (target == caster) damage *= MagicConfig.selfHarmScale();
            Vec3 velocity = target.getDeltaMovement();
            boolean silent = target.isSilent(), marked = target.hurtMarked;
            target.invulnerableTime = 0;
            target.setSilent(true);
            try {
                com.restor.magicka.enemy.MagicEnemies.hurt(
                        target,
                        target == caster
                                ? caster.damageSources().magic()
                                : caster.damageSources().indirectMagic(caster, caster),
                        damage,
                        caster,
                        spell,
                        frozen);
            } finally {
                target.setSilent(silent);
                target.setDeltaMovement(velocity);
                target.hurtMarked = marked;
            }
            if (!target.isAlive()) DeathFx.play(target, spell.formula());
            if (periodic) Conduction.puddle(caster, target, spell, graph, origin);
        }
    }

    private static List<JsonObject> streamGraph(
            List<JsonObject> graph, double fraction, boolean periodic) {
        List<JsonObject> out = new ArrayList<>();
        for (JsonObject node : graph) {
            String type = text(node, "type", "");
            if (STREAM_DAMAGE.contains(type)) {
                JsonObject copy = node.deepCopy();
                copy.addProperty("amount", number(copy, "amount", 1) * fraction);
                out.add(copy);
            } else if (type.equals("conditional")) {
                List<JsonObject> children = streamGraph(children(node), fraction, periodic);
                if (children.isEmpty()) continue;
                JsonObject copy = node.deepCopy();
                JsonArray array = new JsonArray();
                for (JsonObject child : children) array.add(child);
                copy.add("effects", array);
                out.add(copy);
            } else if (periodic) out.add(node);
        }
        return out;
    }

    private static float executeEntity(
            ServerPlayer caster,
            LivingEntity target,
            SpellDefinition spell,
            List<JsonObject> graph,
            Vec3 origin,
            boolean self,
            boolean frozen) {
        return EffectRegistry.affectEntity(
                new EffectContext.Entity(caster, target, spell, origin, self, frozen), graph);
    }

    public static void world(
            ServerPlayer caster,
            SpellDefinition spell,
            List<JsonObject> graph,
            Vec3 point,
            boolean self,
            boolean allowSpawn) {
        world(caster, spell, graph, point, self, allowSpawn, 1.0);
    }

    public static void world(
            ServerPlayer caster,
            SpellDefinition spell,
            List<JsonObject> graph,
            Vec3 point,
            boolean self,
            boolean allowSpawn,
            double fraction) {
        FusionRules.world(caster, spell, point, self);
        EffectRegistry.affectWorld(
                new EffectContext.World(caster, spell, point, self, allowSpawn, fraction), graph);
    }

    private EffectGraph() {}
}
