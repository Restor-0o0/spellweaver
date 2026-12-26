package com.restor.magicka;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Curved beam geometry, origin and trajectory tracing. */
public final class BeamPath {
    public record Trajectory(Vec3 end, double bend) {}

    public static boolean curved(SpellFormula formula) {
        return formula.water() > 0 || formula.magma() > 0;
    }

    public static double gravity(SpellFormula formula) {
        return .0035;
    }

    /** Local offset in the caster view frame: x forward, y up, z right. */
    public static Vec3 handOffset(int size) {
        return new Vec3(.72 + .05 * size, -.5 - .04 * size, .55);
    }

    /**
     * View-relative cast point; uses only the horizontal view so looking down never drops it into
     * the floor.
     */
    public static Vec3 origin(Vec3 eye, Vec3 forward, int size) {
        return origin(eye, forward, 0, size);
    }

    public static Vec3 origin(Vec3 eye, Vec3 view, float yRot, int size) {
        Vec3 dir = view.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, yRot) : view.normalize();
        Vec3 flat = new Vec3(dir.x, 0, dir.z);
        Vec3 forward =
                flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, yRot) : flat.normalize();
        if (forward.lengthSqr() < 1e-6) forward = new Vec3(0, 0, 1);
        Vec3 right = forward.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 hand = handOffset(size);
        return eye.add(forward.scale(hand.x)).add(new Vec3(0, hand.y, 0)).add(right.scale(hand.z));
    }

    /** Shared server/client cast point clamped above the feet and pulled back from solid blocks. */
    public static Vec3 castOrigin(
            Level level, Entity context, Vec3 eye, Vec3 view, float yRot, int size, double feetY) {
        Vec3 origin = origin(eye, view, yRot, size);
        if (origin.y < feetY + .35) origin = new Vec3(origin.x, feetY + .35, origin.z);
        var hit =
                level.clip(
                        new ClipContext(
                                eye,
                                origin,
                                ClipContext.Block.COLLIDER,
                                ClipContext.Fluid.NONE,
                                context));
        if (hit.getType() != HitResult.Type.MISS) {
            Vec3 delta = origin.subtract(eye);
            if (delta.lengthSqr() > 1e-6)
                origin = hit.getLocation().subtract(delta.normalize().scale(.08));
        }
        return origin;
    }

    public static Trajectory trace(
            Level level, Entity context, SpellFormula formula, Vec3 origin, Vec3 aim) {
        Vec3 straight =
                level.clip(
                                new ClipContext(
                                        origin,
                                        aim,
                                        ClipContext.Block.COLLIDER,
                                        ClipContext.Fluid.NONE,
                                        context))
                        .getLocation();
        double distance = origin.distanceTo(straight);
        if (!curved(formula) || distance < .2) return new Trajectory(straight, 0);
        Vec3 direction = aim.subtract(origin);
        if (direction.lengthSqr() < 1e-8) return new Trajectory(straight, 0);
        direction = direction.normalize();
        double hlen = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        if (hlen < .12) {
            if (direction.y < 0) return new Trajectory(straight, 0);
            Vec3 bias = Vec3.directionFromRotation(0, context.getYRot());
            direction = direction.add(bias.scale(.18)).normalize();
            hlen = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        }
        double
                k =
                        gravity(formula)
                                / (hlen * hlen)
                                * (1 + 2.5 * Math.max(0, direction.y) * Math.max(0, direction.y)),
                slope = direction.y / hlen;
        Vec3 horizontal = new Vec3(direction.x / hlen, 0, direction.z / hlen);
        double limit = Math.min(96, Math.max(1.5, distance));
        Vec3 previous = origin;
        double arc = 0, h = 0;
        for (int step = 0; step < 96; step++) {
            double local = Math.abs(slope - 2 * k * h),
                    dh = 2.2 / Math.max(1, Math.sqrt(1 + local * local));
            double nh = h + dh, ny = origin.y + slope * nh - k * nh * nh;
            Vec3 ahead = origin.add(horizontal.scale(nh));
            Vec3 next = new Vec3(ahead.x, ny, ahead.z);
            double segment = previous.distanceTo(next);
            if (arc + segment >= limit) {
                double f = (limit - arc) / Math.max(1e-6, segment);
                Vec3 last = previous.lerp(next, f);
                var hit =
                        level.clip(
                                new ClipContext(
                                        previous,
                                        last,
                                        ClipContext.Block.COLLIDER,
                                        ClipContext.Fluid.NONE,
                                        context));
                Vec3 end = hit.getType() != HitResult.Type.MISS ? hit.getLocation() : last;
                return new Trajectory(end, bend(origin, end, k));
            }
            var hit =
                    level.clip(
                            new ClipContext(
                                    previous,
                                    next,
                                    ClipContext.Block.COLLIDER,
                                    ClipContext.Fluid.NONE,
                                    context));
            if (hit.getType() != HitResult.Type.MISS)
                return new Trajectory(hit.getLocation(), bend(origin, hit.getLocation(), k));
            previous = next;
            h = nh;
            arc += segment;
        }
        return new Trajectory(previous, bend(origin, previous, k));
    }

    public static double bend(Vec3 from, Vec3 to, double gravity) {
        double dx = to.x - from.x, dz = to.z - from.z;
        return gravity * (dx * dx + dz * dz) / 4;
    }

    public static Vec3 point(Vec3 from, Vec3 to, double bend, double t) {
        Vec3 point = from.lerp(to, t);
        return bend <= 0 ? point : point.add(0, bend * 4 * t * (1 - t), 0);
    }

    public static Vec3 tangent(Vec3 from, Vec3 to, double bend, double t) {
        Vec3 delta = to.subtract(from);
        if (bend > 0) delta = delta.add(0, bend * 4 * (1 - 2 * t), 0);
        return delta.lengthSqr() < 1e-8 ? new Vec3(0, 0, 1) : delta.normalize();
    }

    private BeamPath() {}
}
