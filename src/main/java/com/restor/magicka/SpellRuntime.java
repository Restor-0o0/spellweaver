package com.restor.magicka;

import com.google.gson.JsonObject;
import com.restor.magicka.spell.ActiveSpell;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.*;

/**
 * Server-owned, bounded runtime instances. Vanilla particles carry their visuals to every observer.
 */
public final class SpellRuntime {
    private static final List<ActiveSpell> ACTIVE = new ArrayList<>(), PENDING = new ArrayList<>();
    private static final Map<UUID, ServerPlayer> OWNERS = new HashMap<>();
    private static final Map<ActiveSpell, ServerLevel> LEVELS = new IdentityHashMap<>();
    private static final Map<ActiveSpell, SpellBalance.Cast> CASTS = new IdentityHashMap<>();

    static List<SpellBalance.Cast> activeCasts(ServerPlayer p, String group) {
        return CASTS.values().stream()
                .filter(
                        c ->
                                c.plan != null
                                        && !c.cancelled
                                        && c.owner.equals(p.getUUID())
                                        && c.plan.activeGroup().equals(group))
                .distinct()
                .sorted(Comparator.comparingLong(c -> c.serial))
                .toList();
    }

    static void track(ServerPlayer p, net.minecraft.world.entity.Entity entity) {
        if (SpellBalance.context() != null) add(new TrackedEntity(p, entity));
    }

    private static boolean step(ActiveSpell active) {
        var cast = CASTS.get(active);
        if (cast != null && cast.cancelled) return true;
        boolean[] done = {false};
        SpellBalance.run(cast, () -> done[0] = active.tick());
        return done[0];
    }

    private static boolean add(ActiveSpell value) {
        if (ACTIVE.size() + PENDING.size() >= 2048
                || java.util.stream.Stream.concat(ACTIVE.stream(), PENDING.stream())
                                .filter(a -> a.caster().getUUID().equals(value.caster().getUUID()))
                                .count()
                        >= MagicConfig.MAX_RUNTIME.get()) {
            value.dispose();
            return false;
        }
        if (SpellBalance.context() != null) CASTS.put(value, SpellBalance.context());
        OWNERS.put(value.caster().getUUID(), value.caster());
        LEVELS.put(value, value.caster().serverLevel());
        PENDING.add(value);
        return true;
    }

    public static ServerPlayer owner(ServerLevel level, UUID id) {
        var player = level.getServer().getPlayerList().getPlayer(id);
        if (player == null) player = OWNERS.get(id);
        return player != null && player.level() == level && !player.isRemoved() ? player : null;
    }

    public static Vec3 origin(Player caster, OriginMode mode) {
        return origin(caster, mode, 1);
    }

    public static Vec3 origin(Player caster, OriginMode mode, int size) {
        Vec3 eye = caster.getEyePosition(), look = caster.getLookAngle();
        return switch (mode) {
            case CASTER -> caster.position();
            case CASTER_FEET, UNDER_TARGET -> caster.position();
            case CASTER_FRONT ->
                    BeamPath.castOrigin(
                            caster.level(),
                            caster,
                            eye,
                            look,
                            caster.getYRot(),
                            size,
                            caster.getY());
            default -> SpellAim.hit(caster).getLocation();
        };
    }

    /** Safe hand point for cast particles, projectiles and other origins anchored to the caster. */
    public static Vec3 handPoint(ServerPlayer p, int size) {
        return BeamPath.castOrigin(
                p.level(), p, p.getEyePosition(), p.getLookAngle(), p.getYRot(), size, p.getY());
    }

    private static final double UNLIMITED = 4096;

    /**
     * True when no other element outnumbers this one, so mixed spells keep the behaviour of their
     * main element.
     */
    private static boolean leads(SpellDefinition s, Element element) {
        var f = s.formula();
        int count = f.count(element);
        if (count == 0) return false;
        for (Element other : Element.values())
            if (other != element && f.count(other) > count) return false;
        return true;
    }

    static double reach(ServerPlayer p, SpellDefinition s) {
        for (JsonObject node : s.effects())
            if (node.has("type")
                    && node.get("type").getAsString().equals("mine_blocks")
                    && node.has("reach"))
                return Math.clamp(node.get("reach").getAsDouble(), 1, 128);
        if (s.shape() != SpellShape.SPRAY || !leads(s, Element.FIRE)) return UNLIMITED;
        return Math.clamp(
                (3 + 3 * s.formula().total(Element.FIRE))
                        * MagicStats.power(p, MagicStats.Stat.FIRE),
                4,
                64);
    }

    private static double speed(SpellDefinition s) {
        return Math.clamp(s.number("speed", .8) * (leads(s, Element.EARTH) ? 2 : 1), .1, 4) * 2;
    }

    private static double gravity(SpellDefinition s) {
        return s.number("gravity", 0) * (leads(s, Element.EARTH) ? .25 : 1);
    }

    static List<LivingEntity> near(ServerPlayer p, Vec3 point, double radius) {
        return p.serverLevel()
                .getEntitiesOfClass(
                        LivingEntity.class,
                        new AABB(point, point).inflate(radius),
                        e ->
                                e.isAlive()
                                        && !e.isSpectator()
                                        && e.getBoundingBox().distanceToSqr(point)
                                                <= radius * radius);
    }

    static LivingEntity target(ServerPlayer p) {
        return SpellAim.entity(p, SpellAim.hit(p).getLocation());
    }

    public static boolean mining(SpellDefinition s) {
        return s.effects().stream()
                .anyMatch(
                        node ->
                                node.has("type")
                                        && "mine_blocks".equals(node.get("type").getAsString()));
    }

    public static void cast(ServerPlayer p, SpellDefinition s, boolean self, boolean instant) {
        MagicConstructionManager.instantBuilds = instant;
        try {
            cast(p, s, self);
        } finally {
            MagicConstructionManager.instantBuilds = false;
        }
    }

    static void pulse(ServerPlayer p, SpellDefinition s) {
        Conduction.backfire(p, s, false);
        switch (s.shape()) {
            case BEAM -> beam(p, s, false);
            case SPRAY -> beam(p, s, true);
            case CHAIN -> lightning(p, s);
            default -> cast(p, s, false);
        }
    }

