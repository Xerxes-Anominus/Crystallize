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
import mindustry.Vars;
import mindustry.entities.Effect;
import mindustry.entities.Effect.EffectContainer;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
public final class CrystSpawnFx {
    private static final String PREFIX = "crystallize-";
    private static final Color CRACK = Color.valueOf("1d0733");
    private static final Rand rand = new Rand();
    private static final float[] FR = new float[15];
    private static final float[] SHARD_OFF = {1.5f, 1.75f, 2.5f};
    private static TextureRegion[][] shards;                        
    private static TextureRegion[] frags;
    private CrystSpawnFx() {}
    private static TextureRegion find(String n) {
        if(Core.atlas.has(PREFIX + n)) return Core.atlas.find(PREFIX + n);
        return Core.atlas.has(n) ? Core.atlas.find(n) : null;
    }
    private static boolean ensure() {
        if(shards != null) return true;
        String[] tiers = {"s", "m", "l"};
        TextureRegion[][] s = new TextureRegion[3][2];
        for(int i = 0; i < 3; i++) {
            for(int j = 0; j < 2; j++) {
                s[i][j] = find("xeno-shard-" + tiers[i] + (j + 1));
                if(s[i][j] == null) return false;
            }
        }
        TextureRegion[] f = new TextureRegion[3];
        for(int i = 0; i < 3; i++) {
            f[i] = find("xeno-frag-" + (i + 1));
            if(f[i] == null) return false;
        }
        shards = s;
        frags = f;
        return true;
    }
    private static float w(TextureRegion r) { return r.width * r.scl() * Draw.xscl; }
    private static float h(TextureRegion r) { return r.height * r.scl() * Draw.yscl; }
    public static Effect create(int size, float duration, float revealAt, Color ringColor, Color sparkColor) {
        float reveal = Mathf.clamp(revealAt, 0.05f, 0.95f);
        float px = size * Vars.tilesize;
        Effect fx = new Effect(duration, px * 3f + 100f, e -> render(e, size, reveal, ringColor, sparkColor));
        fx.layer(Layer.bullet - 1f);
        return fx;
    }
    private static void render(EffectContainer e, int size, float reveal, Color ring, Color spark) {
        if(!ensure()) return;
        float t = e.fin();
        boolean rising = t < reveal;
        float rise = Mathf.clamp(t / reveal);
        float shat = rising ? 0f : (t - reveal) / (1f - reveal);
        float px = size * Vars.tilesize;
        float count = 4f + size * size * 1.8f;
        int n = Math.max(2, Mathf.ceil(Mathf.sqrt(count)));
        float fill = Math.min(1f, count / (n * n));
        float cell = px * 0.9f / n;
        float x0 = e.x - px * 0.45f + cell / 2f;
        float yTop = e.y + px * 0.45f - cell / 2f;
        rand.setSeed(e.id * 9973L + 17L);
        float ga = rising ? Mathf.clamp(rise * 3f) : 1f - Interp.pow2In.apply(shat);
        Draw.z(Layer.bullet - 2f);
        Drawf.shadow(e.x, e.y, px * 0.8f, 0.55f * ga);
        for(int row = 0; row < n; row++) {
            for(int col = 0; col < n; col++) {
                float rJx = rand.nextFloat(), rJy = rand.nextFloat(), rTier = rand.nextFloat(), rVar = rand.nextFloat();
                float rH = rand.nextFloat(), rTilt = rand.nextFloat(), rDelay = rand.nextFloat(), rSkip = rand.nextFloat();
                float c0 = rand.nextFloat(), c1 = rand.nextFloat(), c2 = rand.nextFloat();
                float rW = rand.nextFloat(), rSpeed = rand.nextFloat(), rSway = rand.nextFloat(), rScatter = rand.nextFloat();
                for(int i = 0; i < FR.length; i++) FR[i] = rand.nextFloat();
                if(rSkip > fill) continue;
                float scatter = rScatter < 0.2f ? 1.35f : 0.75f;
                float bx = x0 + col * cell + (rJx - 0.5f) * cell * 2f * scatter;
                float by = yTop - row * cell + (rJy - 0.5f) * cell * 2f * scatter;
                int tier;
                if(size <= 1) tier = rTier < 0.65f ? 0 : 1;
                else if(size == 2) tier = rTier < 0.3f ? 0 : rTier < 0.8f ? 1 : 2;
                else tier = rTier < 0.15f ? 0 : rTier < 0.55f ? 1 : 2;
                TextureRegion r = shards[tier][rVar < 0.5f ? 0 : 1];
                float rw = w(r), rh = h(r);
                float hs = 0.55f + rH * 0.75f;
                float outward = Mathf.clamp((bx - e.x) / (px * 0.5f), -1f, 1f);
                float baseTilt = -outward * 18f + (rTilt - 0.5f) * 34f;
                float tilt = baseTilt;
                float wScale = 0.75f + rW * 0.6f;
                float delay = rDelay * 0.4f;
                float riseDur = 0.5f + rSpeed * 0.15f;
                float zz = Layer.bullet - 1f + row * 0.001f;
                if(rising) {
                    float p = Mathf.clamp((rise - delay) / riseDur);
                    if(p <= 0f) continue;
                    float k = Interp.pow3Out.apply(p);
                    float crack = Mathf.clamp((rise - 0.8f) / 0.2f);
                    Draw.z(Layer.bullet - 2f);
                    Draw.color(CRACK, 0.85f * Mathf.clamp(p * 2f));
                    Lines.stroke(0.7f);
                    float cl = rw * 0.6f * k;
                    Lines.lineAngle(bx, by, c0 * 360f, cl);
                    Lines.lineAngle(bx, by, c1 * 360f, cl * 0.8f);
                    Lines.lineAngle(bx, by, c2 * 360f, cl * 0.9f);
                    tilt = baseTilt + (1f - k) * (rSway - 0.5f) * 40f;
                    float sw = rw * wScale * (0.55f + 0.45f * k);
                    float sh = rh * hs * k;
                    float off = SHARD_OFF[tier] * (sh / rh);
                    float shake = crack > 0f ? Mathf.range(0.5f) * crack : 0f;
                    Draw.z(zz);
                    Draw.color();
                    if(crack > 0f) Draw.mixcol(Color.white, crack * 0.7f);
                    Draw.rect(r, bx + shake, by - off + sh / 2f, sw, sh, sw / 2f, off, tilt);
                    Draw.mixcol();
                } else {
                    Draw.z(Layer.effect);
                    float s = Interp.pow2Out.apply(shat);
                    float a = 1f - Interp.pow2In.apply(shat);
                    float full = rh * hs;
                    float away = Mathf.angle(bx - e.x, by - e.y);
                    Draw.color(Color.white, a);
                    for(int f = 0; f < 3; f++) {
                        int o = f * 5;
                        float len = full * (0.25f + FR[o + 3] * 0.6f);
                        float ox = bx + Angles.trnsx(90f + tilt, len);
                        float oy = by + Angles.trnsy(90f + tilt, len);
                        float dir = away + (FR[o] - 0.5f) * 110f;
                        float dist = (3f + FR[o + 1] * (5f + size * 2.2f)) * s;
                        float fx = ox + Angles.trnsx(dir, dist);
                        float fy = oy + Angles.trnsy(dir, dist) + 4f * s - 7f * s * s;
                        TextureRegion fr = frags[Math.min(2, (int)(FR[o + 4] * 3f))];
                        float fs = Math.min(2.2f, (0.9f + FR[o + 1] * 0.5f) * (1f + (size - 1) * 0.15f));
                        Draw.rect(fr, fx, fy, w(fr) * fs, h(fr) * fs, FR[o + 2] * 360f * s);
                    }
                }
            }
        }
        if(!rising) {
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
        Draw.reset();
    }
}
