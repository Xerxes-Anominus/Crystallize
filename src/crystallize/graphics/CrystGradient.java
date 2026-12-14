package crystallize.graphics;

import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import crystallize.util.CrystLog;
import mindustry.Vars;
import mindustry.entities.part.DrawPart;
import mindustry.entities.part.DrawPart.PartParams;
import mindustry.entities.part.RegionPart;

public class CrystGradient {
    public static final String ANY = "*";

    private static final String[] DEFAULT_COLORS = {"59169C", "AE16D2", "F12DDB", "AE16D2"};
    private static final int LUT_SIZE = 256;

    private static final Color tmp = new Color(), base = new Color();
    private static final float[] quad = new float[24];
    private static CrystGradient fallback;
    
    public String part = ANY;
    public String[] colors;
    public float speed = 0.2f;
    public float span = 1f;
    public float angle = 45f;
    public float offset = 0f;
    public float size = 0f;
    public boolean local = true;
    public boolean follow = false;
    public boolean enabled = true;
    
    private transient Color[] palette;
    private transient Texture lut;
    private transient float dx, dy, inv, shift, gshift, rx, ry;

    public CrystGradient() {}

    public static CrystGradient fallback() {
        if(fallback == null) fallback = new CrystGradient();

        return fallback;
    }
    
    public static CrystGradient find(Seq<CrystGradient> list, String key1, String key2, String key3) {
        if(list != null) {
            CrystGradient g = match(list, key1);
            if(g == null) g = match(list, key2);
            if(g == null) g = match(list, key3);
            if(g == null) g = match(list, ANY);
            if(g != null) return g;
        }

        return fallback();
    }
    
    public static CrystGradient resolve(boolean enabled, Seq<CrystGradient> list, String key1, String key2, String key3) {
        if(!enabled || Vars.headless) return null;
        CrystGradient g = find(list, key1, key2, key3);

        return g.enabled ? g : null;
    }
    
    public static CrystGradient explicit(Seq<CrystGradient> list, String key) {
        return list == null ? null : match(list, key);
    }

    private static CrystGradient match(Seq<CrystGradient> list, String key) {
        if(key == null) return null;

        for(int i = 0; i < list.size; i++) {
            CrystGradient g = list.get(i);
            if(g != null && key.equals(g.part)) return g;
        }

        return null;
    }
    
    public static String partKey(int index) {
        return "part" + index;
    }
    
    public static String partSuffixKey(DrawPart part, int index) {
        return part instanceof RegionPart rp && !rp.suffix.isEmpty() ? rp.suffix : partKey(index);
    }

    public static boolean canShade() {
        return CrystShaders.gradient != null;
    }

    public static PartParams copy(PartParams s) {
        PartParams p = new PartParams();
        p.warmup = s.warmup;
        p.reload = s.reload;
        p.smoothReload = s.smoothReload;
        p.heat = s.heat;
        p.recoil = s.recoil;
        p.life = s.life;
        p.charge = s.charge;
        p.x = s.x;
        p.y = s.y;
        p.rotation = s.rotation;
        p.sideOverride = s.sideOverride;
        p.sideMultiplier = s.sideMultiplier;

        return p;
    }

    private void prepare() {
        if(palette != null) return;
        Seq<Color> out = new Seq<>();

        if(colors != null) {
            for(String s : colors) {
                try {
                    out.add(Color.valueOf(s.trim()));

                } catch(Throwable t) {
                    CrystLog.warn("gradient '@': wrong color '@'", part, s);
                }
            }
        }

        if(out.isEmpty()) {
            for(String s : DEFAULT_COLORS) out.add(Color.valueOf(s));
        }

        palette = out.toArray(Color.class);
    }
    
    public Color at(float t, Color out) {
        prepare();
        int n = palette.length;

        if(n == 1) return out.set(palette[0]);
        t -= Mathf.floor(t);
        float p = t * n;
        int i = Math.min((int)p, n - 1);

        return out.set(palette[i]).lerp(palette[(i + 1) % n], p - i);
    }
    
    public Texture lut() {
        if(lut == null) {
            Pixmap pm = new Pixmap(LUT_SIZE, 1);

            for(int i = 0; i < LUT_SIZE; i++) {
                pm.set(i, 0, at((i + 0.5f) / LUT_SIZE, tmp));
            }

            lut = new Texture(pm);
            pm.dispose();
            lut.setFilter(Texture.TextureFilter.linear);
            lut.setWrap(Texture.TextureWrap.repeat, Texture.TextureWrap.clampToEdge);
        }

        return lut;
    }

