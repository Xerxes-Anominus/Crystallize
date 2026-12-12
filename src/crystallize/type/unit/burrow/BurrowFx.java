package crystallize.type.unit.burrow;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Interp;
import arc.math.Mathf;
import arc.math.Rand;
import arc.util.Tmp;
import mindustry.entities.Effect;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;

final class BurrowFx {
    private static final Rand rand = new Rand();

    private BurrowFx() {}
    
    static final Effect dust = new Effect(40f, 120f, e -> {
        float k = scaleOf(e.data);
        Draw.color(e.color, Color.lightGray, 0.25f);
        Draw.alpha(0.85f * e.fout());
        Angles.randLenVectors(e.id, 5, (2f + e.finpow() * 16f) * k, e.rotation, 38f, (x, y) ->
            Fill.circle(e.x + x, e.y + y, (0.8f + e.fout() * 2.4f) * k));
    });
    
    static final Effect trail = new Effect(80f, 120f, e -> {
        float k = scaleOf(e.data);
        float len = (e.data instanceof Float f ? f : 8f) * (0.35f + e.fin() * 0.25f);
        Draw.color(e.color, Color.black, 0.5f);
        Draw.alpha(0.6f * e.fout(Interp.pow2Out));
        Lines.stroke(1.3f * k);
        Lines.lineAngle(e.x, e.y, e.rotation + 150f, len);
        Lines.lineAngle(e.x, e.y, e.rotation - 150f, len);
        Lines.stroke(0.9f * k);
        Lines.lineAngle(e.x, e.y, e.rotation + 180f, len * 1.4f);
    }).layer(Layer.debris);
    
    static final Effect burst = new Effect(45f, 400f, e -> {
        float k = scaleOf(e.data);
        Draw.color(e.color, Color.white, e.fout() * 0.3f);
        Lines.stroke((e.fout() * 3f + 0.2f) * k);
        Lines.circle(e.x, e.y, e.rotation * Interp.pow3Out.apply(e.fin()));
        Draw.color(e.color);
        Angles.randLenVectors(e.id, 14, e.rotation * 0.9f * e.finpow(), (x, y) ->
            Fill.square(e.x + x, e.y + y, (1f + e.fout() * 3f) * k, e.finpow() * 180f));
    });
    
    static final Effect debris = new Effect(62f, 500f, e -> {
        float size = e.data instanceof Float f ? f : 8f;
        float force = Math.max(0.2f, e.rotation);
        Rand r = rand;
        r.setSeed(e.id);
        int n = 10 + (int)Math.min(16f, size / 2f);
        float t = e.fin();
        float ease = 1f - (1f - t) * (1f - t);
        float fade = Mathf.clamp((1f - t) / 0.2f);
        float k = scaleOf(e.data);

        for(int i = 0; i < n; i++) {
            float ang = r.random(360f);
            float dist = size * r.random(0.6f, 2.0f) * force;
            float peak = size * r.random(0.9f, 2.6f) * force;
            float sz = (0.9f + r.random(2.2f)) * k;
            float shade = r.random(0.55f, 1.15f);
            float rot = r.random(360f) + t * r.random(-720f, 720f);
            float px = e.x + Mathf.cosDeg(ang) * dist * ease;
            float py = e.y + Mathf.sinDeg(ang) * dist * ease * 0.8f;
            float z = 4f * peak * t * (1f - t);
            Draw.color(Pal.shadow);
            Draw.alpha(0.3f * fade * Mathf.clamp(1f - z / (peak + 1f) * 0.6f));
            Fill.circle(px, py, sz * 0.9f);
            Draw.color(Tmp.c2.set(e.color).mul(shade));
            Draw.alpha(fade);
            Fill.square(px, py + z, sz, rot);
        }
    });
    
    static final Effect fall = new Effect(28f, 300f, e -> {
        float size = 8f, h = 10f;
        if(e.data instanceof float[] d) {
            size = d[0];
            h = d[1];
        }

        float k = scale(size);
        Rand r = rand;
        r.setSeed(e.id);
        float t = e.fin();

        for(int i = 0; i < 3; i++) {
            float ox = r.range(size * 0.5f), oy = r.range(size * 0.3f);
            float start = h * r.random(0.7f, 1f);
            float y = e.y + oy + start * (1f - t * t);
            Draw.color(Pal.shadow);
            Draw.alpha(0.25f * Mathf.clamp(t * 3f) * e.fout());
            Fill.circle(e.x + ox, e.y + oy, 1.1f * k);
            Draw.color(Tmp.c2.set(e.color).mul(0.8f));
            Draw.alpha(Mathf.clamp((1f - t) * 4f));
            Fill.square(e.x + ox, y, (0.9f + r.random(1.4f)) * k, r.random(360f));
        }
    });
    
