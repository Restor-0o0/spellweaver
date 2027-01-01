package com.restor.magicka.effect;

import com.google.gson.JsonObject;
import com.restor.magicka.EffectGraph;
import com.restor.magicka.MagicConstructionManager;
import com.restor.magicka.MiningMagic;
import com.restor.magicka.RevivalManager;
import com.restor.magicka.SpellBalance;
import com.restor.magicka.SpellRuntime;
import com.restor.magicka.SupportMagic;
import com.restor.magicka.UndeadMinions;
import com.restor.magicka.WorldMagic;

import java.util.List;

/** Built-in effects that act on the world, blocks, summons and delayed spell events. */
public final class WorldEffects {
    public static List<Effect> all() {
        return List.of(
                new IgniteGround(),
                new DestroyBlocks(),
                new MineBlocks(),
                new MagmaGround(),
                new MagmaCrust(),
                new SteamCloud(),
                new HeaveBlocks(),
                new BrittleTerrain(),
                new GrowPlants(),
                new ConvertHealthToMana(),
                new ConjureItem(),
                new SummonUndead(),
                new RaiseDead(),
                new PlaceLight(),
                new LightPath(),
                new LightRing(),
                new PlaceGlowstone(),
                new Reveal(),
                new Extinguish(),
                new Revive(),
                new CreateConstruction(),
                new SpawnZone(),
                new SpawnProjectile(),
                new ChainTargets());
    }

    private WorldEffects() {}

    private static final class IgniteGround implements Effect {
        public String type() {
            return "ignite_ground";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            WorldMagic.ignite(ctx.caster(), ctx.point(), EffectGraph.number(node, "radius", 2));
        }
    }

    private static final class DestroyBlocks implements Effect {
        public String type() {
            return "destroy_blocks";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            WorldMagic.destroy(
                    ctx.caster(),
                    ctx.point(),
                    (int) EffectGraph.number(node, "budget", 1),
                    EffectGraph.number(node, "radius", 1),
                    ctx.spell().ultimate());
        }
    }

    private static final class MineBlocks implements Effect {
        public String type() {
            return "mine_blocks";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            if (ctx.fraction() < 1.0) {
                MiningMagic.mineStream(
                        ctx.caster(),
                        ctx.point(),
                        EffectGraph.text(node, "mode", "single"),
                        (int) EffectGraph.number(node, "budget", 1),
                        (int) EffectGraph.number(node, "depth", 1),
                        EffectGraph.number(node, "radius", 0),
                        (int) EffectGraph.number(node, "tier", 0),
                        node.has("smelt") && node.get("smelt").getAsBoolean(),
                        node.has("bulk_only") && node.get("bulk_only").getAsBoolean(),
                        node.has("universal") && node.get("universal").getAsBoolean(),
                        ctx.fraction());
                return;
            }
            MiningMagic.mine(
                    ctx.caster(),
                    ctx.point(),
                    EffectGraph.text(node, "mode", "single"),
                    (int) EffectGraph.number(node, "budget", 1),
                    (int) EffectGraph.number(node, "depth", 1),
                    EffectGraph.number(node, "radius", 0),
                    (int) EffectGraph.number(node, "tier", 0),
                    node.has("smelt") && node.get("smelt").getAsBoolean(),
                    node.has("bulk_only") && node.get("bulk_only").getAsBoolean(),
                    node.has("universal") && node.get("universal").getAsBoolean());
        }
    }

    private static final class MagmaGround implements Effect {
        public String type() {
            return "magma_ground";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            WorldMagic.magmaGround(
                    ctx.caster(),
                    ctx.point(),
                    EffectGraph.number(node, "radius", 2),
                    (int) EffectGraph.number(node, "duration_ticks", 120));
        }
    }

    private static final class MagmaCrust implements Effect {
        public String type() {
            return "magma_crust";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            WorldMagic.magmaCrust(ctx.caster(), ctx.point(), EffectGraph.number(node, "radius", 2));
        }
    }

    private static final class SteamCloud implements Effect {
        public String type() {
            return "steam_cloud";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            WorldMagic.steamCloud(ctx.caster(), ctx.point(), EffectGraph.number(node, "radius", 2));
        }
    }

    private static final class HeaveBlocks implements Effect {
        public String type() {
            return "heave_blocks";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            WorldMagic.heave(
                    ctx.caster(),
                    ctx.point(),
                    (int) EffectGraph.number(node, "budget", 8),
                    EffectGraph.number(node, "radius", 3),
                    EffectGraph.number(node, "lift", .6));
        }
    }

    private static final class BrittleTerrain implements Effect {
        public String type() {
            return "brittle_terrain";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            WorldMagic.brittle(ctx.caster(), ctx.point(), EffectGraph.number(node, "radius", 2));
        }
    }

    private static final class GrowPlants implements Effect {
        public String type() {
            return "grow_plants";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            WorldMagic.grow(ctx.caster(), ctx.point(), (int) EffectGraph.number(node, "budget", 1));
        }
    }

