package com.restor.magicka;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import org.joml.Vector3f;

import java.util.*;

/** Beam-versus-beam clash resolution and merged formula tracking. */
public final class BeamClash {
    public static final double RADIUS = 4, TOUCH = .8;
    public static final float DAMAGE = 8;
    private static final int MEMORY = 6, COOLDOWN = 10, MERGE_MEMORY = 6;

    private record Segment(
            ServerPlayer p,
            ServerLevel level,
            Vec3 from,
            Vec3 to,
            long time,
            SpellFormula formula) {}

    private record Merged(SpellFormula formula, long until) {}

    private static final List<Segment> SEGMENTS = new ArrayList<>();
    private static final Map<Set<UUID>, Long> LAST = new HashMap<>(), MERGE_FX = new HashMap<>();
    private static final Map<UUID, Merged> MERGED = new HashMap<>();

    public static void beam(ServerPlayer p, Vec3 from, Vec3 to) {
        beam(p, from, to, null);
    }

    public static void beam(ServerPlayer p, Vec3 from, Vec3 to, SpellFormula formula) {
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        SEGMENTS.removeIf(s -> s.time + MEMORY < now || s.p.isRemoved());
        MERGED.values().removeIf(m -> m.until < now);
        for (Segment other : List.copyOf(SEGMENTS)) {
            if (other.p == p || other.level != level) continue;
            Vec3 at = crossing(from, to, other.from, other.to);
            if (at == null) continue;
            Set<UUID> pair = Set.of(p.getUUID(), other.p.getUUID());
            if (formula != null && other.formula != null) {
                if (opposed(formula, other.formula)) {
                    if (pvpHeadOn(from, to, other.from, other.to)
                            && power(formula) != power(other.formula)) {
                        if (LAST.getOrDefault(pair, -99L) + COOLDOWN > now) continue;
                        LAST.put(pair, now);
                        boolean pWeaker = power(formula) < power(other.formula);
                        ServerPlayer weak = pWeaker ? p : other.p;
                        Vec3 blastAt = pushPoint(at, weak.getEyePosition());
                        blast(level, blastAt, p, other.p, formula, other.formula);
                        CastingServer.interrupt(weak);
                    } else {
                        if (LAST.getOrDefault(pair, -99L) + COOLDOWN > now) continue;
                        LAST.put(pair, now);
                        blast(level, at, p, other.p, formula, other.formula);
                        CastingServer.interrupt(p);
                        CastingServer.interrupt(other.p);
                    }
                } else if (allied(p, other.p)) {
                    SpellFormula combined = merge(formula, other.formula);
                    MERGED.put(p.getUUID(), new Merged(combined, now + MERGE_MEMORY));
                    MERGED.put(other.p.getUUID(), new Merged(combined, now + MERGE_MEMORY));
                    if (MERGE_FX.getOrDefault(pair, -99L) + COOLDOWN <= now) {
                        MERGE_FX.put(pair, now);
                        mergeFx(level, at, formula, other.formula);
                    }
                }
            } else {
                if (LAST.getOrDefault(pair, -99L) + COOLDOWN > now) continue;
                LAST.put(pair, now);
                blast(level, at, p, other.p, null, null);
                CastingServer.interrupt(p);
                CastingServer.interrupt(other.p);
            }
        }
        SEGMENTS.add(new Segment(p, level, from, to, now, formula));
    }

    public static SpellFormula mergedFormula(ServerPlayer p) {
        Merged merged = MERGED.get(p.getUUID());
        if (merged == null) return null;
        if (merged.until < p.serverLevel().getGameTime()) {
            MERGED.remove(p.getUUID());
            return null;
        }
        return merged.formula;
    }

    public static boolean allied(ServerPlayer a, ServerPlayer b) {
        return a.getTeam() != null && a.getTeam() == b.getTeam();
    }

    public static boolean opposed(SpellFormula a, SpellFormula b) {
        for (Element x : a.elements())
            for (Element y : b.elements()) if (opposedElement(x, y)) return true;
        return false;
    }

    static boolean opposedElement(Element a, Element b) {
        for (Element x : base(a))
            for (Element y : base(b)) if (Reactions.opposed(x, y)) return true;
        return false;
    }

    private static List<Element> base(Element element) {
        return element.base() ? List.of(element) : element.parents();
    }

    public static int power(SpellFormula formula) {
        return formula.size();
    }

    public static boolean pvpHeadOn(Vec3 a0, Vec3 a1, Vec3 b0, Vec3 b1) {
        Vec3 u = a1.subtract(a0), v = b1.subtract(b0);
        if (u.lengthSqr() < 1e-4 || v.lengthSqr() < 1e-4) return false;
        return u.normalize().dot(v.normalize()) <= -.5;
    }