    public static void cast(ServerPlayer p, SpellDefinition s, boolean self) {
        OWNERS.put(p.getUUID(), p);
        Conduction.backfire(p, s, self);
        if (s.formula().life() > 0)
            MagicStatuses.apply(
                    p,
                    MagicStatuses.Status.MANA_REGENERATING,
                    140 + 40 * Math.min(3, s.formula().life()),
                    Math.min(5, s.formula().life()));
        p.serverLevel()
                .playSound(
                        null,
                        p.blockPosition(),
                        net.minecraft.sounds.SoundEvents.EVOKER_CAST_SPELL,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        .22f,
                        1.1f);
        p.serverLevel()
                .playSound(
                        null,
                        p.blockPosition(),
                        SpellVfx.tone(s.formula()),
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        .32f,
                        1.0f);
        if (s.formula().size() >= 5) {
            p.serverLevel()
                    .playSound(
                            null,
                            p.blockPosition(),
                            net.minecraft.sounds.SoundEvents.ENDER_DRAGON_GROWL,
                            net.minecraft.sounds.SoundSource.PLAYERS,
                            .15f,
                            1.3f);
            p.serverLevel()
                    .playSound(
                            null,
                            p.blockPosition(),
                            net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER,
                            net.minecraft.sounds.SoundSource.PLAYERS,
                            .16f,
                            .7f);
        }
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        double reach = reach(p, s);
        Vec3 point =
                reach < UNLIMITED
                                && s.effects().stream()
                                        .anyMatch(
                                                node ->
                                                        node.has("type")
                                                                && node.get("type")
                                                                        .getAsString()
                                                                        .equals("mine_blocks"))
                        ? SpellAim.hit(p, reach).getLocation()
                        : origin(p, s.origin(), s.formula().size());
        if (s.origin() != OriginMode.CASTER
                && s.origin() != OriginMode.CASTER_FEET
                && s.origin() != OriginMode.CASTER_FRONT) {
            LivingEntity aimed = target(p);
            if (aimed != null) point = aimed.position();
        }
        if (s.ultimate()) {
            Vec3 at = self ? p.position() : SpellAim.hit(p).getLocation();
            double radius = Math.clamp(s.number("radius", 5), 3, 10);
            for (int i = 0; i < 3; i++)
                SpellVfx.sigil(
                        p,
                        s.formula(),
                        at.add(0, .2 + i * 3, 0),
                        new Vec3(0, 1, 0),
                        radius * (1 - i * .25),
                        30);
        } else if (!self
                && s.formula().size() >= 3
                && !s.channeled()
                && !s.delivery().has("legend")) SpellVfx.hand(p, s.formula(), mining(s) ? 7 : 12);
        if (LegendMagic.handles(s, self)) {
            LegendMagic.cast(p, s, self);
            return;
        }
        if (self) {
            switch (s.selfMode()) {
                case "nova" -> impact(p, s, p.position(), s.number("radius", 3), true, true);
                case "zone" ->
                        zone(
                                p,
                                s,
                                p.position(),
                                (int) s.number("duration_ticks", 160),
                                s.number("radius", 3),
                                true,
                                false);
                case "construct" -> {
                    EffectGraph.entity(p, p, s, s.selfEffects(), p.position(), true);
                    MagicConstructionManager.start(p, s, true, p.position());
                }
                case "summon" -> summon(p, s, p.position(), true);
                case "dash" -> dash(p, s);
                case "meteor" -> meteor(p, s, p.position(), true);
                default -> {
                    EffectGraph.entity(p, p, s, s.selfEffects(), p.position(), true);
                    EffectGraph.world(p, s, s.selfEffects(), p.position(), true, true);
                }
            }
            return;
        }
        if (point.distanceToSqr(p.getEyePosition()) > reach * reach)
            point = p.getEyePosition().add(p.getLookAngle().scale(reach));
        if (s.shape().construction()) {
            MagicConstructionManager.start(p, s, false, point);
            return;
        }
        if (s.delivery().has("meteor")) {
            meteor(p, s, point, false);
            return;
        }
        if (Deluge.handles(s)) {
            Deluge.cast(p, s);
            return;
        }
        switch (s.shape()) {
            case PROJECTILE, BURST_PROJECTILE -> fan(p, s);
            case BEAM -> beam(p, s, false);
            case SPRAY -> beam(p, s, true);
            case CHAIN -> lightning(p, s);
            case TARGETED_EXPLOSION -> impact(p, s, point, s.number("radius", 3), false, true);
            case TARGETED_ZONE -> {
                if (Fissure.handles(s)) Fissure.open(p, s, point);
                else if (s.delivery().has("row")) row(p, s, point, false);
                else
                    zone(
                            p,
                            s,
                            point,
                            (int) s.number("duration_ticks", 160),
                            s.number("radius", 3),
                            false,
                            false);
            }
            case NOVA -> impact(p, s, p.position(), s.number("radius", 3), false, true, true);
            case DIRECT_TARGET -> {
                LivingEntity victim = target(p);
                if (victim != null && victim.distanceToSqr(p.getEyePosition()) <= reach * reach) {
                    point = victim.position();
                    EffectGraph.entity(p, victim, s, s.effects(), p.position(), false);
                    if (SpellVfx.visual(s, -1) == SpellVfx.CHAINS)
                        SpellVfx.anchored(
                                p,
                                s,
                                SpellVfx.CHAINS,
                                victim,
                                1,
                                (int) s.number("visual_ticks", 60));
                }
                EffectGraph.world(p, s, s.effects(), point, false, true);
            }
            case DASH -> dash(p, s);
            case SUMMON_OBJECT -> summon(p, s, point, false);
            case MINE -> {
                if (s.delivery().has("row")) row(p, s, point, true);
                else
                    zone(
                            p,
                            s,
                            point,
                            (int) s.number("duration_ticks", 200),
                            s.number("radius", 3),
                            false,
                            true);
            }
            default -> throw new IllegalStateException("Unhandled shape " + s.shape());
        }
    }

    static void particles(ServerPlayer p, SpellDefinition s, Vec3 point, int count, double spread) {
        if (!p.serverLevel().hasChunkAt(BlockPos.containing(point))) return;
        int color = ElementBlend.of(s.formula()).color();
        EpicMagic.fx(
                p.serverLevel(),
                new DustParticleOptions(
                        new org.joml.Vector3f(
                                ((color >> 16) & 255) / 255f,
                                ((color >> 8) & 255) / 255f,
                                (color & 255) / 255f),
                        1.1f),
                point.x,
                point.y,
                point.z,
                count,
                spread,
                spread,
                spread,
                .02);
        SpellVfx.particles(p, s, point, Math.max(3, count / 2), spread);
    }

    public static void impact(
            ServerPlayer p,
            SpellDefinition s,
            Vec3 point,
            double radius,
            boolean self,
            boolean spawn) {
        impact(p, s, point, radius, self, spawn, false);
    }

    private static void impact(
            ServerPlayer p,
            SpellDefinition s,
            Vec3 point,
            double radius,
            boolean self,
            boolean spawn,
            boolean spareCaster) {
        radius = Math.clamp(radius, .4, 32);
        List<JsonObject> graph = self ? s.selfEffects() : s.effects();
        for (LivingEntity e : near(p, point, radius))
            if (e != p || self || !spareCaster && MagicConfig.selfHarm())
                EffectGraph.entity(p, e, s, graph, point, self);
        EffectGraph.world(p, s, graph, point, self, spawn);
        particles(p, s, point, 18, radius / 3);
        if (s.delivery().has("ice_surface")) freezeSurface(p, point, radius);
        SpellVfx.cue(p, s, SpellVfx.IMPACT, point, point, radius, 12);
        SpellVfx.sound(p, s, point, true);
    }

    private static Vec3 beamEnd(ServerPlayer p, double reach) {
        return beamEnd(p, reach, false);
    }

    private static Vec3 beamEnd(ServerPlayer p, double reach, boolean fluids) {
        Vec3 from = p.getEyePosition();
        double range = Math.min(reach, 128);
        ClipContext.Fluid fluid = fluids ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE;
        return p.serverLevel()
                .clip(
                        new ClipContext(
                                from,
                                from.add(p.getLookAngle().scale(range)),
                                ClipContext.Block.COLLIDER,
                                fluid,
                                p))
                .getLocation();
    }

    private static Vec3 beamAim(ServerPlayer p, SpellDefinition s) {
        return beamEnd(
                p,
                reach(p, s),
                s.formula().cold() > 0 || s.formula().ice() > 0 || s.formula().water() > 0);
    }

    private static List<LivingEntity> along(ServerPlayer p, Vec3 from, Vec3 end, boolean spray) {
        Vec3 look = end.subtract(from).normalize();
        double length = from.distanceTo(end);
        Set<LivingEntity> candidates = new HashSet<>();
        for (double d = 0; d < length + .5; d += 8)
            candidates.addAll(
                    p.serverLevel()
                            .getEntitiesOfClass(
                                    LivingEntity.class,
                                    new AABB(
                                                    from.add(look.scale(d)),
                                                    from.add(
                                                            look.scale(
                                                                    Math.min(length + .5, d + 8))))
                                            .inflate(spray ? 4 : 1)));
        List<LivingEntity> hits = new ArrayList<>();
        for (LivingEntity e : candidates) {
            if (e == p || !e.isAlive() || e.isSpectator()) continue;
            Vec3 delta = e.getBoundingBox().getCenter().subtract(from);
            double at = delta.dot(look);
            if (at < 0
                    || at > length + .4
                    || delta.subtract(look.scale(at)).length()
                            > (spray ? Math.min(3, .5 + at * .3) : .65 + e.getBbWidth() * .5))
                continue;
            if (p.serverLevel()
                            .clip(
                                    new ClipContext(
                                            from,
                                            e.getBoundingBox().getCenter(),
                                            ClipContext.Block.COLLIDER,
                                            ClipContext.Fluid.NONE,
                                            p))
                            .getType()
                    != HitResult.Type.MISS) continue;
            hits.add(e);
        }
        hits.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
        return hits;
    }