    private static final class ConvertHealthToMana implements Effect {
        public String type() {
            return "convert_health_to_mana";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            if (ctx.allowSpawn()) SpellBalance.convertHealthToMana(ctx.caster());
        }
    }

    private static final class ConjureItem implements Effect {
        public String type() {
            return "conjure_item";
        }

        public void validate(JsonObject node) {
            if (net.minecraft.resources.ResourceLocation.tryParse(
                            EffectGraph.text(node, "item", ""))
                    == null)
                throw new IllegalArgumentException(
                        "Invalid conjured item " + EffectGraph.text(node, "item", ""));
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            if (ctx.allowSpawn())
                SupportMagic.conjureItem(
                        ctx.caster(),
                        EffectGraph.text(node, "item", ""),
                        (int) EffectGraph.number(node, "count", 1));
        }
    }

    private static final class SummonUndead implements Effect {
        public String type() {
            return "summon_undead";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            if (!ctx.allowSpawn()) return;
            UndeadMinions.summon(
                    ctx.caster(),
                    ctx.caster().position(),
                    EffectGraph.text(node, "entity", "minecraft:zombie"),
                    (int) EffectGraph.number(node, "count", 1)
                            + (int) ctx.spell().number("summon_extra", 0),
                    (int) EffectGraph.number(node, "duration_ticks", 600),
                    ctx.spell().number("summon_health", 1));
        }
    }

    private static final class RaiseDead implements Effect {
        public String type() {
            return "raise_dead";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            if (!ctx.allowSpawn()) return;
            RevivalManager.raise(
                    ctx.caster(),
                    ctx.caster().position(),
                    EffectGraph.number(node, "radius", ctx.spell().number("radius", 6)),
                    (int) EffectGraph.number(node, "count", 3)
                            + (int) ctx.spell().number("summon_extra", 0),
                    (int) EffectGraph.number(node, "duration_ticks", 900),
                    ctx.spell().number("summon_health", 1));
        }
    }

    private static final class PlaceLight implements Effect {
        public String type() {
            return "place_light";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            SupportMagic.light(ctx.caster(), ctx.point(), EffectGraph.number(node, "offset_y", 0));
        }
    }

    private static final class LightPath implements Effect {
        public String type() {
            return "light_path";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            SupportMagic.path(
                    ctx.caster(),
                    ctx.point(),
                    EffectGraph.number(node, "spacing", 6),
                    (int) EffectGraph.number(node, "count", 8));
        }
    }

    private static final class LightRing implements Effect {
        public String type() {
            return "light_ring";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            SupportMagic.ring(
                    ctx.caster(),
                    ctx.point(),
                    EffectGraph.number(node, "radius", 5),
                    (int) EffectGraph.number(node, "count", 6));
        }
    }

    private static final class PlaceGlowstone implements Effect {
        public String type() {
            return "place_glowstone";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            SupportMagic.glowstone(
                    ctx.caster(), ctx.point(), EffectGraph.number(node, "offset_y", 0));
        }
    }

    private static final class Reveal implements Effect {
        public String type() {
            return "reveal";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            SupportMagic.reveal(
                    ctx.caster(),
                    ctx.point(),
                    EffectGraph.number(node, "radius", 24),
                    (int) EffectGraph.number(node, "duration_ticks", 600));
        }
    }

    private static final class Extinguish implements Effect {
        public String type() {
            return "extinguish";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            SupportMagic.extinguish(
                    ctx.caster(), ctx.point(), EffectGraph.number(node, "radius", 5));
        }
    }

    private static final class Revive implements Effect {
        public String type() {
            return "revive";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            RevivalManager.revive(
                    ctx.caster(),
                    ctx.point(),
                    ctx.spell().number("radius", 3),
                    (float) EffectGraph.number(node, "health_fraction", .3));
        }
    }

    private static final class CreateConstruction implements Effect {
        public String type() {
            return "create_construction";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            if (ctx.allowSpawn())
                MagicConstructionManager.start(ctx.caster(), ctx.spell(), ctx.self(), ctx.point());
        }
    }

    private static final class SpawnZone implements Effect {
        public String type() {
            return "spawn_zone";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            if (ctx.allowSpawn())
                SpellRuntime.zone(
                        ctx.caster(),
                        ctx.spell(),
                        ctx.point(),
                        (int) EffectGraph.number(node, "duration_ticks", 100),
                        EffectGraph.number(node, "radius", 2),
                        false,
                        false);
        }
    }

    private static final class SpawnProjectile implements Effect {
        public String type() {
            return "spawn_projectile";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            if (ctx.allowSpawn())
                SpellRuntime.projectile(
                        ctx.caster(), ctx.spell(), ctx.point(), ctx.caster().getLookAngle(), false);
        }
    }

    private static final class ChainTargets implements Effect {
        public String type() {
            return "chain_targets";
        }

        public void world(EffectContext.World ctx, JsonObject node) {
            SpellRuntime.chain(
                    ctx.caster(),
                    ctx.spell(),
                    ctx.point(),
                    (int) EffectGraph.number(node, "count", 4),
                    EffectGraph.number(node, "range", 4),
                    (float) EffectGraph.number(node, "amount", 2));
        }
    }
}