    static Vec3 pushPoint(Vec3 at, Vec3 weakEye) {
        Vec3 toWeak = weakEye.subtract(at);
        double distance = toWeak.length();
        if (distance < 1e-3) return at;
        return at.add(toWeak.scale(Math.min(.55 * distance, .55 * Math.min(RADIUS, distance))));
    }

    public static SpellFormula merge(SpellFormula a, SpellFormula b) {
        int[] counts = new int[Element.values().length];
        int total = 0;
        for (Element e : Element.values()) {
            counts[e.ordinal()] = a.count(e) + b.count(e);
            total += counts[e.ordinal()];
        }
        while (total > Formula.MAX) {
            int pick = -1;
            for (Element e : Element.values())
                if (counts[e.ordinal()] > 0 && (pick < 0 || counts[e.ordinal()] > counts[pick]))
                    pick = e.ordinal();
            counts[pick]--;
            total--;
        }
        return SpellFormula.of(counts);
    }

    static Vec3 crossing(Vec3 a0, Vec3 a1, Vec3 b0, Vec3 b1) {
        Vec3 u = a1.subtract(a0), v = b1.subtract(b0), w = a0.subtract(b0);
        double a = u.dot(u),
                b = u.dot(v),
                c = v.dot(v),
                d = u.dot(w),
                e = v.dot(w),
                den = a * c - b * b;
        if (a < 1e-6 || c < 1e-6) return null;
        double s = den < 1e-9 ? 0 : Math.clamp((b * e - c * d) / den, 0, 1);
        double t = (b * s + e) / c;
        if (t < 0) {
            t = 0;
            s = Math.clamp(-d / a, 0, 1);
        } else if (t > 1) {
            t = 1;
            s = Math.clamp((b - d) / a, 0, 1);
        }
        Vec3 pa = a0.add(u.scale(s)), pb = b0.add(v.scale(t));
        return pa.distanceToSqr(pb) <= TOUCH * TOUCH ? pa.add(pb).scale(.5) : null;
    }

    static void blast(
            ServerLevel level,
            Vec3 at,
            ServerPlayer a,
            ServerPlayer b,
            SpellFormula first,
            SpellFormula second) {
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 40, .3, .3, .3, .35);
        elements(level, at, first, second, 36);
        level.playSound(
                null,
                at.x,
                at.y,
                at.z,
                SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS,
                1.2f,
                1.2f);
        List<LivingEntity> victims = new ArrayList<>(SpellRuntime.near(a, at, RADIUS));
        for (ServerPlayer owner : List.of(a, b))
            if (!victims.contains(owner)
                    && owner.getBoundingBox().distanceToSqr(at) <= RADIUS * RADIUS)
                victims.add(owner);
        for (LivingEntity e : victims) {
            boolean owner = e == a || e == b;
            if (owner && !MagicConfig.selfHarm()) continue;
            double falloff =
                    1 - .5 * Math.min(1, Math.sqrt(e.getBoundingBox().distanceToSqr(at)) / RADIUS);
            float damage = (float) (DAMAGE * falloff);
            if (e instanceof Player) damage *= MagicConfig.PLAYER_DAMAGE.get().floatValue();
            if (owner) damage *= MagicConfig.selfHarmScale();
            ServerPlayer cause = e == a ? b : a;
            e.invulnerableTime = 0;
            com.restor.magicka.enemy.MagicEnemies.hurt(
                    e,
                    cause.damageSources().indirectMagic(cause, cause),
                    damage,
                    cause,
                    null,
                    false);
            Vec3 push = e.position().subtract(at).multiply(1, 0, 1);
            push = push.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : push.normalize();
            e.push(push.x * 1.6 * falloff, .55, push.z * 1.6 * falloff);
            e.hurtMarked = true;
        }
    }

    static void mergeFx(ServerLevel level, Vec3 at, SpellFormula first, SpellFormula second) {
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 18, .18, .18, .18, .12);
        elements(level, at, first, second, 24);
        level.playSound(
                null,
                at.x,
                at.y,
                at.z,
                SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.PLAYERS,
                .8f,
                1.45f);
    }

    private static void elements(
            ServerLevel level, Vec3 at, SpellFormula first, SpellFormula second, int count) {
        Element[] colors = new Element[count];
        int index = 0;
        for (SpellFormula formula : new SpellFormula[] {first, second}) {
            if (formula == null) continue;
            for (Element e : formula.elements()) if (index < count) colors[index++] = e;
        }
        if (index == 0) return;
        for (int i = 0; i < count; i++) {
            int color = colors[i % index].color;
            EpicMagic.fx(
                    level,
                    new DustParticleOptions(
                            new Vector3f(
                                    ((color >> 16) & 255) / 255f,
                                    ((color >> 8) & 255) / 255f,
                                    (color & 255) / 255f),
                            1.3f),
                    at.x,
                    at.y,
                    at.z,
                    1,
                    .28,
                    .28,
                    .28,
                    .04);
        }
    }

    private BeamClash() {}
}
