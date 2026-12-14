package crystallize.graphics;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Interp;
import arc.math.Mathf;
import arc.math.Rand;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.entities.Effect;
import mindustry.entities.Effect.EffectContainer;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;

public final class CrystSpawnFx {
    public static final Color CRACK = Color.valueOf("1d0733");
    private static final Rand rand = new Rand();
    private static final float[] R = new float[12];
    private static final float[] quad = new float[24];

    private CrystSpawnFx() {}
    
    public static Effect create(int size, float duration, float revealAt, Color ringColor, Color sparkColor) {
        float reveal = Mathf.clamp(revealAt, 0.05f, 0.95f);
        float px = size * Vars.tilesize;
        Color light = new Color(ringColor);
        Color dark = new Color(sparkColor).lerp(CRACK, 0.3f);
        Effect fx = new Effect(duration, px * 3f + 100f, e -> render(e, size, reveal, ringColor, sparkColor, light, dark));
        fx.layer(Layer.bullet - 1f);

        return fx;
    }
    
    public static void crystal(float x, float y, float ang, float len, float wid, Color light, Color dark, float a, float flash) {
        if(len <= 0.05f || wid <= 0.05f) return;
        crystalTris(x, y, ang, len + 0.9f, wid + 0.7f, CRACK, CRACK, a * 0.9f);
        Color l = Tmp.c1.set(light).lerp(Color.white, flash);
        Color d = Tmp.c2.set(dark).lerp(Color.white, flash);
        crystalTris(x, y, ang, len, wid, l, d, a);
        Draw.color(Color.white, a * 0.45f);
        Lines.stroke(0.5f);
        Lines.line(
            x + Angles.trnsx(ang, -len * 0.3f), y + Angles.trnsy(ang, -len * 0.3f),
            x + Angles.trnsx(ang, len), y + Angles.trnsy(ang, len));
    }

    /** A crystal whose colour follows the animated gradient, like the body of a xeno block. */
    public static void crystal(float x, float y, float ang, float len, float wid, CrystGradient g, float a, float flash) {
        if(len <= 0.05f || wid <= 0.05f) return;
        crystalTris(x, y, ang, len + 0.9f, wid + 0.7f, CRACK, CRACK, a * 0.9f);

        float tx = x + Angles.trnsx(ang, len), ty = y + Angles.trnsy(ang, len);
        float bx = x + Angles.trnsx(ang, -len * 0.3f), by = y + Angles.trnsy(ang, -len * 0.3f);
        float lx = x + Angles.trnsx(ang + 90f, wid), ly = y + Angles.trnsy(ang + 90f, wid);
        float rx = x + Angles.trnsx(ang - 90f, wid), ry = y + Angles.trnsy(ang - 90f, wid);

        TextureRegion white = Core.atlas.white();
        float u = (white.u + white.u2) * 0.5f, v = (white.v + white.v2) * 0.5f;
        float mix = Draw.getMixColorPacked();

        float tip = gradBits(g, tx, ty, 0.1f, 0f, a, flash);
        float base = gradBits(g, bx, by, 0f, 0.1f, a, flash);
        float left = gradBits(g, lx, ly, 0.2f, 0f, a, flash);
        float right = gradBits(g, rx, ry, 0f, 0.22f, a, flash);

        facet(white, u, v, mix, tx, ty, tip, lx, ly, left, bx, by, base);
        facet(white, u, v, mix, tx, ty, tip, rx, ry, right, bx, by, base);

        Draw.color(Color.white, a * 0.45f);
        Lines.stroke(0.5f);
        Lines.line(bx, by, tx, ty);
    }

    private static float gradBits(CrystGradient g, float px, float py, float lighten, float darken, float a, float flash) {
        Color c = g.colorAt(px, py, Tmp.c1);

        if(lighten > 0f) c.lerp(Color.white, lighten);
        if(darken > 0f) c.lerp(CRACK, darken);
        if(flash > 0f) c.lerp(Color.white, flash);
        c.a = a;

        return c.toFloatBits();
    }

    private static void facet(TextureRegion white, float u, float v, float mix,
                              float x1, float y1, float c1, float x2, float y2, float c2, float x3, float y3, float c3) {
        int o = 0;
        quad[o++] = x1; quad[o++] = y1; quad[o++] = c1; quad[o++] = u; quad[o++] = v; quad[o++] = mix;
        quad[o++] = x2; quad[o++] = y2; quad[o++] = c2; quad[o++] = u; quad[o++] = v; quad[o++] = mix;
        quad[o++] = x3; quad[o++] = y3; quad[o++] = c3; quad[o++] = u; quad[o++] = v; quad[o++] = mix;
        quad[o++] = x3; quad[o++] = y3; quad[o++] = c3; quad[o++] = u; quad[o++] = v; quad[o++] = mix;
        Draw.vert(white.texture, quad, 0, 24);
    }

    private static void crystalTris(float x, float y, float ang, float len, float wid, Color left, Color right, float a) {
        float tx = x + Angles.trnsx(ang, len), ty = y + Angles.trnsy(ang, len);
        float bx = x + Angles.trnsx(ang, -len * 0.3f), by = y + Angles.trnsy(ang, -len * 0.3f);
        float lx = x + Angles.trnsx(ang + 90f, wid), ly = y + Angles.trnsy(ang + 90f, wid);
        float rx = x + Angles.trnsx(ang - 90f, wid), ry = y + Angles.trnsy(ang - 90f, wid);
        Draw.color(left, a);
        Fill.tri(tx, ty, lx, ly, bx, by);
        Draw.color(right, a);
        Fill.tri(tx, ty, rx, ry, bx, by);
    }