    private static List<LivingEntity> along(
            ServerPlayer p, Vec3 from, Vec3 end, boolean spray, double bend) {
        if (bend <= 0) return along(p, from, end, spray);
        double length = from.distanceTo(end);
        if (length < .05) return List.of();
        int steps = Math.max(6, (int) Math.ceil(length / .6));
        Vec3[] path = new Vec3[steps + 1];
        for (int i = 0; i <= steps; i++)
            path[i] = BeamPath.point(from, end, bend, i / (double) steps);
        Set<LivingEntity> candidates = new HashSet<>();
        for (int i = 1; i <= steps; i += 8)
            candidates.addAll(
                    p.serverLevel()
                            .getEntitiesOfClass(
                                    LivingEntity.class,
                                    new AABB(path[i - 1], path[Math.min(steps, i + 7)])
                                            .inflate(spray ? 4 : 1.5)));
        List<LivingEntity> hits = new ArrayList<>();
        for (LivingEntity e : candidates) {
            if (e == p || !e.isAlive() || e.isSpectator()) continue;
            Vec3 center = e.getBoundingBox().getCenter(), closest = from;
            double best = Double.MAX_VALUE, along = 0;
            for (int i = 0; i < steps; i++) {
                Vec3 a = path[i], ab = path[i + 1].subtract(a);
                double denom = ab.lengthSqr();
                double t = denom < 1e-8 ? 0 : Math.clamp(center.subtract(a).dot(ab) / denom, 0, 1);
                Vec3 q = a.add(ab.scale(t));
                double d = q.distanceToSqr(center);
                if (d < best) {
                    best = d;
                    closest = q;
                    along = length * (i + t) / steps;
                }
            }
            if (Math.sqrt(best)
                    > (spray ? Math.min(3, .5 + along * .3) : .65 + e.getBbWidth() * .5)) continue;
            if (p.serverLevel()
                            .clip(
                                    new ClipContext(
                                            closest,
                                            center,
                                            ClipContext.Block.COLLIDER,
                                            ClipContext.Fluid.NONE,
                                            p))
                            .getType()
                    != HitResult.Type.MISS) continue;
            hits.add(e);
        }
        hits.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
        return hits;
    }

    private static Vec3 castOrigin(ServerPlayer p, SpellDefinition s) {
        return handPoint(p, s.formula().size());
    }

    private static BeamPath.Trajectory curve(
            ServerPlayer p, SpellFormula formula, Vec3 origin, Vec3 aim) {
        return BeamPath.trace(p.level(), p, formula, origin, aim);
    }

    static boolean channelBeam(ServerPlayer p, SpellDefinition s, int elapsed) {
        return channelStream(p, s, elapsed);
    }

    static boolean channelStream(ServerPlayer p, SpellDefinition s, int elapsed) {
        boolean spray = s.shape() == SpellShape.SPRAY;
        Conduction.backfire(p, s, false);
        Vec3 from = castOrigin(p, s), look = p.getLookAngle();
        BeamPath.Trajectory main = curve(p, s.formula(), from, beamAim(p, s));
        Vec3 end = main.end();
        if (!spray) {
            Vec3 reflected = CastModes.reflectBeam(p, p.serverLevel(), from, end);
            if (reflected != null) {
                SpellVfx.cue(p, s, SpellVfx.BEAM, reflected, from, s.number("beam_width", .15), 4);
                impact(
                        p,
                        s,
                        p.position().add(0, p.getEyeHeight() * .5, 0),
                        2.2,
                        false,
                        false,
                        false);
                return false;
            }
        }
        Set<LivingEntity> struck = new HashSet<>();
        streamSegment(p, s, from, end, main.bend(), struck, elapsed, true, spray);
        double left = reach(p, s) - from.distanceTo(end);
        for (int bounce = Math.clamp((int) s.number("ricochet", 0), 0, 3);
                bounce > 0 && left > 1;
                bounce--) {
            var hit =
                    p.level()
                            .clip(
                                    new ClipContext(
                                            end.subtract(look.scale(.05)),
                                            end.add(look.scale(.3)),
                                            ClipContext.Block.COLLIDER,
                                            ClipContext.Fluid.NONE,
                                            p));
            if (hit.getType() != HitResult.Type.BLOCK) break;
            look = reflect(look, hit.getDirection());
            from = hit.getLocation().add(look.scale(.05));
            Vec3 raw =
                    p.level()
                            .clip(
                                    new ClipContext(
                                            from,
                                            from.add(look.scale(left)),
                                            ClipContext.Block.COLLIDER,
                                            ClipContext.Fluid.NONE,
                                            p))
                            .getLocation();
            BeamPath.Trajectory bounceCurve = curve(p, s.formula(), from, raw);
            end = bounceCurve.end();
            left -= from.distanceTo(end);
            streamSegment(p, s, from, end, bounceCurve.bend(), struck, elapsed, false, spray);
        }
        return true;
    }

    private static void streamSegment(
            ServerPlayer p,
            SpellDefinition s,
            Vec3 from,
            Vec3 end,
            double bend,
            Set<LivingEntity> struck,
            int elapsed,
            boolean first,
            boolean spray) {
        SpellFormula merged = null;
        if (!spray) {
            BeamClash.beam(p, from, end, s.formula());
            merged = BeamClash.mergedFormula(p);
        }
        double width = spray ? 1.5 : s.number("beam_width", .15);
        if (merged != null) width *= 1.3;
        double streamReach = reach(p, s);
        if (spray) {
            if (first) SpellVfx.spray(p, s, from, end, width, 3, bend, streamReach);
            else SpellVfx.cue(p, s, SpellVfx.SPRAY, from, end, width, 3, bend);
        } else if (first) SpellVfx.beam(p, s, from, end, width, 3, bend, streamReach);
        else SpellVfx.cue(p, s, SpellVfx.BEAM, from, end, width, 3, bend);
        double length = from.distanceTo(end);
        if (length > .2) {
            boolean mine = mining(s);
            double step = Math.max(mine ? 2.8 : .8, length / (mine ? 18 : 64)) * 5;
            for (double d = mine ? 1.8 : .5;
                    d < length;
                    d += step * (.5 + p.serverLevel().random.nextDouble() * .9)) {
                double t = d / length;
                particles(
                        p,
                        s,
                        BeamPath.point(from, end, bend, t),
                        spray ? 2 : 1,
                        spray ? Math.min(2.5, .15 + t * length * .12) : mine ? .025 : .04);
            }
        }
        boolean periodic = elapsed % 5 == 0;
        double burst = s.number("end_burst", 0);
        SpellDefinition combined = merged == null ? null : RecipeRegistry.resolve(merged);
        Set<LivingEntity> targets = new LinkedHashSet<>(along(p, from, end, spray, bend));
        if (!spray && burst > 0)
            for (LivingEntity e : near(p, end, burst))
                if (e != p || MagicConfig.selfHarm()) targets.add(e);
        for (LivingEntity e : targets) {
            if (!struck.add(e)) continue;
            EffectGraph.stream(p, e, s, s.effects(), from, .2, periodic);
            if (combined != null)
                EffectGraph.stream(p, e, combined, combined.effects(), from, .2, periodic);
            if (!spray && e.isDeadOrDying())
                impact(
                        p,
                        s,
                        e.getBoundingBox().getCenter(),
                        Math.min(3.2, 1.5 + .4 * s.formula().size()),
                        false,
                        false,
                        true);
        }
        if (burst > 0) particles(p, s, end, 2, Math.min(1.5, burst * .4));
        else if (BeamPath.curved(s.formula()) && length > .2) particles(p, s, end, 2, .3);
        if (periodic) EffectGraph.world(p, s, s.effects(), end, false, true);
        BeamTerrain.stream(p, s, end, periodic);
    }

    static void finishBeam(ServerPlayer p, SpellDefinition s) {
        double burst = s.number("end_burst", 0);
        if (burst > 0) {
            Vec3 from = castOrigin(p, s);
            impact(p, s, curve(p, s.formula(), from, beamAim(p, s)).end(), burst, false, true);
        }
    }

