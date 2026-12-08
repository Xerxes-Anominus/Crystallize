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

/**
 * Hiệu ứng "gai pha lê trồi lên rồi vỡ" khi XenoBlock xuất hiện trên Virelith, dùng sprite
 * (assets/sprites/effects/xeno-shard-*.png, xeno-frag-*.png), nhìn từ trên xuống:
 * gai nằm toả ra từ tâm khối, mọc dày đặc phủ kín cả khối, rồi vỡ thành mảnh bay ra.
 */
public final class CrystSpawnFx {
    private static final Color CRACK = Color.valueOf("1d0733");
    private static final Rand rand = new Rand();
    private static final float[] R = new float[12];

    private static final String[] SHARD_NAMES = {"l1", "l2", "m1", "m2", "s1", "s2"};
    private static final String[] FRAG_NAMES = {"1", "2", "3"};
    private static TextureRegion[] shards, frags;

    private CrystSpawnFx() {}

    private static void load() {
        if(shards != null) return;
        shards = new TextureRegion[SHARD_NAMES.length];
        for(int i = 0; i < shards.length; i++) shards[i] = Core.atlas.find("crystallize-xeno-shard-" + SHARD_NAMES[i]);
        frags = new TextureRegion[FRAG_NAMES.length];
        for(int i = 0; i < frags.length; i++) frags[i] = Core.atlas.find("crystallize-xeno-frag-" + FRAG_NAMES[i]);
    }

    /**
     * @param duration thời gian hiệu ứng (tick)
     * @param revealAt mốc (0..1) gai vỡ, khối lộ ra
     */
    public static Effect create(int size, float duration, float revealAt, Color ringColor, Color sparkColor) {
        float reveal = Mathf.clamp(revealAt, 0.05f, 0.95f);
        float px = size * Vars.tilesize;
        Color bed = new Color(sparkColor).lerp(CRACK, 0.55f);
        Effect fx = new Effect(duration, px * 3f + 100f, e -> render(e, size, reveal, ringColor, sparkColor, bed));
        fx.layer(Layer.bullet - 1f);
        return fx;
    }

    private static void render(EffectContainer e, int size, float reveal, Color ring, Color spark, Color bed) {
        load();

        float t = e.fin();
        boolean rising = t < reveal;
        float rise = Mathf.clamp(t / reveal);
        float shat = rising ? 0f : (t - reveal) / (1f - reveal);

        float px = size * Vars.tilesize;
        float half = px / 2f;
        float crackFlash = Mathf.clamp((rise - 0.8f) / 0.2f);

        // Nền pha lê: bảo đảm khối luôn bị che kín dù gai có khe hở; mờ dần khi vỡ để lộ khối.
        float bedA = rising ? Mathf.clamp(rise * 2.5f) : 1f - Interp.pow2Out.apply(Mathf.clamp(shat * 2.5f));
        if(bedA > 0f) {
            Draw.z(Layer.bullet - 2f);
            Drawf.shadow(e.x, e.y, px * 0.9f, 0.5f * bedA);
            Draw.color(bed, bedA);
            Fill.square(e.x, e.y, half);
        }

        // Lưới ô nhỏ để gai phủ đều; mỗi ô có 1-2 gai lệch ngẫu nhiên.
        int n = size * 3;
        int perCell = size <= 3 ? 2 : 1;
        float cell = px / n;
        float x0 = e.x - half + cell / 2f;
        float yTop = e.y + half - cell / 2f;

        rand.setSeed(e.id * 9973L + 17L);

        for(int r = 0; r < n; r++) {
            for(int c = 0; c < n; c++) {
                for(int q = 0; q < perCell; q++) {
                    for(int j = 0; j < R.length; j++) R[j] = rand.nextFloat();

                    float bx = x0 + c * cell + (R[0] - 0.5f) * cell * 1.4f;
                    float by = yTop - r * cell + (R[1] - 0.5f) * cell * 1.4f;

                    float dx = bx - e.x, dy = by - e.y;
                    float dist = Mathf.dst(dx, dy);
                    float outward = dist > px * 0.08f ? Angles.angle(dx, dy) : R[7] * 360f;
                    float ang = outward + (R[4] - 0.5f) * 100f;

                    float edge = Mathf.clamp(dist / half);
                    float len = Vars.tilesize * (0.9f + R[3] * 0.9f) * (1f - 0.55f * edge);

                    // gai mọc từ tâm ra ngoài
                    float delay = Mathf.clamp(dist / (px * 0.7f)) * 0.25f + R[5] * 0.2f;
                    float riseDur = 0.45f + R[6] * 0.1f;

                    // thứ tự vẽ: hàng dưới đè lên hàng trên
                    float z = Layer.bullet - 1f + (r * perCell * n + c * perCell + q) * 0.0005f;

                    if(rising) {
                        float p = Mathf.clamp((rise - delay) / riseDur);
                        if(p <= 0f) continue;
                        drawShard(shards[(int)(R[2] * shards.length) % shards.length], bx, by, ang, len * Interp.pow3Out.apply(p), z, crackFlash * 0.6f, 1f);
                    } else {
                        // gai co nhanh lại trong lúc vỡ
                        float k = 1f - Interp.pow2In.apply(Mathf.clamp(shat * 1.8f));
                        if(k > 0f) {
                            drawShard(shards[(int)(R[2] * shards.length) % shards.length], bx, by, ang, len * k, z, 0f, Mathf.clamp(k * 1.5f));
                        }

                        // mảnh vỡ bay ra ngoài, xoay và mờ dần
                        if(q == 0 && (r + c) % 2 == 0) {
                            TextureRegion fr = frags[(int)(R[8] * frags.length) % frags.length];
                            if(fr.found()) {
                                float s = Interp.pow2Out.apply(shat);
                                float a = 1f - Interp.pow2In.apply(shat);
                                float dir = outward + (R[9] - 0.5f) * 80f;
                                float fd = (3f + R[10] * (5f + size * 2.4f)) * s;
                                float fx = bx + Angles.trnsx(ang, len * 0.5f) + Angles.trnsx(dir, fd);
                                float fy = by + Angles.trnsy(ang, len * 0.5f) + Angles.trnsy(dir, fd);
                                float fw = fr.width * Draw.scl * (0.8f + R[11] * 0.5f) * (1f - 0.5f * shat);
                                float fh = fr.height * Draw.scl * (0.8f + R[11] * 0.5f) * (1f - 0.5f * shat);

                                Draw.z(Layer.effect);
                                Draw.color(Color.white, a);
                                Draw.rect(fr, fx, fy, fw, fh, ang + R[11] * 360f * s);
                            }
                        }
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

        Draw.mixcol();
        Draw.reset();
    }

    /** Vẽ 1 gai: gốc tại (bx, by), mũi chỉ về hướng ang, chiều dài len, giữ tỉ lệ của sprite. */
    private static void drawShard(TextureRegion reg, float bx, float by, float ang, float len, float z, float flash, float alpha) {
        if(reg == null || !reg.found() || len <= 0.05f) return;
        float w = len * reg.width / reg.height;

        Draw.z(z);
        Draw.color(Color.white, alpha);
        if(flash > 0f) Draw.mixcol(Color.white, flash);
        // sprite hướng lên (mũi ở trên): xoay quanh gốc, ang - 90 để mũi chỉ về hướng ang
        Draw.rect(reg, bx, by + len / 2f, w, len, w / 2f, 0f, ang - 90f);
        if(flash > 0f) Draw.mixcol();
    }
}
