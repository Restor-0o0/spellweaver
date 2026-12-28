package com.restor.magicka.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.restor.magicka.*;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

final class BeamVisuals {
    private static final int[] PARTICLE_FX = {
        BeamStyle.FLAME,
        BeamStyle.LIQUID,
        BeamStyle.FROST,
        BeamStyle.LIGHTNING,
        BeamStyle.EARTH,
        BeamStyle.LIFE,
        BeamStyle.ARCANE_FLOW,
        BeamStyle.DEATH,
        BeamStyle.STEAM,
        BeamStyle.SHIELD,
        BeamStyle.MAGMA
    };

    static void render(
            PoseStack pose,
            VertexConsumer out,
            Vec3 camera,
            Vec3 from,
            Vec3 to,
            BeamStyle style,
            int seed,
            double radius,
            double time,
            float alpha,
            double bend) {
        Vec3 delta = to.subtract(from);
        double length = delta.length();
        if (length < .08 || alpha <= .01) return;
        Vec3 axis = delta.scale(1 / length);
        Vec3
                u =
                        axis.cross(Math.abs(axis.y) > .95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0))
                                .normalize(),
                v = axis.cross(u).normalize();
        double r = Math.max(.045, radius * style.width());
        boolean lightning = style.has(BeamStyle.LIGHTNING), liquid = style.has(BeamStyle.LIQUID);
        int segments =
                Math.clamp((int) Math.ceil(length / (lightning ? .5 : liquid ? .7 : .55)), 4, 128);
        Vec3[] points = new Vec3[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double t = i / (double) segments, envelope = Math.sin(Math.PI * t);
            Vec3 point = BeamPath.point(from, to, bend, t);
            Vec3 tangent = BeamPath.tangent(from, to, bend, t);
            Vec3
                    tu =
                            tangent.cross(
                                            Math.abs(tangent.y) > .95
                                                    ? new Vec3(1, 0, 0)
                                                    : new Vec3(0, 1, 0))
                                    .normalize(),
                    tv = tangent.cross(tu).normalize();
            double du, dv;
            if (liquid) {
                double amp = r * .62 * envelope, wave = t * length * .3;
                du = amp * Math.sin(wave * 1.3 + time * 1.5);
                dv = amp * Math.cos(wave * .9 - time * 1.1);
            } else {
                double
                        amp =
                                r
                                        * (1.4 + style.turbulence() * 2.2)
                                        * envelope
                                        * (lightning ? 1.5 : 1),
                        wave = t * length * (.65 + style.turbulence() * 2.2);
                du =
                        amp
                                * (Math.sin(wave * 1.7 + time * style.speed())
                                        + .45 * Math.sin(wave * 3.9 - time * style.speed() * 1.6));
                dv =
                        amp
                                * (Math.cos(wave * 1.3 - time * style.speed() * .8)
                                        + .45 * Math.sin(wave * 3.1 + time * style.speed() * 1.3));
            }
            points[i] = point.add(tu.scale(du)).add(tv.scale(dv));
        }
        for (int i = 0; i < segments; i++) {
            double t = (i + .5) / segments, flicker = 1;
            if (style.has(BeamStyle.FLAME))
                flicker *= 1 + .05 * Math.sin(time * 8 + t * length * 4 + seed);
            if (style.has(BeamStyle.LIQUID))
                flicker *= 1 + .04 * Math.sin(t * length * 4 - time * style.speed());
            if (style.has(BeamStyle.LIFE))
                flicker *= 1 + .05 * Math.sin(time * 4.5 + t * length * 2);
            double w = r * flicker;
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    points[i],
                    points[i + 1],
                    w * 1.35,
                    style.outer(),
                    alpha * .2f);
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    points[i],
                    points[i + 1],
                    w * .66,
                    style.body(),
                    alpha * .58f);
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    points[i],
                    points[i + 1],
                    w * .32,
                    style.inner(),
                    alpha * .86f);
            SpellVisuals.stroke(
                    pose, out, camera, points[i], points[i + 1], w * .12, style.core(), alpha);
        }
        if (style.has(BeamStyle.ARCANE_FLOW) && !liquid)
            arcaneFlow(
                    pose.last(), out, camera, from, to, style, seed, r, time, alpha * .92f, bend);
        if (lightning)
            lightningArcs(
                    pose, out, camera, from, to, axis, u, v, style, seed, length, r, time, alpha,
                    bend);
        if (style.has(BeamStyle.FROST) && !liquid)
            frostShards(
                    pose, out, camera, from, to, axis, u, v, style, seed, length, r, time, alpha,
                    bend);
        if (style.has(BeamStyle.EARTH) && !liquid)
            earthSpurs(
                    pose, out, camera, from, to, axis, u, v, style, seed, length, r, time, alpha,
                    bend);
        if (style.has(BeamStyle.STEAM)) softVeil(pose, out, camera, points, style, r, alpha);
        if (style.has(BeamStyle.SHIELD))
            shieldRings(
                    pose, out, camera, from, to, axis, u, v, style, length, r, time, alpha, bend);
        if (style.has(BeamStyle.LIFE))
            lifeMotes(pose, out, camera, from, to, axis, u, v, style, length, r, time, alpha, bend);
        if (style.has(BeamStyle.DEATH))
            deathTendrils(
                    pose, out, camera, from, to, axis, u, v, style, seed, length, r, time, alpha,
                    bend);
    }

    private static void arcaneFlow(
            PoseStack.Pose pose,
            VertexConsumer out,
            Vec3 camera,
            Vec3 from,
            Vec3 to,
            BeamStyle style,
            long seed,
            double radius,
            double time,
            float alpha,
            double bend) {
        Vec3 delta = to.subtract(from);
        double length = delta.length();
        if (length < .1) return;
        Vec3 axis = delta.scale(1 / length);
        Vec3
                u =
                        axis.cross(Math.abs(axis.y) > .95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0))
                                .normalize(),
                v = axis.cross(u).normalize();
        double guide = Math.max(.09, radius * 1.8);
        int count = Math.clamp((int) Math.ceil(length * 4.5), 56, 300);
        for (int i = 0; i < count; i++) {
            Random random = new Random(seed ^ ((long) i * 0xD1B54A32D192ED03L));
            double angle = random.nextDouble() * Math.PI * 2,
                    radial = Math.pow(random.nextDouble(), 1.8) * guide,
                    core = 1 - radial / guide;
            double tubeLength = (.45 + random.nextDouble() * 2.55) * (.5 + .5 * core),
                    tubeRadius =
                            Math.max(
                                    .012,
                                    radius
                                            * (.14 + random.nextDouble() * .42)
                                            * (.45 + .55 * core));
            double speed = (.16 + random.nextDouble() * .32) * 5,
                    distance = (random.nextDouble() * length + time * speed) % length;
            double t = distance / length;
            Vec3 tangent = BeamPath.tangent(from, to, bend, t);
            Vec3 center =
                    BeamPath.point(from, to, bend, t)
                            .add(u.scale(Math.cos(angle) * radial))
                            .add(v.scale(Math.sin(angle) * radial));
            Vec3 start = center.add(tangent.scale(-tubeLength * .5)),
                    end = center.add(tangent.scale(tubeLength * .5));
            int color = i % 9 == 0 ? style.core() : i % 4 == 0 ? style.inner() : style.accent();
            beamTube(pose, out, start, end, tubeRadius, color, alpha * (.62f + (i % 5) * .055f), 4);
        }
    }

    private static void beamTube(
            PoseStack.Pose pose,
            VertexConsumer out,
            Vec3 from,
            Vec3 to,
            double radius,
            int color,
            float alpha,
            int sides) {
        Vec3 axis = to.subtract(from);
        if (axis.lengthSqr() < 1e-8) return;
        axis = axis.normalize();
        Vec3
                u =
                        axis.cross(Math.abs(axis.y) > .95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0))
                                .normalize(),
                v = axis.cross(u).normalize();
        float red = ((color >> 16) & 255) / 255f,
                green = ((color >> 8) & 255) / 255f,
                blue = (color & 255) / 255f;
        for (int i = 0; i < sides; i++) {
            double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
            Vec3 u0 = u.scale(Math.cos(a) * radius).add(v.scale(Math.sin(a) * radius)),
                    u1 = u.scale(Math.cos(b) * radius).add(v.scale(Math.sin(b) * radius));
            for (Vec3 point :
                    new Vec3[] {
                        from.add(u0),
                        from.add(u1),
                        to.add(u1),
                        to.add(u0),
                        from.add(u0),
                        to.add(u0),
                        to.add(u1),
                        from.add(u1)
                    })
                out.addVertex(pose.pose(), (float) point.x, (float) point.y, (float) point.z)
                        .setColor(red, green, blue, alpha);
        }
    }

    private static void lightningArcs(
            PoseStack pose,
            VertexConsumer out,
            Vec3 camera,
            Vec3 from,
            Vec3 to,
            Vec3 axis,
            Vec3 u,
            Vec3 v,
            BeamStyle style,
            long seed,
            double length,
            double r,
            double time,
            float alpha,
            double bend) {
        for (int bolt = 0; bolt < 2; bolt++) {
            int steps = Math.clamp((int) (length / .5), 6, 48);
            Vec3 prev = from;
            double amp = r * (bolt == 0 ? 3.6 : 2.0), speed = bolt == 0 ? .34 : .27;
            for (int i = 1; i <= steps; i++) {
                double t = i / (double) steps, envelope = Math.sin(Math.PI * t);
                double ou =
                        jag(seed ^ (bolt * 0x632BE59BD9B4E019L), i, time, speed) * amp * envelope;
                double ov =
                        jag(seed ^ (bolt * 0x8D5B2F1A7C3E9A01L), i, time, speed) * amp * envelope;
                Vec3 point =
                        i == steps
                                ? to
                                : BeamPath.point(from, to, bend, t)
                                        .add(u.scale(ou))
                                        .add(v.scale(ov));
                double width = Math.max(.012, r * (bolt == 0 ? .15 : .085));
                SpellVisuals.stroke(
                        pose,
                        out,
                        camera,
                        prev,
                        point,
                        width,
                        bolt == 0 ? style.core() : style.inner(),
                        alpha * (bolt == 0 ? .92f : .48f));
                prev = point;
            }
        }
        for (int branch = 0; branch < 2; branch++) {
            double start = .25 + .5 * Math.sin(time * .14 + branch * 2.1 + seed);
            Vec3 base = BeamPath.point(from, to, bend, Math.clamp(start, 0, 1));
            double branchLength = r * (2.4 + 1.0 * Math.sin(time * .19 + branch * 1.7) + 1.0);
            double angle = time * .24 + branch * 2.3 + seed;
            Vec3 dir =
                    axis.scale(.8)
                            .add(u.scale(Math.cos(angle) * 1.2))
                            .add(v.scale(Math.sin(angle) * 1.2))
                            .normalize();
            Vec3 prev = base;
            int parts = 4;
            for (int k = 1; k <= parts; k++) {
                double jitter = r * (.5 + .25 * k);
                Vec3 next =
                        base.add(dir.scale(branchLength * k / parts))
                                .add(u.scale(jag(seed ^ branch, 20 + k, time, .3) * jitter))
                                .add(v.scale(jag(seed ^ branch, 40 + k, time, .3) * jitter));
                SpellVisuals.stroke(
                        pose,
                        out,
                        camera,
                        prev,
                        next,
                        Math.max(.01, r * .09),
                        style.inner(),
                        alpha * (1 - k / (parts + 1f)) * .55f);
                prev = next;
            }
        }
    }

    private static double jag(long seed, int index, double time, double speed) {
        double value = time * speed;
        long tick = (long) Math.floor(value);
        return hash(seed, index, tick) * .65 + hash(seed, index * 31, tick + 1) * .35;
    }

    private static double noise(long seed, int index, double time, double speed) {
        double value = time * speed;
        long tick = (long) Math.floor(value);
        double f = value - tick;
        f = f * f * (3 - 2 * f);
        return hash(seed, index, tick)
                + (hash(seed, index, tick + 1) - hash(seed, index, tick)) * f;
    }

    private static double hash(long seed, int index, long tick) {
        long h = seed ^ (index * 0x9E3779B97F4A7C15L) ^ (tick * 0xBF58476D1CE4E5B9L);
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return ((h >>> 11) * (1.0 / 9007199254740992.0)) * 2 - 1;
    }

    private static void frostShards(
            PoseStack pose,
            VertexConsumer out,
            Vec3 camera,
            Vec3 from,
            Vec3 to,
            Vec3 axis,
            Vec3 u,
            Vec3 v,
            BeamStyle style,
            long seed,
            double length,
            double r,
            double time,
            float alpha,
            double bend) {
        int count = Math.clamp((int) (length / 1.35), 3, 18);
        for (int i = 0; i < count; i++) {
            Random random = new Random(seed ^ ((long) (i + 1) * 0x94D049BB133111EBL));
            double t = (i + .25 + random.nextDouble() * .5) / count;
            if (t >= .96) continue;
            Vec3 center = BeamPath.point(from, to, bend, t);
            double angle = time * .35 + i * 1.7 + random.nextDouble() * .4;
            Vec3 side = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
            double len = r * (1.5 + .7 * Math.sin(i * 2.1 + time * 2.4)) + r * .4;
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    center,
                    center.add(side.scale(len)).add(axis.scale(len * .35)),
                    Math.max(.018, r * .15),
                    style.inner(),
                    alpha * .55f);
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    center,
                    center.add(side.scale(-len * .65)).add(axis.scale(-len * .2)),
                    Math.max(.014, r * .1),
                    style.core(),
                    alpha * .42f);
        }
    }

    private static void earthSpurs(
            PoseStack pose,
            VertexConsumer out,
            Vec3 camera,
            Vec3 from,
            Vec3 to,
            Vec3 axis,
            Vec3 u,
            Vec3 v,
            BeamStyle style,
            long seed,
            double length,
            double r,
            double time,
            float alpha,
            double bend) {
        int count = Math.clamp((int) (length / 1.7), 2, 12);
        Random random = new Random(seed ^ 0x632BE59BD9B4E019L);
        for (int i = 0; i < count; i++) {
            double t = (i + random.nextDouble()) / count;
            if (t < .05 || t > .95) continue;
            Vec3 center = BeamPath.point(from, to, bend, t);
            double angle = random.nextDouble() * Math.PI * 2;
            Vec3 dir = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
            double size = r * (1.2 + random.nextDouble() * 1.5);
            Vec3 tip =
                    center.add(dir.scale(size))
                            .add(axis.scale((random.nextDouble() - .5) * size * .8));
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    center,
                    tip,
                    Math.max(.028, r * .28),
                    style.body(),
                    alpha * .68f);
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    center,
                    tip,
                    Math.max(.012, r * .12),
                    style.inner(),
                    alpha * .5f);
        }
    }

    private static void softVeil(
            PoseStack pose,
            VertexConsumer out,
            Vec3 camera,
            Vec3[] points,
            BeamStyle style,
            double r,
            float alpha) {
        for (int i = 0; i + 1 < points.length; i += 2) {
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    points[i],
                    points[i + 1],
                    r * 2.5,
                    style.outer(),
                    alpha * .09f);
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    points[i],
                    points[i + 1],
                    r * 1.8,
                    style.inner(),
                    alpha * .08f);
        }
    }

    private static void shieldRings(
            PoseStack pose,
            VertexConsumer out,
            Vec3 camera,
            Vec3 from,
            Vec3 to,
            Vec3 axis,
            Vec3 u,
            Vec3 v,
            BeamStyle style,
            double length,
            double r,
            double time,
            float alpha,
            double bend) {
        int count = Math.clamp((int) (length / 1.8), 2, 12);
        for (int i = 0; i < count; i++) {
            double t = (i / (double) count + time * .2) % 1;
            double edge = Math.min(1, Math.min(t, .96 - t) * 12);
            if (edge <= 0) continue;
            Vec3 center = BeamPath.point(from, to, bend, t);
            double ringRadius = r * (2.2 + .3 * Math.sin(time * 3 + i));
            int steps = 12;
            Vec3 previous = null;
            for (int k = 0; k <= steps; k++) {
                double a = k * Math.PI * 2 / steps;
                Vec3 point =
                        center.add(u.scale(Math.cos(a) * ringRadius))
                                .add(v.scale(Math.sin(a) * ringRadius));
                if (previous != null)
                    SpellVisuals.stroke(
                            pose,
                            out,
                            camera,
                            previous,
                            point,
                            Math.max(.014, r * .12),
                            k % 3 == 0 ? style.core() : style.inner(),
                            alpha * (float) edge * .55f);
                previous = point;
            }
        }
    }

    private static void lifeMotes(
            PoseStack pose,
            VertexConsumer out,
            Vec3 camera,
            Vec3 from,
            Vec3 to,
            Vec3 axis,
            Vec3 u,
            Vec3 v,
            BeamStyle style,
            double length,
            double r,
            double time,
            float alpha,
            double bend) {
        for (int k = 0; k < 4; k++) {
            double t = .08 + .84 * ((time * .16 + k * .25) % 1);
            Vec3 center = BeamPath.point(from, to, bend, t);
            double angle = time * .9 + k * 2.1, rad = r * (1.8 + .4 * Math.sin(time * 3 + k));
            Vec3 point =
                    center.add(u.scale(Math.cos(angle) * rad)).add(v.scale(Math.sin(angle) * rad));
            double size = Math.max(.03, r * .55);
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    point.add(u.scale(-size)),
                    point.add(u.scale(size)),
                    .018,
                    style.core(),
                    alpha * .8f);
            SpellVisuals.stroke(
                    pose,
                    out,
                    camera,
                    point.add(v.scale(-size)),
                    point.add(v.scale(size)),
                    .018,
                    style.inner(),
                    alpha * .7f);
        }
    }

    private static void deathTendrils(
            PoseStack pose,
            VertexConsumer out,
            Vec3 camera,
            Vec3 from,
            Vec3 to,
            Vec3 axis,
            Vec3 u,
            Vec3 v,
            BeamStyle style,
            long seed,
            double length,
            double r,
            double time,
            float alpha,
            double bend) {
        for (int k = 0; k < 3; k++) {
            int steps = Math.clamp((int) (length / .9), 4, 32);
            Vec3 previous = null;
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps, envelope = Math.sin(Math.PI * t);
                double phase = k * 2.1 + i * .45 - t * time * 2.2;
                Vec3 point =
                        BeamPath.point(from, to, bend, t)
                                .add(u.scale(Math.sin(phase) * r * (1.4 + k * .5) * envelope))
                                .add(
                                        v.scale(
                                                Math.cos(phase * .8 + k)
                                                        * r
                                                        * (1.1 + k * .3)
                                                        * envelope));
                if (previous != null)
                    SpellVisuals.stroke(
                            pose,
                            out,
                            camera,
                            previous,
                            point,
                            Math.max(.012, r * (.16 - k * .03)),
                            k == 0 ? style.accent() : style.outer(),
                            alpha * (.5f - k * .12f));
                previous = point;
            }
        }
    }

    static void particles(Minecraft mc, MagicNetwork.Visual p, int age) {
        if (mc.level == null) return;
        var level = mc.level;
        var random = level.random;
        BeamStyle style = BeamStyle.of(Formula.unpack(p.formula()).key());
        Vec3 delta = p.to().subtract(p.from());
        double length = delta.length();
        if (length < .1) return;
        double spread = Math.max(.12, Math.min(1.4, p.radius() * 2.2));
        int budget = age % 2 == 0 ? 3 : 2;
        for (int n = 0; n < budget; n++) {
            int effect = pickEffect(style.effects(), random);
            if (effect == 0) continue;
            double t = random.nextDouble();
            Vec3 point = BeamPath.point(p.from(), p.to(), p.bend(), t);
            Vec3 look = BeamPath.tangent(p.from(), p.to(), p.bend(), t);
            point =
                    point.add(
                            (random.nextDouble() - .5) * spread,
                            (random.nextDouble() - .5) * spread,
                            (random.nextDouble() - .5) * spread);
            double vx = (random.nextDouble() - .5) * .04,
                    vy = (random.nextDouble() - .5) * .04,
                    vz = (random.nextDouble() - .5) * .04;
            ParticleOptions type;
            switch (effect) {
                case BeamStyle.FLAME -> {
                    type = random.nextInt(3) == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME;
                    vy = .025 + random.nextDouble() * .035;
                }
                case BeamStyle.LIQUID -> {
                    int pick = random.nextInt(6);
                    type =
                            pick < 2
                                    ? ParticleTypes.FALLING_WATER
                                    : pick < 4
                                            ? ParticleTypes.SPLASH
                                            : pick == 4
                                                    ? ParticleTypes.DRIPPING_WATER
                                                    : ParticleTypes.BUBBLE_POP;
                    vx = look.x * .09 + (random.nextDouble() - .5) * .03;
                    vy = look.y * .09 - .012;
                    vz = look.z * .09 + (random.nextDouble() - .5) * .03;
                }
                case BeamStyle.FROST -> {
                    type =
                            random.nextInt(7) == 0
                                    ? new BlockParticleOption(
                                            ParticleTypes.BLOCK,
                                            Blocks.PACKED_ICE.defaultBlockState())
                                    : ParticleTypes.SNOWFLAKE;
                    vy = .01 + random.nextDouble() * .015;
                }
                case BeamStyle.LIGHTNING -> {
                    type = ParticleTypes.ELECTRIC_SPARK;
                    vx = (random.nextDouble() - .5) * .28;
                    vy = (random.nextDouble() - .5) * .28;
                    vz = (random.nextDouble() - .5) * .28;
                }
                case BeamStyle.EARTH -> {
                    type =
                            new BlockParticleOption(
                                    ParticleTypes.BLOCK,
                                    random.nextBoolean()
                                            ? Blocks.STONE.defaultBlockState()
                                            : Blocks.COARSE_DIRT.defaultBlockState());
                    vy = -.01;
                }
                case BeamStyle.LIFE -> type = ParticleTypes.HAPPY_VILLAGER;
                case BeamStyle.ARCANE_FLOW -> type = ParticleTypes.END_ROD;
                case BeamStyle.DEATH -> {
                    type = random.nextBoolean() ? ParticleTypes.SOUL : ParticleTypes.SMOKE;
                    vy = .025;
                }
                case BeamStyle.STEAM -> {
                    type = ParticleTypes.CLOUD;
                    vy = .02;
                }
                case BeamStyle.SHIELD -> {
                    type = random.nextBoolean() ? ParticleTypes.WAX_ON : ParticleTypes.END_ROD;
                }
                case BeamStyle.MAGMA -> {
                    type = random.nextBoolean() ? ParticleTypes.LAVA : ParticleTypes.SMALL_FLAME;
                    vy = .015;
                }
                default -> type = ParticleTypes.END_ROD;
            }
            level.addParticle(type, point.x, point.y, point.z, vx, vy, vz);
        }
    }

    private static int pickEffect(int effects, net.minecraft.util.RandomSource random) {
        int count = Integer.bitCount(effects & allParticleEffects());
        if (count == 0) return 0;
        int index = random.nextInt(count);
        for (int fx : PARTICLE_FX) if ((effects & fx) != 0 && index-- == 0) return fx;
        return 0;
    }

    private static int allParticleEffects() {
        int mask = 0;
        for (int fx : PARTICLE_FX) mask |= fx;
        return mask;
    }

    static void ambient(Minecraft mc, MagicNetwork.Visual p) {
        if (mc.level == null) return;
        SpellFormula formula = Formula.unpack(p.formula()).key();
        BeamStyle style = BeamStyle.of(formula);
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 delta = p.to().subtract(p.from());
        double length2 = delta.lengthSqr();
        double t =
                length2 < 1e-4
                        ? 0
                        : Math.clamp(camera.subtract(p.from()).dot(delta) / length2, 0, 1);
        Vec3 near = BeamPath.point(p.from(), p.to(), p.bend(), t);
        if (near.distanceToSqr(camera) > 24 * 24) return;
        float pitch =
                style.has(BeamStyle.LIGHTNING)
                        ? 1.6f
                        : style.has(BeamStyle.STEAM)
                                ? 1.5f
                                : style.has(BeamStyle.FLAME)
                                        ? 1.1f
                                        : style.has(BeamStyle.FROST)
                                                ? 1.4f
                                                : style.has(BeamStyle.LIQUID)
                                                        ? 1.2f
                                                        : style.has(BeamStyle.EARTH)
                                                                ? .7f
                                                                : style.has(BeamStyle.LIFE)
                                                                        ? 1.4f
                                                                        : style.has(BeamStyle.DEATH)
                                                                                ? .8f
                                                                                : 1.1f;
        mc.level.playLocalSound(
                near.x, near.y, near.z, SpellVfx.tone(formula), SoundSource.PLAYERS, .08f, pitch, false);
    }

    private BeamVisuals() {}
}
