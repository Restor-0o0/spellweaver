package com.restor.magicka.effect;

import com.google.gson.JsonObject;
import com.restor.magicka.EffectGraph;
import com.restor.magicka.FusionRules;
import com.restor.magicka.MagicConfig;
import com.restor.magicka.MagicGear;
import com.restor.magicka.MagicStatuses;
import com.restor.magicka.MobResistances;
import com.restor.magicka.PolymorphManager;
import com.restor.magicka.SpellRuntime;
import com.restor.magicka.SupportMagic;
import com.restor.magicka.WorldMagic;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/** Built-in effects that touch living targets; shared effects also implement their world side. */
public final class EntityEffects {
    public static List<Effect> all() {
        return List.of(
                new DealDamage(),
                new Heal(),
                new DrainLife(),
                new SetWet(),
                new ModifyTemperature(),
                new AddCharge(),
                new ApplyStatus(),
                new ApplyMobEffect(),
                new ThermalShock(),
                new Rebirth(),
                new Polymorph(),
                new RemoveStatus(),
                new ApplyForce(),
                new Conditional(),
                new Delay());
    }

    private EntityEffects() {}

    private static final class DealDamage implements Effect {
        public String type() {
            return "deal_damage";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            if (!EffectGraph.canHarm(ctx.caster(), ctx.target())) return 0;
            String element = EffectGraph.text(node, "element", "arcane");
            boolean wet =
                    ctx.target().isInWaterOrBubble()
                            || MagicStatuses.has(ctx.target(), MagicStatuses.Status.WET);
            double multiplier =
                    element.equals("lightning") && wet
                            ? 2
                            : element.equals("earth") && ctx.frozen()
                                    ? 2
                                    : element.equals("fire") && wet ? .5 : 1;
            if (element.equals("death") && ctx.target().isInvertedHealAndHarm()) multiplier *= .1;
            double amount = EffectGraph.number(node, "amount", 1);
            return (float) (amount * multiplier * MobResistances.multiplier(ctx.target(), element));
        }
    }

    private static final class Heal implements Effect {
        public String type() {
            return "heal";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            ctx.target()
                    .heal(
                            MagicGear.heal(
                                    ctx.caster(),
                                    ctx.target(),
                                    (float) EffectGraph.number(node, "amount", 1)));
            return 0;
        }
    }

    private static final class DrainLife implements Effect {
        public String type() {
            return "drain_life";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            if (!EffectGraph.canHarm(ctx.caster(), ctx.target()) || ctx.target() == ctx.caster())
                return 0;
            double amount = EffectGraph.number(node, "amount", 1);
            double scale = ctx.target().isInvertedHealAndHarm() ? .1 : 1;
            ctx.caster().heal((float) (amount * scale * EffectGraph.number(node, "fraction", .5)));
            return (float) (amount * scale * MobResistances.multiplier(ctx.target(), "death"));
        }
    }

    private static final class SetWet implements Effect {
        public String type() {
            return "set_wet";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            MagicStatuses.apply(
                    ctx.target(),
                    MagicStatuses.Status.WET,
                    (int) EffectGraph.number(node, "duration_ticks", 100),
                    1);
            return 0;
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            SupportMagic.extinguish(
                    ctx.caster(), ctx.point(), Math.clamp(ctx.spell().number("radius", 2), 2, 4));
            if (ctx.allowSpawn()
                    && ctx.spell().shape() != com.restor.magicka.SpellShape.BEAM
                    && ctx.spell().shape() != com.restor.magicka.SpellShape.SPRAY)
                SpellRuntime.wetZone(
                        ctx.caster(),
                        ctx.point(),
                        Math.min(2, ctx.spell().number("radius", 1)),
                        (int) EffectGraph.number(node, "duration_ticks", 160));
        }
    }

    private static final class ModifyTemperature implements Effect {
        public String type() {
            return "modify_temperature";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            double amount = EffectGraph.number(node, "amount", 1);
            if (EffectGraph.canHarm(ctx.caster(), ctx.target())
                    && !MagicGear.blocked(ctx.caster(), ctx.target(), type(), amount))
                MagicStatuses.temperature(ctx.target(), amount);
            return 0;
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            WorldMagic.temperature(
                    ctx.caster(), ctx.point(), EffectGraph.number(node, "amount", 0), ctx.spell());
        }
    }

    private static final class AddCharge implements Effect {
        public String type() {
            return "add_charge";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            double amount = EffectGraph.number(node, "amount", 1);
            if (EffectGraph.canHarm(ctx.caster(), ctx.target())
                    && !MagicGear.blocked(ctx.caster(), ctx.target(), type(), amount))
                MagicStatuses.charge(ctx.target(), amount);
            return 0;
        }
    }

    private static final class ApplyStatus implements Effect {
        private static final Set<String> SUPPORTIVE =
                Set.of("regenerating", "mana_regenerating", "stone_shell", "slow_falling", "haste");

        public String type() {
            return "apply_status";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            String status = EffectGraph.text(node, "status", "");
            if (status.equals("withering") && ctx.target().isInvertedHealAndHarm()) return 0;
            if (SUPPORTIVE.contains(status) || EffectGraph.canHarm(ctx.caster(), ctx.target())) {
                MagicStatuses.apply(
                        ctx.target(),
                        status,
                        (int) EffectGraph.number(node, "duration_ticks", 100),
                        (int) EffectGraph.number(node, "strength", 1));
                MagicGear.status(ctx.caster(), ctx.target(), status);
            }
            return 0;
        }
    }

    private static final class ApplyMobEffect implements Effect {
        public String type() {
            return "apply_effect";
        }

