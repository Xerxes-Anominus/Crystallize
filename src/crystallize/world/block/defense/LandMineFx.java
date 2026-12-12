package crystallize.world.block.defense;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Interp;
import arc.math.Mathf;
import arc.math.Rand;
import mindustry.entities.Effect;
import mindustry.entities.Effect.EffectContainer;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;

public final class LandMineFx {
    private static final Rand rand = new Rand();
    private static final Color c1 = new Color(), c2 = new Color();
    
    public static final Effect dirtBurst = new Effect(85f, 300f, e -> {
        dirtColors(e.color);
        float spread = Math.max(e.rotation, 16f);
        float scale = spread / 40f;
        rand.setSeed(e.id);

        Draw.color(c1);
        Draw.alpha(0.5f * e.fout(0.6f));
        Lines.stroke(2.5f * e.fout());
        Lines.circle(e.x, e.y, spread * 0.9f * e.finpow());

        float flash = e.fin(Interp.pow2Out);

        if(e.fin() < 0.18f) {
            float k = 1f - e.fin() / 0.18f;
            Draw.color(Pal.lightishOrange, Color.white, k);
            Draw.alpha(k);
            Fill.circle(e.x, e.y, spread * 0.3f * (1f - k * 0.5f));
        }

        Color dust = c2.set(c1).lerp(Color.lightGray, 0.35f);

        for(int i = 0; i < 12; i++) {
            float a = rand.random(360f), dd = rand.random(0.15f, 0.8f) * spread;
            float px = e.x + Mathf.cosDeg(a) * dd * flash;
            float py = e.y + Mathf.sinDeg(a) * dd * flash + e.fin() * rand.random(4f, 10f);
            float rad = rand.random(4f, 8f) * (0.6f + e.fin() * 1.2f) * Math.max(scale, 0.6f);
            Draw.color(dust);
            Draw.alpha(0.4f * e.fout(0.85f) * Mathf.clamp(e.fin() / 0.05f));
            Fill.circle(px, py, rad);
        }

        dirtColors(e.color);
        
        for(int i = 0; i < 16; i++) {
            chunk(e, rand.random(360f), rand.random(0.05f, 0.35f) * spread, rand.random(30f, 70f) * Math.max(scale, 0.6f),
                rand.random(0.45f, 0.75f), rand.random(1.2f, 2.8f), 0f, false, 0.2f);
        }

        for(int i = 0; i < 18; i++) {
            chunk(e, rand.random(360f), rand.random(0.3f, 1f) * spread, rand.random(10f, 38f) * Math.max(scale, 0.6f),
                rand.random(0.35f, 0.7f), rand.random(1.3f, 3.2f), rand.random(-1f, 1f) * 90f, rand.chance(0.55f), 0.25f);
        }
    }).layer(Layer.effect + 0.01f);
    
    public static final Effect crater = new Effect(900f, 120f, e -> {
        dirtColors(e.color);
        float spread = Math.max(e.rotation, 16f);
        rand.setSeed(e.id);
        float fade = Mathf.clamp(e.fout() / 0.35f);
        float grow = Mathf.clamp(e.fin() / 0.03f);

        Draw.color(Pal.darkestGray);

        for(int i = 0; i < 7; i++) {
            float a = rand.random(360f), dd = rand.random(0.15f) * spread;
            Draw.alpha(0.22f * fade);
            Fill.circle(e.x + Mathf.cosDeg(a) * dd, e.y + Mathf.sinDeg(a) * dd,
                rand.random(0.14f, 0.26f) * spread * grow);
        }

        Draw.alpha(0.35f * fade);
        Fill.circle(e.x, e.y, spread * 0.12f * grow);

        for(int i = 0; i < 14; i++) {
            float a = rand.random(360f), dd = rand.random(0.1f, 0.35f) * spread;
            Draw.color(rand.chance(0.5f) ? c1 : c2);
            Draw.alpha(0.8f * fade);
            Fill.circle(e.x + Mathf.cosDeg(a) * dd, e.y + Mathf.sinDeg(a) * dd, rand.random(0.8f, 1.8f));
        }
    }).layer(Layer.scorch);

    private LandMineFx() {}
    
    private static void dirtColors(Color base) {
        c1.set(base).lerp(Color.gray, 0.25f).mul(0.85f).a(1f);
        c2.set(c1).lerp(Pal.darkerGray, 0.5f).mul(0.9f).a(1f);
    }
    
    private static void chunk(EffectContainer e, float ang, float dist, float height, float flight,
                              float size, float spin, boolean rock, float shadowAlpha) {
        float t = Mathf.clamp(e.time / (e.lifetime * flight));
        float d = Interp.pow2Out.apply(t) * dist;
        float gx = e.x + Mathf.cosDeg(ang) * d;
        float gy = e.y + Mathf.sinDeg(ang) * d;
        float h = 4f * t * (1f - t) * height;
        float alpha = t < 1f ? 1f : Mathf.clamp(e.fout() / 0.35f);

        if(alpha <= 0f) return;

        if(h > 0.5f) {
            Draw.color(Pal.shadow);
            Draw.alpha(shadowAlpha * alpha * (1f - Mathf.clamp(h / (height + 1f)) * 0.6f));
            Fill.circle(gx, gy, size * 0.9f);
        }

        Draw.color(rock ? c2 : c1);
        Draw.alpha(alpha);

        if(rock) Fill.poly(gx, gy + h, 5, size, spin * t * 6f + ang);
        else Fill.circle(gx, gy + h, size);
    }
}