    static final Effect crater = new Effect(420f, 400f, e -> {
        float size = e.data instanceof Float f ? f : 8f;
        float power = Math.max(0.3f, e.rotation);
        float grow = Interp.pow2Out.apply(Mathf.clamp(e.time / 10f));
        float base = size * 0.9f * power * (0.35f + 0.65f * grow);
        float a = Mathf.clamp(e.fout() * 3f);
        Rand r = rand;
        r.setSeed(e.id);
        int n = 12;
        float[] rad = new float[n];
        for(int i = 0; i < n; i++) rad[i] = base * r.random(0.82f, 1.15f);

        Draw.color(Tmp.c2.set(e.color).lerp(Color.white, 0.12f));
        Draw.alpha(0.45f * a);
        fillBlob(e.x, e.y, rad, 1.42f, 0f);
        Draw.color(Tmp.c2.set(e.color).mul(0.7f));
        Draw.alpha(0.55f * a);
        fillBlob(e.x, e.y, rad, 1.22f, 0f);

        float[] shade = {0.38f, 0.24f, 0.14f, 0.07f};
        float[] scl = {1.0f, 0.82f, 0.6f, 0.36f};

        for(int i = 0; i < shade.length; i++) {
            Draw.color(Tmp.c2.set(e.color).mul(shade[i]));
            Draw.alpha(0.9f * a);
            fillBlob(e.x, e.y, rad, scl[i], -base * 0.05f * i);
        }

        Draw.color(Tmp.c2.set(e.color).mul(0.2f));
        Lines.stroke(Math.max(0.8f, scale(size) * 1.1f));

        for(int i = 0; i < 9; i++) {
            float ang = r.random(360f);
            float len = base * r.random(1.4f, 2.4f) * grow;
            Draw.alpha(0.55f * a);
            Lines.lineAngle(e.x + Mathf.cosDeg(ang) * base * 1.1f, e.y + Mathf.sinDeg(ang) * base * 0.95f, ang, len - base * 1.1f);
        }
    }).layer(Layer.debris);
    
    static final Effect furrow = new Effect(340f, 200f, e -> {
        float size = e.data instanceof Float f ? f : 8f;
        float k = scale(size);
        float ang = e.rotation;
        float grow = Interp.pow2Out.apply(Mathf.clamp(e.time / 8f));
        float a = Mathf.clamp(e.fout() * 2.5f) * Mathf.clamp(e.time / 4f);
        float ca = Mathf.cosDeg(ang), sa = Mathf.sinDeg(ang);
        Rand r = rand;
        r.setSeed(e.id);
        int n = 10;
        float[] rf = new float[n];
        for(int i = 0; i < n; i++) rf[i] = r.random(0.85f, 1.12f);

        float la = size * 0.55f * (0.5f + 0.5f * grow);
        float lb = size * 0.42f * (0.5f + 0.5f * grow);
        Draw.color(Tmp.c2.set(e.color).lerp(Color.white, 0.1f));
        Draw.alpha(0.38f * a);
        fillDent(e.x, e.y, ca, sa, la * 1.35f, lb * 1.45f, rf);
        Draw.color(Tmp.c2.set(e.color).mul(0.7f));
        Draw.alpha(0.5f * a);
        fillDent(e.x, e.y, ca, sa, la * 1.15f, lb * 1.2f, rf);

        float[] shade = {0.45f, 0.3f, 0.2f};
        float[] scl = {1.0f, 0.74f, 0.46f};

        for(int i = 0; i < shade.length; i++) {
            Draw.color(Tmp.c2.set(e.color).mul(shade[i]));
            Draw.alpha(0.8f * a);
            fillDent(e.x, e.y - size * 0.03f * i, ca, sa, la * scl[i], lb * scl[i], rf);
        }

        Draw.color(Tmp.c2.set(e.color).mul(0.18f));
        Lines.stroke(Math.max(0.7f, k * 0.9f));
        int cracks = 5;

        for(int i = 0; i < cracks; i++) {
            float side = (i % 2 == 0 ? 1f : -1f);
            float base = ang + side * r.random(55f, 125f) + r.range(10f);
            if(i == cracks - 1) base = ang + (r.chance(0.5) ? 180f : 0f) + r.range(12f);
            float sx = e.x + Mathf.cosDeg(base) * lb * 0.8f, sy = e.y + Mathf.sinDeg(base) * lb * 0.8f;
            float len1 = size * r.random(0.35f, 0.7f) * grow;
            float kink = base + r.range(35f);
            float len2 = size * r.random(0.2f, 0.5f) * grow;
            float mx = sx + Mathf.cosDeg(base) * len1, my = sy + Mathf.sinDeg(base) * len1;
            Draw.alpha(0.6f * a);
            Lines.line(sx, sy, mx, my);
            Draw.alpha(0.45f * a);
            Lines.lineAngle(mx, my, kink, len2);
        }
    }).layer(Layer.debris);
    