    private static void render(EffectContainer e, int size, float reveal, Color ring, Color spark, Color light, Color dark) {
        float t = e.fin();
        boolean rising = t < reveal;
        float rise = Mathf.clamp(t / reveal);
        float shat = rising ? 0f : (t - reveal) / (1f - reveal);
        float px = size * Vars.tilesize;
        int count = Math.min(40, Mathf.round(4f + size * size * 2.4f));
        float crackFlash = Mathf.clamp((rise - 0.8f) / 0.2f);
        rand.setSeed(e.id * 9973L + 17L);

        float groundAlpha = rising ? Mathf.clamp(rise * 3f) : 1f - Interp.pow2In.apply(shat);
        Draw.z(Layer.bullet - 2f);
        Drawf.shadow(e.x, e.y, px * 0.8f, 0.5f * groundAlpha);

        for(int i = 0; i < count; i++) {
            for(int j = 0; j < R.length; j++) R[j] = rand.nextFloat();
            float dist = Mathf.sqrt(R[0]) * px * 0.42f;
            float pa = R[1] * 360f;
            float bx = e.x + Angles.trnsx(pa, dist);
            float by = e.y + Angles.trnsy(pa, dist);
            float ang = pa + (R[2] - 0.5f) * 90f;
            float len = px * (0.2f + R[3] * 0.32f);
            float wid = len * (0.26f + R[4] * 0.16f);

            if(rising) {
                drawRisingCrystal(i, rise, crackFlash, bx, by, ang, len, wid, light, dark);
            } else {
                drawShards(shat, size, bx, by, pa, ang, len, light, dark);
            }
        }

        if(!rising) drawShatterBurst(e, size, shat, ring, spark);
        Draw.reset();
    }
    
    private static void drawRisingCrystal(int index, float rise, float crackFlash, float bx, float by,
                                          float ang, float len, float wid, Color light, Color dark) {
        float delay = R[5] * 0.4f;
        float riseDur = 0.5f + R[6] * 0.15f;
        float p = Mathf.clamp((rise - delay) / riseDur);

        if(p <= 0f) return;
        float k = Interp.pow3Out.apply(p);
        Draw.z(Layer.bullet - 2f);
        Draw.color(CRACK, 0.85f * Mathf.clamp(p * 2f));
        Lines.stroke(0.7f);
        float crackLen = len * 0.9f * k;
        Lines.lineAngle(bx, by, R[7] * 360f, crackLen);
        Lines.lineAngle(bx, by, R[8] * 360f, crackLen * 0.75f);

        Draw.z(Layer.bullet - 1f + index * 0.001f);
        float shake = crackFlash > 0f ? Mathf.range(0.4f) * crackFlash : 0f;
        crystal(bx + shake, by + shake, ang, len * k, wid * (0.6f + 0.4f * k), light, dark, 1f, crackFlash * 0.7f);
    }
    
    private static void drawShards(float shat, int size, float bx, float by, float pa, float ang, float len,
                                   Color light, Color dark) {
        Draw.z(Layer.effect);
        float s = Interp.pow2Out.apply(shat);
        float a = 1f - Interp.pow2In.apply(shat);
        float shrink = 1f - Interp.pow2In.apply(shat);

        for(int f = 0; f < 2; f++) {
            int o = 9 + f;
            float dir = pa + (R[o % R.length] - 0.5f) * 100f + f * 37f;
            float fd = (3f + (R[(o + 1) % R.length] + f * 0.3f) * (5f + size * 2.4f)) * s;
            float sx = bx + Angles.trnsx(ang, len * 0.5f) + Angles.trnsx(dir, fd);
            float sy = by + Angles.trnsy(ang, len * 0.5f) + Angles.trnsy(dir, fd);
            float spin = ang + R[11] * 360f * s * (f == 0 ? 1f : -1f);
            float fl = len * (0.38f - 0.1f * f) * shrink;
            crystal(sx, sy, spin, fl, fl * 0.35f, light, dark, a, 0f);
        }
    }
    
    private static void drawShatterBurst(EffectContainer e, int size, float shat, Color ring, Color spark) {
        float px = size * Vars.tilesize;
        Draw.z(Layer.effect);
        float s = Interp.pow2Out.apply(shat);
        float flash = 1f - Mathf.clamp(shat * 3.2f);

        if(flash > 0f) {
            Draw.color(Color.white, flash * 0.4f);
            Fill.circle(e.x, e.y, px * 0.6f);
        }

        Draw.color(ring, 1f - shat);
        Lines.stroke(0.4f + 1.8f * (1f - shat));
        Lines.circle(e.x, e.y, px * (0.5f + 1.0f * s));

        Draw.color(spark, 1f - shat);
        Lines.stroke(0.5f + 0.9f * (1f - shat));
        int sparks = 6 + size * 3;

        for(int i = 0; i < sparks; i++) {
            float ang = rand.nextFloat() * 360f;
            float len = px * (0.35f + rand.nextFloat() * 0.55f);
            float r1 = len * s;
            float r2 = r1 + len * 0.28f * (1f - shat);
            Lines.line(
                e.x + Angles.trnsx(ang, r1), e.y + Angles.trnsy(ang, r1),
                e.x + Angles.trnsx(ang, r2), e.y + Angles.trnsy(ang, r2));
        }
    }
}