    private static void beam(ServerPlayer p, SpellDefinition s, boolean spray) {
        Vec3 from = castOrigin(p, s), look = p.getLookAngle();
        BeamPath.Trajectory main = curve(p, s.formula(), from, beamAim(p, s));
        Vec3 end = main.end();
        Set<LivingEntity> struck = new HashSet<>();
        if (!spray) {
            Vec3 reflected = CastModes.reflectBeam(p, p.serverLevel(), from, end);
            if (reflected != null) {
                SpellVfx.cue(
                        p,
                        s,
                        SpellVfx.BEAM,
                        reflected,
                        p.getEyePosition(),
                        s.number("beam_width", .15),
                        4);
                CastingServer.interrupt(p);
                impact(
                        p,
                        s,
                        p.position().add(0, p.getEyeHeight() * .5, 0),
                        2.2,
                        false,
                        false,
                        false);
                return;
            }
        }
        segment(p, s, spray, from, end, main.bend(), struck);
        double left = reach(p, s) - from.distanceTo(end);
        for (int bounce = Math.clamp((int) s.number("ricochet", 0), 0, 3);
                bounce > 0 && left > 1;
                bounce--) {
            var hit =
                    p.level()
                            .clip(
                                    new ClipContext(
                                            end.subtract(look.scale(.05)),
                                            end.add(look.scale(.3)),
                                            ClipContext.Block.COLLIDER,
                                            ClipContext.Fluid.NONE,
                                            p));
            if (hit.getType() != HitResult.Type.BLOCK) break;
            look = reflect(look, hit.getDirection());
            from = hit.getLocation().add(look.scale(.05));
            Vec3 raw =
                    p.level()
                            .clip(
                                    new ClipContext(
                                            from,
                                            from.add(look.scale(left)),
                                            ClipContext.Block.COLLIDER,
                                            ClipContext.Fluid.NONE,
                                            p))
                            .getLocation();
            BeamPath.Trajectory bounceCurve = curve(p, s.formula(), from, raw);
            end = bounceCurve.end();
            left -= from.distanceTo(end);
            segment(p, s, spray, from, end, bounceCurve.bend(), struck);
        }
    }

    private static void segment(
            ServerPlayer p,
            SpellDefinition s,
            boolean spray,
            Vec3 from,
            Vec3 end,
            double bend,
            Set<LivingEntity> struck) {
        SpellFormula merged = null;
        if (!spray) {
            BeamClash.beam(p, from, end, s.formula());
            merged = BeamClash.mergedFormula(p);
        }
        double width = spray ? 1.5 : s.number("beam_width", .15);
        if (merged != null) width *= 1.3;
        double segmentReach = reach(p, s);
        if (spray) {
            if (s.number("ricochet", 0) <= 0)
                SpellVfx.spray(p, s, from, end, width, 10, bend, segmentReach);
            else SpellVfx.cue(p, s, SpellVfx.SPRAY, from, end, width, 10, bend);
        } else if (s.number("ricochet", 0) <= 0)
            SpellVfx.beam(p, s, from, end, width, 10, bend, segmentReach);
        else SpellVfx.cue(p, s, SpellVfx.BEAM, from, end, width, 10, bend);
        double length = from.distanceTo(end);
        if (length > .2) {
            if (mining(s)) {
                for (double d = 1.8; d < length; d += Math.max(2.8, length / 18))
                    particles(p, s, BeamPath.point(from, end, bend, d / length), 1, .025);
            } else
                for (double d = .5; d < length; d += Math.max(.8, length / 64)) {
                    double t = d / length;
                    particles(
                            p,
                            s,
                            BeamPath.point(from, end, bend, t),
                            spray ? 3 : 1,
                            spray ? d * .12 : .04);
                }
        }
        double burst = s.number("end_burst", 0);
        SpellDefinition combined = merged == null ? null : RecipeRegistry.resolve(merged);
        for (LivingEntity e : along(p, from, end, spray, bend))
            if (struck.add(e)
                    && (burst <= 0 || e.getBoundingBox().distanceToSqr(end) > burst * burst)) {
                EffectGraph.entity(p, e, s, s.effects(), from, false);
                if (combined != null)
                    EffectGraph.entity(p, e, combined, combined.effects(), from, false);
                if (!spray && e.isDeadOrDying())
                    impact(
                            p,
                            s,
                            e.getBoundingBox().getCenter(),
                            Math.min(3.2, 1.5 + .4 * s.formula().size()),
                            false,
                            false,
                            true);
            }
        if (burst > 0) impact(p, s, end, burst, false, true);
        else EffectGraph.world(p, s, s.effects(), end, false, true);
        BeamTerrain.react(p, s, end);
    }

    static Vec3 reflect(Vec3 v, net.minecraft.core.Direction face) {
        Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        return v.subtract(n.scale(2 * v.dot(n)));
    }