    static final Effect impact = new Effect(42f, 500f, e -> {
        float size = e.data instanceof Float f ? f : 8f;
        float force = Math.max(0.3f, e.rotation);
        float k = scale(size);
        Draw.color(e.color, Color.white, 0.35f * e.fout());
        Lines.stroke(Mathf.lerp(3.4f, 0.3f, e.fin()) * k);
        Lines.circle(e.x, e.y, size * (0.5f + 2.8f * force * Interp.pow3Out.apply(e.fin())));
        Draw.color(e.color, Color.lightGray, 0.3f);
        Draw.alpha(0.7f * e.fout());
        Angles.randLenVectors(e.id, 14, size * (0.5f + 2.2f * force) * e.finpow(), (x, y) ->
            Fill.circle(e.x + x, e.y + y * 0.85f, (1.2f + e.fout() * 3.2f) * k));
    });
    
    static final Effect column = new Effect(48f, 500f, e -> {
        float size = e.data instanceof Float f ? f : 8f;
        float force = Math.max(0.3f, e.rotation);
        float k = scale(size);
        Draw.color(e.color, Color.lightGray, 0.35f);
        Draw.alpha(0.75f * e.fout());
        Angles.randLenVectors(e.id, 12, size * 2.6f * force * e.finpow(), 90f, 24f, (x, y) ->
            Fill.circle(e.x + x * 0.6f, e.y + y, (1.6f + e.fout() * 3.6f) * k));
    });
    
    private static float scaleOf(Object data) {
        return scale(data instanceof Float f ? f : 8f);
    }

    private static float scale(float size) {
        return Mathf.clamp(size / 12f, 0.4f, 4f);
    }
    
    private static void fillBlob(float x, float y, float[] rad, float scale, float yOff) {
        int n = rad.length;

        for(int i = 0; i < n; i++) {
            float a0 = i * 360f / n, a1 = (i + 1) * 360f / n;
            float r0 = rad[i] * scale, r1 = rad[(i + 1) % n] * scale;
            Fill.tri(x, y + yOff,
                x + Mathf.cosDeg(a0) * r0, y + yOff + Mathf.sinDeg(a0) * r0 * 0.9f,
                x + Mathf.cosDeg(a1) * r1, y + yOff + Mathf.sinDeg(a1) * r1 * 0.9f);
        }
    }
    
    private static void fillDent(float x, float y, float ca, float sa, float ra, float rb, float[] rf) {
        int n = rf.length;

        for(int i = 0; i < n; i++) {
            float t0 = i * Mathf.PI2 / n, t1 = (i + 1) * Mathf.PI2 / n;
            float f0 = rf[i], f1 = rf[(i + 1) % n];
            float x0 = Mathf.cos(t0) * ra * f0, y0 = Mathf.sin(t0) * rb * f0;
            float x1 = Mathf.cos(t1) * ra * f1, y1 = Mathf.sin(t1) * rb * f1;
            Fill.tri(x, y,
                x + x0 * ca - y0 * sa, y + x0 * sa + y0 * ca,
                x + x1 * ca - y1 * sa, y + x1 * sa + y1 * ca);
        }
    }
}