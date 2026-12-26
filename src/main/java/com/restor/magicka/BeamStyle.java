package com.restor.magicka;

/** Visual style parameters for one rendered beam type. */
public record BeamStyle(
        int outer,
        int body,
        int inner,
        int core,
        int accent,
        int effects,
        float turbulence,
        float speed,
        float width) {
    public static final int ARCANE_FLOW = 1,
            LIGHTNING = 2,
            FLAME = 4,
            LIQUID = 8,
            FROST = 16,
            EARTH = 32,
            LIFE = 64,
            DEATH = 128,
            STEAM = 256,
            SHIELD = 512,
            MAGMA = 1024;

    public static BeamStyle of(SpellFormula formula) {
        double r = 0, g = 0, b = 0;
        float turb = 0, speed = 0, width = 0;
        int total = 0, effects = 0;
        for (Element e : Element.values()) {
            int n = formula.count(e);
            if (n == 0) continue;
            int c = e.color;
            r += ((c >> 16) & 255) * n;
            g += ((c >> 8) & 255) * n;
            b += (c & 255) * n;
            total += n;
            turb +=
                    n
                            * switch (e) {
                                case FIRE -> .16f;
                                case WATER -> .10f;
                                case COLD -> .05f;
                                case LIGHTNING -> .28f;
                                case EARTH -> .14f;
                                case LIFE -> .06f;
                                case ARCANE -> .05f;
                                case DEATH -> .13f;
                                case STEAM -> .12f;
                                case ICE -> .05f;
                                case SHIELD -> .03f;
                                case MAGMA -> .14f;
                            };
            speed +=
                    n
                            * switch (e) {
                                case FIRE -> 5f;
                                case WATER -> 4f;
                                case COLD -> 3f;
                                case LIGHTNING -> 11f;
                                case EARTH -> 3f;
                                case LIFE -> 3f;
                                case ARCANE -> 10f;
                                case DEATH -> 4f;
                                case STEAM -> 3f;
                                case ICE -> 3f;
                                case SHIELD -> 2f;
                                case MAGMA -> 4f;
                            };
            width +=
                    n
                            * switch (e) {
                                case FIRE -> 1f;
                                case WATER -> .82f;
                                case COLD -> .95f;
                                case LIGHTNING -> .8f;
                                case EARTH -> 1.15f;
                                case LIFE -> 1f;
                                case ARCANE -> .95f;
                                case DEATH -> 1f;
                                case STEAM -> 1.25f;
                                case ICE -> .95f;
                                case SHIELD -> 1.05f;
                                case MAGMA -> 1.45f;
                            };
            effects |=
                    switch (e) {
                        case FIRE -> FLAME;
                        case WATER -> LIQUID;
                        case COLD -> FROST;
                        case LIGHTNING -> LIGHTNING;
                        case EARTH -> EARTH;
                        case LIFE -> LIFE;
                        case ARCANE -> ARCANE_FLOW;
                        case DEATH -> DEATH;
                        case STEAM -> STEAM;
                        case ICE -> FROST;
                        case SHIELD -> SHIELD;
                        case MAGMA -> MAGMA | FLAME;
                    };
        }
        if (total == 0) {
            int c = Element.ARCANE.color;
            r = (c >> 16) & 255;
            g = (c >> 8) & 255;
            b = c & 255;
            total = 1;
            turb = .08f;
            speed = 6;
            width = 1;
            effects = ARCANE_FLOW;
        }
        int palette = pack(r / total, g / total, b / total);
        return new BeamStyle(
                mix(palette, 0x101018, .34f),
                palette,
                mix(palette, 0xFFFFFF, .48f),
                mix(palette, 0xFFFFFF, .84f),
                mix(palette, 0xFFFFFF, .24f),
                effects,
                (float) Math.clamp(turb / total, .03f, .34f),
                (float) Math.clamp(speed / total, 2f, 12f),
                (float) Math.clamp(width / total, .7f, 1.6f));
    }

    public boolean has(int effect) {
        return (effects & effect) != 0;
    }

    public static int mix(int a, int b, float t) {
        t = Math.clamp(t, 0, 1);
        int ar = (a >> 16) & 255,
                ag = (a >> 8) & 255,
                ab = a & 255,
                br = (b >> 16) & 255,
                bg = (b >> 8) & 255,
                bb = b & 255;
        return pack(ar + (br - ar) * t, ag + (bg - ag) * t, ab + (bb - ab) * t);
    }

    private static int pack(double r, double g, double b) {
        return ((int) Math.clamp(Math.round(r), 0, 255) << 16)
                | ((int) Math.clamp(Math.round(g), 0, 255) << 8)
                | (int) Math.clamp(Math.round(b), 0, 255);
    }
}