        public void validate(JsonObject node) {
            if (net.minecraft.resources.ResourceLocation.tryParse(
                            EffectGraph.text(node, "effect", ""))
                    == null)
                throw new IllegalArgumentException(
                        "Invalid mob effect " + EffectGraph.text(node, "effect", ""));
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            SupportMagic.effect(
                    ctx.caster(),
                    ctx.target(),
                    EffectGraph.text(node, "effect", ""),
                    (int) EffectGraph.number(node, "duration_ticks", 100),
                    (int) EffectGraph.number(node, "strength", 1));
            return 0;
        }
    }

    private static final class ThermalShock implements Effect {
        public String type() {
            return "thermal_shock";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            if (!EffectGraph.canHarm(ctx.caster(), ctx.target())) return 0;
            LivingEntity target = ctx.target();
            int ticks = (int) EffectGraph.number(node, "duration_ticks", 100);
            float damage = 0;
            if (MagicStatuses.has(target, MagicStatuses.Status.BURNING)
                    || MagicStatuses.has(target, MagicStatuses.Status.FROZEN)) {
                MagicStatuses.remove(target, MagicStatuses.Status.BURNING);
                MagicStatuses.remove(target, MagicStatuses.Status.FROZEN);
                damage = (float) EffectGraph.number(node, "amount", 1);
                if (target.level() instanceof ServerLevel level)
                    com.restor.magicka.EpicMagic.fx(
                            level,
                            ParticleTypes.EXPLOSION,
                            target.getX(),
                            target.getY() + target.getBbHeight() * .5,
                            target.getZ(),
                            1,
                            0,
                            0,
                            0,
                            0);
            }
            MagicStatuses.apply(target, MagicStatuses.Status.BRITTLE, ticks, 1);
            return damage;
        }
    }

    private static final class Rebirth implements Effect {
        public String type() {
            return "rebirth";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            if (EffectGraph.canHarm(ctx.caster(), ctx.target())
                    && !(ctx.target() instanceof Player))
                FusionRules.markRebirth(
                        ctx.caster(),
                        ctx.target(),
                        (int) EffectGraph.number(node, "duration_ticks", 100));
            return 0;
        }
    }

    private static final class Polymorph implements Effect {
        public String type() {
            return "polymorph";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            PolymorphManager.apply(
                    ctx.caster(),
                    ctx.target(),
                    EffectGraph.text(node, "entity", "minecraft:sheep"),
                    (int) EffectGraph.number(node, "duration_ticks", 100),
                    node.has("allow_large_targets")
                            && node.get("allow_large_targets").getAsBoolean());
            return 0;
        }
    }

    private static final class RemoveStatus implements Effect {
        public String type() {
            return "remove_status";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            MagicStatuses.remove(
                    ctx.target(),
                    MagicStatuses.Status.valueOf(
                            EffectGraph.text(node, "status", "")
                                    .toUpperCase(java.util.Locale.ROOT)));
            return 0;
        }
    }

    private static final class ApplyForce implements Effect {
        public String type() {
            return "apply_force";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            if (!EffectGraph.canHarm(ctx.caster(), ctx.target())) return 0;
            LivingEntity target = ctx.target();
            Vec3 direction = target.position().subtract(ctx.origin()).normalize();
            if (direction.lengthSqr() < .001) direction = ctx.caster().getLookAngle();
            double amount = EffectGraph.number(node, "amount", 1);
            double lift = EffectGraph.number(node, "lift", 0);
            if (target instanceof Player && (target != ctx.caster() || !ctx.self())) {
                amount *= MagicConfig.PLAYER_KNOCKBACK;
                lift = lift * MagicConfig.PLAYER_KNOCKBACK + .1;
            }
            target.push(direction.x * amount, lift, direction.z * amount);
            target.hurtMarked = true;
            return 0;
        }
    }

    private static final class Conditional implements Effect {
        public String type() {
            return "conditional";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            boolean passes =
                    switch (EffectGraph.text(node, "condition", "")) {
                        case "wet" -> MagicStatuses.has(ctx.target(), MagicStatuses.Status.WET);
                        case "was_frozen", "brittle" -> ctx.frozen();
                        case "self" -> ctx.self();
                        case "low_health" ->
                                ctx.target().getHealth() < ctx.target().getMaxHealth() * .2F;
                        case "ally" -> EffectGraph.ally(ctx.caster(), ctx.target());
                        case "undead" -> ctx.target().isInvertedHealAndHarm();
                        default -> false;
                    };
            return passes ? EffectRegistry.affectEntity(ctx, EffectGraph.children(node)) : 0;
        }
    }

    private static final class Delay implements Effect {
        public String type() {
            return "delay";
        }

        public float entity(EffectContext.Entity ctx, JsonObject node) {
            int ticks = Math.clamp((int) EffectGraph.number(node, "ticks", 20), 1, 1200);
            SpellRuntime.delay(
                    ctx.caster(),
                    ticks,
                    () -> {
                        if (ctx.target().isAlive() && ctx.target().level() == ctx.caster().level())
                            EffectGraph.entity(
                                    ctx.caster(),
                                    ctx.target(),
                                    ctx.spell(),
                                    EffectGraph.children(node),
                                    ctx.origin(),
                                    ctx.self());
                    });
            return 0;
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            if (!ctx.allowSpawn()) return;
            SpellRuntime.delay(
                    ctx.caster(),
                    (int) EffectGraph.number(node, "ticks", 20),
                    () ->
                            EffectGraph.world(
                                    ctx.caster(),
                                    ctx.spell(),
                                    EffectGraph.children(node),
                                    ctx.point(),
                                    ctx.self(),
                                    false));
        }
    }
}