    static LivingEntity seek(ServerPlayer p, Vec3 position, Vec3 velocity, double range) {
        Vec3 heading = velocity.normalize();
        return near(p, position, range).stream()
                .filter(e -> e != p && EffectGraph.canHarm(p, e))
                .filter(
                        e ->
                                e.getBoundingBox()
                                                .getCenter()
                                                .subtract(position)
                                                .normalize()
                                                .dot(heading)
                                        > .3)
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(position)))
                .orElse(null);
    }

    private static Set<UUID> chainSkip = Set.of();

    static boolean channelChain(ServerPlayer p, SpellDefinition s, int elapsed) {
        Vec3 eye = p.getEyePosition(), hand = castOrigin(p, s), end = beamEnd(p, reach(p, s));
        boolean pierce = s.delivery().has("pierce"), periodic = elapsed % 10 == 0;
        List<LivingEntity> struck = along(p, eye, end, false);
        LivingEntity aimed = target(p);
        if (!pierce)
            struck =
                    aimed != null && aimed != p
                            ? List.of(aimed)
                            : struck.stream().limit(1).toList();
        Vec3 tip =
                struck.isEmpty() || pierce ? end : struck.getFirst().getBoundingBox().getCenter();
        double width = s.number("beam_width", .14);
        SpellVfx.arc(p, s, hand, tip, width, 3, 0, reach(p, s));
        for (LivingEntity e : struck) EffectGraph.stream(p, e, s, s.effects(), hand, .1, periodic);
        if (periodic) {
            Vec3 chainFrom = struck.isEmpty() ? tip : struck.getLast().getBoundingBox().getCenter();
            chainSkip =
                    struck.stream()
                            .map(LivingEntity::getUUID)
                            .collect(java.util.stream.Collectors.toSet());
            try {
                EffectGraph.world(p, s, s.effects(), chainFrom, false, true);
            } finally {
                chainSkip = Set.of();
            }
            p.serverLevel()
                    .playSound(
                            null,
                            tip.x,
                            tip.y,
                            tip.z,
                            net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_IMPACT,
                            net.minecraft.sounds.SoundSource.PLAYERS,
                            .32f,
                            1.5f);
        }
        return true;
    }

    private static void lightning(ServerPlayer p, SpellDefinition s) {
        Vec3 eye = p.getEyePosition(), hand = castOrigin(p, s), end = beamEnd(p, reach(p, s));
        boolean pierce = s.delivery().has("pierce");
        List<LivingEntity> struck = along(p, eye, end, false);
        LivingEntity aimed = target(p);
        if (!pierce)
            struck =
                    aimed != null && aimed != p
                            ? List.of(aimed)
                            : struck.stream().limit(1).toList();
        Vec3 tip =
                struck.isEmpty() || pierce ? end : struck.getFirst().getBoundingBox().getCenter();
        double width = s.number("beam_width", .14), length = hand.distanceTo(tip);
        SpellVfx.arc(p, s, hand, tip, width, 10, 0, reach(p, s));
        if (length > 0)
            for (double d = .5; d < length; d += 1.2) {
                Vec3 at = hand.add(tip.subtract(hand).scale(d / length));
                EpicMagic.fx(
                        p.serverLevel(),
                        ParticleTypes.ELECTRIC_SPARK,
                        at.x,
                        at.y,
                        at.z,
                        2,
                        .08,
                        .08,
                        .08,
                        .02);
            }
        for (LivingEntity e : struck) EffectGraph.entity(p, e, s, s.effects(), hand, false);
        Vec3 chainFrom = struck.isEmpty() ? tip : struck.getLast().getBoundingBox().getCenter();
        chainSkip =
                struck.stream()
                        .map(LivingEntity::getUUID)
                        .collect(java.util.stream.Collectors.toSet());
        try {
            EffectGraph.world(p, s, s.effects(), chainFrom, false, true);
        } finally {
            chainSkip = Set.of();
        }
        p.serverLevel()
                .playSound(
                        null,
                        tip.x,
                        tip.y,
                        tip.z,
                        net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_IMPACT,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        .32f,
                        1.5f);
    }

    static void tesla(ServerPlayer p, SpellDefinition s, UUID construction) {
        add(new TeslaSpell(p, s, construction));
    }

    private static void fan(ServerPlayer p, SpellDefinition s) {
        int count = Math.clamp((int) s.number("fan", 1), 1, 7);
        Vec3 look = p.getLookAngle(), start = castOrigin(p, s);
        for (int i = 0; i < count; i++)
            projectile(
                    p,
                    s,
                    start,
                    look.yRot((float) Math.toRadians((i - (count - 1) / 2.0) * 12)),
                    false);
    }

    public static void projectile(
            ServerPlayer p, SpellDefinition s, Vec3 start, Vec3 direction, boolean self) {
        add(new ProjectileSpell(p, s, start, direction, self));
    }

    private record TrackedEntity(ServerPlayer caster, net.minecraft.world.entity.Entity entity)
            implements ActiveSpell {
        public boolean tick() {
            return !entity.isAlive() || entity.isRemoved();
        }

        public void dispose() {
            entity.discard();
        }
    }

    private static final class TeslaSpell implements ActiveSpell {
        private final ServerPlayer p;
        private final SpellDefinition s;
        private final UUID construction;
        private int age;

        TeslaSpell(ServerPlayer p, SpellDefinition s, UUID construction) {
            this.p = p;
            this.s = s;
            this.construction = construction;
        }

        public ServerPlayer caster() {
            return p;
        }

        public boolean tick() {
            if (++age > Math.clamp((int) s.number("duration_ticks", 600), 20, 72000)) return true;
            if (age % Math.max(10, (int) s.number("interval_ticks", 20)) != 0) return false;
            var level = p.serverLevel();
            var c = MagicConstructionManager.get(level).structure(construction);
            if (c == null) return true;
            var top =
                    c.blocks.stream()
                            .filter(
                                    b ->
                                            level.hasChunkAt(b)
                                                    && level.getBlockEntity(b)
                                                            instanceof
                                                            MagicBlocks.MagicBlockEntity d
                                                    && d.construction.equals(construction))
                            .max(Comparator.comparingInt(BlockPos::getY));
            if (top.isEmpty()) return true;
            Vec3 from = top.get().getCenter().add(0, .6, 0);
            var victims =
                    near(p, from, s.number("radius", 8)).stream()
                            .filter(e -> e != p && EffectGraph.canHarm(p, e))
                            .filter(
                                    e ->
                                            level.clip(
                                                                    new ClipContext(
                                                                            from.add(
                                                                                    e.getBoundingBox()
                                                                                            .getCenter()
                                                                                            .subtract(
                                                                                                    from)
                                                                                            .normalize()
                                                                                            .scale(
                                                                                                    1.2)),
                                                                            e.getBoundingBox()
                                                                                    .getCenter(),
                                                                            ClipContext.Block
                                                                                    .COLLIDER,
                                                                            ClipContext.Fluid.NONE,
                                                                            p))
                                                            .getType()
                                                    == HitResult.Type.MISS)
                            .sorted(Comparator.comparingDouble(e -> e.distanceToSqr(from)))
                            .limit(Math.clamp((int) s.number("targets", 3), 1, 64))
                            .toList();
            EpicMagic.fx(
                    level,
                    ParticleTypes.ELECTRIC_SPARK,
                    from.x,
                    from.y,
                    from.z,
                    6,
                    .25,
                    .25,
                    .25,
                    .05);
            for (var e : victims) {
                SpellVfx.cue(p, s, SpellVfx.ARC, from, e.getBoundingBox().getCenter(), .14, 10);
                EffectGraph.entity(p, e, s, s.effects(), from, false);
            }
            if (!victims.isEmpty())
                level.playSound(
                        null,
                        from.x,
                        from.y,
                        from.z,
                        net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_IMPACT,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        .28f,
                        1.8f);
            return false;
        }
    }

    private static final class ProjectileSpell implements ActiveSpell {
        private final ServerPlayer p;
        private final SpellDefinition s;
        private final boolean self;
        private final double reach, fall;
        private final boolean homing;
        private Vec3 position, velocity;
        private int age, bounces;
        private boolean charged;
        private double travelled;

        ProjectileSpell(
                ServerPlayer p, SpellDefinition s, Vec3 start, Vec3 direction, boolean self) {
            this.p = p;
            this.s = s;
            this.self = self;
            this.position = start;
            this.velocity = direction.normalize().scale(speed(s));
            this.bounces = Math.clamp((int) s.number("bounce", 0), 0, 4);
            this.reach = reach(p, s);
            this.fall = gravity(s);
            this.homing = s.delivery().has("homing");
        }

        public ServerPlayer caster() {
            return p;
        }

        public void charge(Vec3 point, double radius) {
            if (s.delivery().has("volatile") && position.distanceToSqr(point) < radius * radius)
                charged = true;
        }

        public boolean tick() {
            if (++age > 12000
                    || !p.serverLevel().hasChunkAt(BlockPos.containing(position))
                    || p.serverLevel().isOutsideBuildHeight(BlockPos.containing(position)))
                return true;
            if (homing && age > 3) {
                LivingEntity prey = seek(p, position, velocity, 12);
                if (prey != null) {
                    double speed = velocity.length();
                    velocity =
                            velocity.normalize()
                                    .scale(.75)
                                    .add(
                                            prey.getBoundingBox()
                                                    .getCenter()
                                                    .subtract(position)
                                                    .normalize()
                                                    .scale(.25))
                                    .normalize()
                                    .scale(speed);
                }
            }
            Vec3 next = position.add(velocity);
            if (!p.serverLevel().hasChunkAt(BlockPos.containing(next))) return true;
            var hit =
                    p.serverLevel()
                            .clip(
                                    new ClipContext(
                                            position,
                                            next,
                                            ClipContext.Block.COLLIDER,
                                            ClipContext.Fluid.NONE,
                                            p));
            Vec3 end = hit.getLocation();
            LivingEntity victim = null;
            double distance = position.distanceToSqr(end);
            for (LivingEntity e :
                    p.serverLevel()
                            .getEntitiesOfClass(
                                    LivingEntity.class,
                                    new AABB(position, end).inflate(.5),
                                    e -> e != p && e.isAlive() && !e.isSpectator())) {
                var intercept = e.getBoundingBox().inflate(.3).clip(position, end);
                if (intercept.isPresent() && position.distanceToSqr(intercept.get()) <= distance) {
                    distance = position.distanceToSqr(intercept.get());
                    end = intercept.get();
                    victim = e;
                }
            }
            if (age % 2 == 1)
                SpellVfx.cue(
                        p,
                        s,
                        SpellVfx.visual(s, SpellVfx.ORB),
                        position,
                        end.add(velocity),
                        s.formula().earth() > 0
                                ? .35 + s.formula().earth() * .17
                                : .22 + s.formula().size() * .07,
                        2);
            particles(p, s, end, 5, .12);
            boolean volatileBurst = s.delivery().has("volatile") && (age >= 80 || charged);
            travelled += position.distanceTo(end);
            if (victim == null
                    && bounces > 0
                    && hit.getType() == HitResult.Type.BLOCK
                    && travelled < reach
                    && !volatileBurst) {
                bounces--;
                velocity = reflect(velocity, hit.getDirection()).scale(.85);
                position = end.add(velocity.normalize().scale(.05));
                particles(p, s, end, 8, .2);
                return false;
            }
            if (victim != null
                    || hit.getType() != HitResult.Type.MISS
                    || volatileBurst
                    || travelled >= reach) {
                Vec3 impactPoint = end;
                Runnable explode =
                        () -> {
                            impact(
                                    p,
                                    s,
                                    impactPoint,
                                    s.shape() == SpellShape.BURST_PROJECTILE
                                                    || s.delivery().has("meteor")
                                                    || s.delivery().has("shards")
                                                    || volatileBurst
                                            ? s.number("burst_radius", 2)
                                            : .8,
                                    self,
                                    true);
                            if (s.delivery().has("hot_zone"))
                                zone(p, s, impactPoint, 80, 2, self, false);
                            int shards = Math.min(6, (int) s.number("shards", 0));
                            for (int i = 0; i < shards; i++) {
                                double a = 2 * Math.PI * i / shards;
                                Vec3 q = impactPoint.add(Math.cos(a) * 1.7, .4, Math.sin(a) * 1.7);
                                impact(p, s, q, .6, self, false);
                            }
                        };
                int wait = (int) s.number("delay_ticks", 0);
                if (wait > 0) delay(p, wait, explode);
                else explode.run();
                return true;
            }
            position = next;
            velocity = velocity.add(0, -fall, 0);
            for (ActiveSpell a : ACTIVE)
                if (a instanceof Zone z
                        && z.slow
                        && z.point.distanceToSqr(position) < z.radius * z.radius)
                    velocity = velocity.scale(.8);
            return false;
        }
    }

    private static final class SustainedSpell implements ActiveSpell {
        private final ServerPlayer p;
        private final java.util.function.IntPredicate step;
        private int age;

        SustainedSpell(ServerPlayer p, java.util.function.IntPredicate step) {
            this.p = p;
            this.step = step;
        }

        public ServerPlayer caster() {
            return p;
        }

        public boolean tick() {
            return step.test(age++);
        }
    }

    private static final class InterruptibleRepeatSpell implements ActiveSpell {
        private final ServerPlayer p;
        private final int ticks;
        private final long start;
        private final java.util.function.IntConsumer step;
        private int age;

        InterruptibleRepeatSpell(
                ServerPlayer p, int ticks, long start, java.util.function.IntConsumer step) {
            this.p = p;
            this.ticks = ticks;
            this.start = start;
            this.step = step;
        }

        public ServerPlayer caster() {
            return p;
        }

        public boolean tick() {
            if (INTERRUPTS.getOrDefault(p.getUUID(), -1L) >= start) return true;
            step.accept(age);
            return ++age >= ticks;
        }
    }

    private static final class RepeatingSpell implements ActiveSpell {
        private final ServerPlayer p;
        private final int ticks;
        private final java.util.function.IntConsumer step;
        private int age;

        RepeatingSpell(ServerPlayer p, int ticks, java.util.function.IntConsumer step) {
            this.p = p;
            this.ticks = ticks;
            this.step = step;
        }

        public ServerPlayer caster() {
            return p;
        }

        public boolean tick() {
            step.accept(age);
            return ++age >= ticks;
        }
    }

    private static final class TimedSpell implements ActiveSpell {
        private final ServerPlayer p;
        private final int ticks;
        private final java.util.function.IntConsumer step;
        private final Runnable end;
        private int age;
        private boolean done;

        TimedSpell(ServerPlayer p, int ticks, java.util.function.IntConsumer step, Runnable end) {
            this.p = p;
            this.ticks = ticks;
            this.step = step;
            this.end = end;
        }

        public ServerPlayer caster() {
            return p;
        }

        public boolean tick() {
            step.accept(age);
            return ++age >= ticks;
        }

        public void dispose() {
            if (!done) {
                done = true;
                end.run();
            }
        }
    }

    private static final class DelayedSpell implements ActiveSpell {
        private final ServerPlayer p;
        private final Runnable action;
        private int remaining;

        DelayedSpell(ServerPlayer p, int ticks, Runnable action) {
            this.p = p;
            this.action = action;
            this.remaining = Math.clamp(ticks, 1, 1200);
        }

        public ServerPlayer caster() {
            return p;
        }

        public boolean tick() {
            if (--remaining <= 0) {
                action.run();
                return true;
            }
            return false;
        }
    }

    private static final class DashSpell implements ActiveSpell {
        private final ServerPlayer p;
        private final SpellDefinition s;
        private int age;

        DashSpell(ServerPlayer p, SpellDefinition s) {
            this.p = p;
            this.s = s;
        }

        public ServerPlayer caster() {
            return p;
        }

        public boolean tick() {
            if (++age > 10) return true;
            particles(p, s, p.position(), 4, .2);
            if (age % 3 == 0) zone(p, s, p.position(), 40, 1, false, false);
            return false;
        }
    }

    private static final class SummonFieldSpell implements ActiveSpell {
        private final ServerPlayer p;
        private final MagicSummon stand;
        private final Zone field;

        SummonFieldSpell(ServerPlayer p, MagicSummon stand, Zone field) {
            this.p = p;
            this.stand = stand;
            this.field = field;
        }

        public ServerPlayer caster() {
            return p;
        }

        public boolean tick() {
            return !stand.isAlive() || field.tick();
        }

        public void dispose() {
            stand.discard();
        }
    }

    private static final class Zone implements ActiveSpell {
        final ServerPlayer p;
        final SpellDefinition s;
        Vec3 point;
        final double radius;
        final boolean self, mine, wet, slow, reflect;
        final int visual;
        int remaining, age;

        Zone(
                ServerPlayer p,
                SpellDefinition s,
                Vec3 point,
                int ticks,
                double radius,
                boolean self,
                boolean mine,
                boolean wet) {
            this.p = p;
            this.s = s;
            this.point = point;
            this.remaining = Math.clamp(ticks, 1, 72000);
            this.radius = Math.clamp(radius, .5, 32);
            this.self = self;
            this.mine = mine;
            this.wet = wet;
            slow = s != null && s.delivery().has("slow_projectiles");
            reflect = s != null && s.delivery().has("reflect_projectiles");
            visual = SpellVfx.visual(s, mine ? SpellVfx.MINE : SpellVfx.ZONE);
        }

        public ServerPlayer caster() {
            return p;
        }

        public boolean tick() {
            if (--remaining < 0 || !p.serverLevel().hasChunkAt(BlockPos.containing(point)))
                return true;
            if (s != null
                    && !mine
                    && s.delivery().has("follow")
                    && point.distanceToSqr(p.position()) > 2.25)
                point = point.add(p.position().subtract(point).normalize().scale(.08));
            if (slow)
                for (var projectile :
                        p.serverLevel()
                                .getEntitiesOfClass(
                                        net.minecraft.world.entity.projectile.Projectile.class,
                                        new AABB(point, point).inflate(radius)))
                    projectile.setDeltaMovement(projectile.getDeltaMovement().scale(.8));
            if (reflect)
                for (var shot :
                        p.serverLevel()
                                .getEntitiesOfClass(
                                        net.minecraft.world.entity.projectile.Projectile.class,
                                        new AABB(point, point).inflate(radius + 1)))
                    reflect(p, shot, point);
            if (age++ % 10 != 0) return false;
            if (visual == SpellVfx.MIRROR)
                SpellVfx.anchored(p, s, visual, p, radius, Math.min(100, remaining + 1));
            else
                SpellVfx.cue(
                        p,
                        s,
                        visual,
                        point,
                        point,
                        radius,
                        visual > SpellVfx.SIGIL
                                ? Math.min(100, remaining + 1)
                                : Math.min(12, remaining + 1));
            if (s != null) particles(p, s, point, 6, radius * .5);
            else
                EpicMagic.fx(
                        p.serverLevel(),
                        ParticleTypes.SPLASH,
                        point.x,
                        point.y + .05,
                        point.z,
                        8,
                        radius * .5,
                        .02,
                        radius * .5,
                        0);
            var victims = near(p, point, radius);
            if (s != null && s.delivery().has("grasp")) hands(p, point, radius, victims);
            if (mine) {
                if (age > 20
                        && victims.stream().anyMatch(e -> e != p && EffectGraph.canHarm(p, e))) {
                    if (visual > SpellVfx.SIGIL)
                        SpellVfx.cue(p, s, visual, point, point, radius, 1);
                    impact(p, s, point, radius, self, true);
                    return true;
                }
                return false;
            }
            if (wet) {
                for (var e : victims) MagicStatuses.apply(e, MagicStatuses.Status.WET, 60, 1);
                return false;
            }
            int interval = Math.max(10, (int) s.number("interval_ticks", 20));
            if ((age - 1) % interval != 0) return false;
            boolean weakest = s.delivery().has("heal_weakest");
            if (weakest)
                victims =
                        victims.stream()
                                .filter(e -> EffectGraph.ally(p, e))
                                .sorted(
                                        Comparator.comparingDouble(
                                                e -> e.getHealth() / e.getMaxHealth()))
                                .limit(1)
                                .toList();
            for (var e : victims)
                if (e != p
                        || self
                        || s.formula().life() > 0
                        || MagicConfig.selfHarm() && !s.delivery().has("follow"))
                    EffectGraph.entity(p, e, s, self ? s.selfEffects() : s.effects(), point, self);
                else if (s.delivery().has("hits_caster"))
                    EffectGraph.entity(
                            p,
                            p,
                            s,
                            s.effects().stream()
                                    .filter(
                                            n ->
                                                    !SpellDefinition.string(n, "type", "")
                                                            .equals("deal_damage"))
                                    .toList(),
                            point,
                            false);
            EffectGraph.world(p, s, self ? s.selfEffects() : s.effects(), point, self, false);
            return false;
        }
    }

    private static void hands(
            ServerPlayer p, Vec3 point, double radius, List<LivingEntity> victims) {
        var level = p.serverLevel();
        var random = level.getRandom();
        BlockPos below = BlockPos.containing(point).below();
        var ground =
                level.getBlockState(below).isAir()
                        ? net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState()
                        : level.getBlockState(below);
        for (int i = 0; i < 6; i++) {
            double a = random.nextDouble() * Math.PI * 2,
                    r = Math.sqrt(random.nextDouble()) * radius;
            Vec3 at = point.add(Math.cos(a) * r, .05, Math.sin(a) * r);
            EpicMagic.fx(
                    level,
                    new net.minecraft.core.particles.BlockParticleOption(
                            ParticleTypes.BLOCK, ground),
                    at.x,
                    at.y,
                    at.z,
                    4,
                    .15,
                    .05,
                    .15,
                    .1);
            EpicMagic.fx(level, ParticleTypes.SOUL, at.x, at.y + .2, at.z, 1, .05, .2, .05, .02);
        }
        for (var e : victims) {
            if (e == p || !EffectGraph.canHarm(p, e)) continue;
            Vec3 feet = e.position();
            EpicMagic.fx(
                    level,
                    ParticleTypes.SCULK_SOUL,
                    feet.x,
                    feet.y + .3,
                    feet.z,
                    3,
                    e.getBbWidth() * .4,
                    .3,
                    e.getBbWidth() * .4,
                    .02);
            EpicMagic.fx(
                    level,
                    new net.minecraft.core.particles.BlockParticleOption(
                            ParticleTypes.BLOCK, ground),
                    feet.x,
                    feet.y + .1,
                    feet.z,
                    10,
                    e.getBbWidth() * .5,
                    .1,
                    e.getBbWidth() * .5,
                    .15);
        }
        if (random.nextInt(3) == 0)
            level.playSound(
                    null,
                    BlockPos.containing(point),
                    net.minecraft.sounds.SoundEvents.ROOTED_DIRT_BREAK,
                    net.minecraft.sounds.SoundSource.PLAYERS,
                    .4f,
                    .6f);
    }

    static void row(ServerPlayer p, SpellDefinition s, Vec3 point, boolean mine) {
        int count = Math.clamp((int) s.number("row", 3), 1, 9),
                ticks = (int) s.number("duration_ticks", mine ? 200 : 160);
        double spacing = s.number("row_spacing", 2), radius = s.number("radius", 3);
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-4) look = new Vec3(0, 0, 1);
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        List<Vec3> points = new ArrayList<>();
        for (int i = 0; i < count; i++)
            points.add(point.add(side.scale((i - (count - 1) / 2.0) * spacing)));
        for (Vec3 at : points) zone(p, s, at, ticks, radius, false, mine);
        if (s.delivery().has("arcs"))
            sustain(
                    p,
                    age -> {
                        if (age >= ticks || !p.isAlive()) return true;
                        if (age % 10 == 0)
                            for (int i = 1; i < points.size(); i++) {
                                Vec3 a = points.get(i - 1).add(0, 1.8, 0),
                                        b = points.get(i).add(0, 1.8, 0);
                                SpellVfx.cue(p, s, SpellVfx.ARC, a, b, .12, 10);
                                for (var e :
                                        p.serverLevel()
                                                .getEntitiesOfClass(
                                                        LivingEntity.class,
                                                        new AABB(a, b).inflate(.6),
                                                        e -> e != p && EffectGraph.canHarm(p, e)))
                                    EffectGraph.entity(p, e, s, s.effects(), a, false);
                            }
                        return false;
                    });
    }

    private static void reflect(
            ServerPlayer p, net.minecraft.world.entity.projectile.Projectile shot, Vec3 center) {
        if (shot.getOwner() == p || shot.getOwner() instanceof Player) return;
        Vec3 v = shot.getDeltaMovement();
        if (v.dot(center.subtract(shot.position())) <= 0) return;
        shot.setDeltaMovement(v.scale(-.9));
        shot.setOwner(p);
        shot.hurtMarked = true;
        EpicMagic.fx(
                p.serverLevel(),
                ParticleTypes.ENCHANTED_HIT,
                shot.getX(),
                shot.getY(),
                shot.getZ(),
                8,
                .1,
                .1,
                .1,
                .2);
        p.serverLevel()
                .playSound(
                        null,
                        shot.blockPosition(),
                        net.minecraft.sounds.SoundEvents.SHIELD_BLOCK,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        .35f,
                        1.4f);
    }

    public static void zone(
            ServerPlayer p,
            SpellDefinition s,
            Vec3 point,
            int ticks,
            double radius,
            boolean self,
            boolean mine) {
        if (s.delivery().has("ice_surface")) freezeSurface(p, point, radius);
        add(new Zone(p, s, point, ticks, radius, self, mine, false));
    }

    static boolean inWetZone(LivingEntity e) {
        return java.util.stream.Stream.concat(ACTIVE.stream(), PENDING.stream())
                .anyMatch(
                        a ->
                                a instanceof Zone z
                                        && z.p.level() == e.level()
                                        && (z.wet
                                                || z.s != null && z.s.delivery().has("conductive"))
                                        && z.point.distanceToSqr(e.position())
                                                < z.radius * z.radius);
    }

    public static void wetZone(ServerPlayer p, Vec3 point, double radius, int ticks) {
        for (ActiveSpell a :
                java.util.stream.Stream.concat(ACTIVE.stream(), PENDING.stream()).toList())
            if (a instanceof Zone z && z.wet && z.p == p && z.point.distanceToSqr(point) < 1) {
                z.remaining = Math.max(z.remaining, ticks);
                return;
            }
        add(new Zone(p, null, point, ticks, radius, false, false, true));
    }

    public static void freezeWetZones(ServerPlayer p, Vec3 point, double radius) {
        for (ActiveSpell a :
                java.util.stream.Stream.concat(ACTIVE.stream(), PENDING.stream()).toList())
            if (a instanceof Zone z
                    && z.wet
                    && z.p.level() == p.level()
                    && z.point.distanceToSqr(point) < Math.pow(radius + z.radius, 2)) {
                z.remaining = 0;
                freezeSurface(p, z.point, z.radius);
            }
    }

    static void freezeSurface(ServerPlayer p, Vec3 point, double radius) {
        if (!MagicConfig.CONSTRUCTION.get()) return;
        BlockPos center = BlockPos.containing(point);
        UUID id = UUID.randomUUID();
        int budget = 0,
                r = (int) Math.ceil(radius),
                limit = Math.min(2048, (int) (Math.PI * radius * radius * 1.5));
        for (BlockPos candidate :
                BlockPos.betweenClosed(center.offset(-r, -1, -r), center.offset(r, 1, r)))
            if (candidate.distSqr(center) <= radius * radius && budget < limit) {
                BlockPos pos = candidate.immutable();
                var state = p.serverLevel().getBlockState(pos);
                if (state.is(net.minecraft.world.level.block.Blocks.WATER)
                        && WorldMagic.replace(p, pos, MagicBlocks.ICE.get().defaultBlockState())) {
                    if (p.serverLevel().getBlockEntity(pos)
                            instanceof MagicBlocks.MagicBlockEntity data)
                        data.initialize(
                                p.getUUID(),
                                id,
                                pos,
                                p.serverLevel().getGameTime() + MagicConfig.ICE_LIFE.get(),
                                true);
                    budget++;
                } else if (WorldPlacement.placeBlock(
                        p,
                        pos,
                        MagicBlocks.ICE.get().defaultBlockState(),
                        id,
                        pos,
                        false,
                        false,
                        null)) budget++;
            }
    }

    public static void chain(
            ServerPlayer p, SpellDefinition s, Vec3 point, int count, double range, float amount) {
        java.util.stream.Stream.concat(ACTIVE.stream(), PENDING.stream())
                .filter(a -> LEVELS.get(a) == p.serverLevel())
                .forEach(a -> a.charge(point, range));
        Set<UUID> seen = new HashSet<>(chainSkip);
        if (!Conduction.wetCaster(p)) seen.add(p.getUUID());
        Vec3 current = point;
        for (int i = 0; i < Math.clamp(count, 0, 128); i++) {
            final Vec3 from = current;
            boolean conductive =
                    java.util.stream.Stream.concat(ACTIVE.stream(), PENDING.stream())
                            .anyMatch(
                                    a ->
                                            a instanceof Zone z
                                                    && LEVELS.get(z) == p.serverLevel()
                                                    && (z.wet
                                                            || z.s != null
                                                                    && z.s.delivery()
                                                                            .has("conductive"))
                                                    && z.point.distanceToSqr(from)
                                                            < Math.pow(z.radius + 1, 2));
            double jumpRange = Math.clamp(range * (conductive ? 1.5 : 1), 1, 48);
            var victim =
                    near(p, from, Math.min(72, jumpRange * 1.5)).stream()
                            .filter(
                                    e ->
                                            !(e instanceof ElementalTitan)
                                                    && !seen.contains(e.getUUID())
                                                    && EffectGraph.canHarm(p, e))
                            .filter(
                                    e ->
                                            e.distanceToSqr(from)
                                                    <= Math.pow(
                                                            jumpRange
                                                                    * ((e.isInWaterOrBubble()
                                                                                    || MagicStatuses
                                                                                            .has(
                                                                                                    e,
                                                                                                    MagicStatuses
                                                                                                            .Status
                                                                                                            .WET))
                                                                            ? 1.5
                                                                            : 1),
                                                            2))
                            .min(
                                    Comparator.comparingDouble(
                                            e ->
                                                    e.distanceToSqr(from)
                                                            / ((e.isInWaterOrBubble()
                                                                            || MagicStatuses.has(
                                                                                    e,
                                                                                    MagicStatuses
                                                                                            .Status
                                                                                            .WET))
                                                                    ? 2
                                                                    : 1)))
                            .orElse(null);
            if (victim == null) break;
            current = victim.getBoundingBox().getCenter();
            seen.add(victim.getUUID());
            SpellVfx.cue(p, s, SpellVfx.ARC, from, current, .12, 10);
            float damage =
                    amount
                            * ((victim.isInWaterOrBubble()
                                            || MagicStatuses.has(victim, MagicStatuses.Status.WET))
                                    ? 2
                                    : 1);
            if (victim instanceof Player) damage *= MagicConfig.PLAYER_DAMAGE.get().floatValue();
            if (victim == p) damage *= MagicConfig.selfHarmScale();
            com.restor.magicka.enemy.MagicEnemies.hurt(
                    victim,
                    victim == p ? p.damageSources().magic() : p.damageSources().indirectMagic(p, p),
                    damage,
                    p,
                    s,
                    false);
            Conduction.puddle(p, victim, s, s.effects(), current);
            MagicStatuses.charge(victim, 40);
            if (s.delivery().has("plasma"))
                MagicStatuses.apply(victim, MagicStatuses.Status.BURNING, 60, 1);
        }
    }

    static void sustain(ServerPlayer p, java.util.function.IntPredicate step) {
        add(new SustainedSpell(p, step));
    }

    private static final Map<UUID, Long> INTERRUPTS = new HashMap<>();

    static void interrupt(ServerPlayer p) {
        INTERRUPTS.put(p.getUUID(), p.serverLevel().getGameTime());
    }

    static void repeatBeam(ServerPlayer p, int ticks, java.util.function.IntConsumer step) {
        add(new InterruptibleRepeatSpell(p, ticks, p.serverLevel().getGameTime(), step));
    }

    static void repeat(ServerPlayer p, int ticks, java.util.function.IntConsumer step) {
        add(new RepeatingSpell(p, ticks, step));
    }

    static void timed(
            ServerPlayer p, int ticks, java.util.function.IntConsumer step, Runnable end) {
        add(new TimedSpell(p, ticks, step, end));
    }

    public static void delay(ServerPlayer p, int ticks, Runnable action) {
        add(new DelayedSpell(p, ticks, action));
    }

    private static void meteor(ServerPlayer p, SpellDefinition s, Vec3 point, boolean self) {
        SpellVfx.cue(
                p,
                s,
                SpellVfx.TELEGRAPH,
                point,
                point,
                s.number("radius", 3),
                (int) s.number("delay_ticks", 12) + 12);
        particles(p, s, point, 24, 1.3);
        delay(
                p,
                (int) s.number("delay_ticks", 12),
                () -> projectile(p, s, point.add(0, 10, 0), new Vec3(0, -1, 0), self));
    }

    private static void dash(ServerPlayer p, SpellDefinition s) {
        EffectGraph.entity(p, p, s, s.selfEffects(), p.position(), true);
        Vec3 velocity = p.getLookAngle().scale(Math.clamp(s.number("dash_speed", 1.1), .2, 2));
        p.setDeltaMovement(velocity.add(0, .3, 0));
        p.hurtMarked = true;
        add(new DashSpell(p, s));
    }

    private static void summon(ServerPlayer p, SpellDefinition s, Vec3 point, boolean self) {
        String kind = SpellDefinition.string(s.delivery(), "object_kind", "anchor");
        if (kind.equals("anchor")) {
            MagicConstructionManager.start(p, s, self, point);
            return;
        }
        if (kind.equals("elemental")) {
            for (int i = 0; i <= Math.min(3, (int) s.number("summon_extra", 0)); i++)
                Elementals.companion(p, s, self ? p.position() : point);
            return;
        }
        if (kind.equals("undead")) {
            var graph = self ? s.selfEffects() : s.effects();
            for (var e : near(p, point, s.number("radius", 2)))
                if (e != p || self) EffectGraph.entity(p, e, s, graph, point, self);
            EffectGraph.world(p, s, graph, point, self, true);
            particles(p, s, point, 20, .8);
            return;
        }
        if (kind.equals("bubble")) {
            int lift = (int) s.number("lift_ticks", 100);
            var lifted =
                    s.delivery().has("area")
                            ? java.util.stream.Stream.concat(
                                            self
                                                    ? java.util.stream.Stream.of((LivingEntity) p)
                                                    : java.util.stream.Stream.empty(),
                                            near(p, point, s.number("radius", 3)).stream()
                                                    .filter(e -> e != p))
                                    .toList()
                            : java.util.Optional.ofNullable(self ? p : target(p)).stream().toList();
            for (var e : lifted) {
                EffectGraph.entity(p, e, s, self ? s.selfEffects() : s.effects(), point, self);
                MagicStatuses.apply(e, MagicStatuses.Status.LEVITATING, lift, 1);
                SpellVfx.cue(
                        p,
                        s,
                        SpellVfx.IMPACT,
                        e.getBoundingBox().getCenter(),
                        e.getBoundingBox().getCenter(),
                        1,
                        12);
            }
            if (s.delivery().has("area"))
                SpellVfx.cue(p, s, SpellVfx.ZONE, point, point, s.number("radius", 3), 12);
            return;
        }
        if (!WorldPlacement.allowed(p, BlockPos.containing(point))) return;
        MagicSummon stand =
                new MagicSummon(
                        p.serverLevel(),
                        point,
                        (float) (s.number("object_health", 12) * s.number("summon_health", 1)));
        stand.setItemSlot(
                EquipmentSlot.HEAD,
                new ItemStack(kind.equals("healer") ? Items.SEA_LANTERN : Items.AMETHYST_BLOCK));
        stand.setCustomName(s.displayName());
        stand.setCustomNameVisible(true);
        if (!p.serverLevel().addFreshEntity(stand)) return;
        Zone field =
                new Zone(
                        p,
                        s,
                        point,
                        (int) s.number("duration_ticks", 200),
                        s.number("radius", 3),
                        self,
                        false,
                        false);
        add(new SummonFieldSpell(p, stand, field));
    }

    @SubscribeEvent
    public void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ACTIVE.addAll(PENDING);
        PENDING.clear();
        for (var it = ACTIVE.iterator(); it.hasNext(); ) {
            ActiveSpell a = it.next();
            if (LEVELS.get(a) != level) continue;
            if (a.caster().level() != level
                    || !a.caster().isAlive()
                    || a.caster().isRemoved()
                    || step(a)) {
                a.dispose();
                it.remove();
                LEVELS.remove(a);
                CASTS.remove(a);
            }
        }
        OWNERS.entrySet().removeIf(e -> e.getValue().isRemoved());
    }

    @SubscribeEvent
    public void logout(
            net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        var id = event.getEntity().getUUID();
        OWNERS.remove(id);
        for (var list : List.of(ACTIVE, PENDING))
            list.removeIf(
                    a -> {
                        if (!a.caster().getUUID().equals(id)) return false;
                        a.dispose();
                        LEVELS.remove(a);
                        CASTS.remove(a);
                        return true;
                    });
    }

    @SubscribeEvent
    public void stop(ServerStoppedEvent event) {
        ACTIVE.forEach(ActiveSpell::dispose);
        PENDING.forEach(ActiveSpell::dispose);
        ACTIVE.clear();
        PENDING.clear();
        OWNERS.clear();
        LEVELS.clear();
        CASTS.clear();
    }
}