    private void setup(float cx, float cy, float rotation, float defSize) {
        prepare();
        float sz = size > 0f ? size : Math.max(defSize, 1f);
        float a = angle + (follow ? rotation : 0f);
        dx = Mathf.cosDeg(a);
        dy = Mathf.sinDeg(a);
        inv = span / sz;
        double s = 0.5 * span - (Time.time * (double)speed / 60.0) + offset;
        shift = (float)(s - Math.floor(s));
        double g = s + (local ? 0.0 : (cx * (double)dx + cy * (double)dy) * inv);
        gshift = (float)(g - Math.floor(g));
        rx = local ? cx : 0f;
        ry = local ? cy : 0f;
    }

    /** Prepares {@link #colorAt} for one object: call it once, then sample as many points as needed. */
    public void begin(float cx, float cy, float rotation, float defSize) {
        setup(cx, cy, rotation, defSize);
    }

    /** Gradient colour at a world position, for the object given to the last {@link #begin} call. */
    public Color colorAt(float px, float py, Color out) {
        return at(((px - rx) * dx + (py - ry) * dy) * inv + shift, out);
    }
    
    public void draw(TextureRegion region, float x, float y, float rotation, float cx, float cy, float defSize) {
        if(region == null || !region.found()) return;
        setup(cx, cy, rotation, defSize);
        float w = region.width * region.scl() * Draw.xscl;
        float h = region.height * region.scl() * Draw.yscl;
        int n = Mathf.clamp(Mathf.ceil(Math.max(Math.abs(w), Math.abs(h)) / 4f), 1, 12);
        float cos = Mathf.cosDeg(rotation), sin = Mathf.sinDeg(rotation);
        float refX = local ? cx : 0f, refY = local ? cy : 0f;
        float mix = Draw.getMixColorPacked();
        base.abgr8888(Draw.getColorPacked());
        float u = region.u, v = region.v, u2 = region.u2, v2 = region.v2;

        for(int gi = 0; gi < n; gi++) {
            float fx0 = (float)gi / n, fx1 = (float)(gi + 1) / n;

            for(int gj = 0; gj < n; gj++) {
                float fy0 = (float)gj / n, fy1 = (float)(gj + 1) / n;
                int o = 0;

                for(int k = 0; k < 4; k++) {
                    float fx = (k == 0 || k == 1) ? fx0 : fx1;
                    float fy = (k == 0 || k == 3) ? fy0 : fy1;
                    float lx = (fx - 0.5f) * w, ly = (fy - 0.5f) * h;
                    float px = x + lx * cos - ly * sin;
                    float py = y + lx * sin + ly * cos;
                    float t = ((px - refX) * dx + (py - refY) * dy) * inv + shift;
                    quad[o++] = px;
                    quad[o++] = py;
                    quad[o++] = at(t, tmp).mul(base).toFloatBits();
                    quad[o++] = u + (u2 - u) * fx;
                    quad[o++] = v2 + (v - v2) * fy;
                    quad[o++] = mix;
                }

                Draw.vert(region.texture, quad, 0, 24);
            }
        }
    }
    
    public void applyState(CrystShaders.GradState st, float cx, float cy, float rotation, float defSize) {
        setup(cx, cy, rotation, defSize);
        st.lut = lut();
        st.on = true;
        st.cx = cx;
        st.cy = cy;
        st.dx = dx;
        st.dy = dy;
        st.inv = inv;
        st.shift = gshift;
    }
    
    public void shade(float z, float cx, float cy, float rotation, float defSize, Runnable body) {
        final float col = Draw.getColorPacked(), mix = Draw.getMixColorPacked();

        Draw.draw(z, () -> {
            Draw.flush();
            Draw.color(col);
            Draw.mixcol(mix);
            CrystShaders.GradState st = CrystShaders.grad;
            applyState(st, cx, cy, rotation, defSize);

            if(CrystShaders.cloakActive) {
                try {
                    body.run();
                } finally {
                    Draw.flush();
                    st.on = false;
                }
            } else {
                Draw.shader(CrystShaders.gradient);
                try {
                    body.run();
                } finally {
                    Draw.flush();
                    Draw.shader();
                    st.on = false;
                }
            }
        });
    }

    public void shadePart(DrawPart part, PartParams params, float z, float cx, float cy, float rotation, float defSize) {
        final PartParams p = copy(params);
        shade(z, cx, cy, rotation, defSize, () -> part.draw(p));
    }
}