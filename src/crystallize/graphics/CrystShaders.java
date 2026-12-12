package crystallize.graphics;

import arc.Core;
import arc.graphics.Camera;
import arc.graphics.Color;
import arc.graphics.Gl;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
import arc.graphics.gl.Shader;
import arc.math.Mathf;
import arc.util.Time;
import crystallize.util.CrystLog;
import crystallize.world.xeno.fluid.XenoFluidFloor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import mindustry.Vars;
import mindustry.graphics.CacheLayer;
import mindustry.graphics.Shaders;
import mindustry.world.Block;

public final class CrystShaders {
    public static HexShieldShader hexShield;
    public static CloakShader cloak;
    public static MoundShader mound;
    public static GradientShader gradient;
    public static XenoFluidShader xenoFluid;
    
    public static CacheLayer xenoFluidLayer;

    public static final SceneGrab sceneGrab = new SceneGrab();
    public static final GradState grad = new GradState();
    
    public static boolean cloakActive = false;

    private CrystShaders() {}

    public static void init() {
        if(Vars.headless) return;

        try {
            hexShield = new HexShieldShader();

        } catch(Throwable t) {
            CrystLog.err("Unable to scrape the hexshield shader, use the default drawing mode.", t);
            hexShield = null;
        }

        try {
            cloak = new CloakShader();
            mound = new MoundShader();

        } catch(Throwable t) {
            CrystLog.err("Unable to load unit shaders (cloak/mound), use default mode.", t);
            cloak = null;
            mound = null;
        }

        try {
            gradient = new GradientShader();

        } catch(Throwable t) {
            CrystLog.err("Unable to load the gradient shader; parts will be rendered without gradient colors.", t);
            gradient = null;
        }

        initFluidLayer();
    }
    
    private static void initFluidLayer() {
        try {
            xenoFluid = new XenoFluidShader();
            xenoFluidLayer = new CacheLayer.ShaderLayer(xenoFluid);
            
            CacheLayer.add(CacheLayer.all.length - 1, xenoFluidLayer);

            for(Block b : Vars.content.blocks()) {
                if(b instanceof XenoFluidFloor f) f.cacheLayer = xenoFluidLayer;
            }

        } catch(Throwable t) {
            CrystLog.err("Unable to load the xeno fluid shader; fluid floors are drawn as plain floors.", t);
            xenoFluid = null;
            xenoFluidLayer = null;
        }
    }
    
    public static class XenoFluidShader extends Shaders.SurfaceShader {
        public XenoFluidShader() {
            super(Vars.tree.get("shaders/xenofluid.vert").readString(), Vars.tree.get("shaders/xenofluid.frag").readString());
        }
    }
    
    public static class GradState {
        public boolean on = false;
        public Texture lut;
        public float cx, cy;
        public float dx = 1f, dy = 0f;
        public float inv = 0.1f, shift = 0f;

        void bindLut() {
            if(lut == null) return;
            lut.bind(2);
            Gl.activeTexture(Gl.texture0);
        }
    }

    public static class GradientShader extends Shader {
        public GradientShader() {
            super(Vars.tree.get("shaders/unitfx.vert"), Vars.tree.get("shaders/gradient.frag"));
        }

        @Override
        public void apply() {
            GradState g = grad;
            g.bindLut();
            setUniformi("u_lut", 2);
            setUniformf("u_center", g.cx, g.cy);
            setUniformf("u_gdir", g.dx, g.dy);
            setUniformf("u_ginv", g.inv);
            setUniformf("u_gshift", g.shift);
        }
    }
    
    public static class SceneGrab {
        private final IntBuffer vp = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asIntBuffer();

        private Texture tex;
        private int texW, texH;

        public float uMin, vMin, uMax, vMax;
        public float pxPerUnit = 1f;

        public int width() {
            return texW;
        }

        public int height() {
            return texH;
        }

        public void bind() {
            if(tex == null) return;
            tex.bind(1);
            Gl.activeTexture(Gl.texture0);
        }
        
        public boolean grab(float wx, float wy, float radius) {
            try {
                vp.clear();
                Gl.getIntegerv(Gl.viewport, vp);
                int vx = vp.get(0), vy = vp.get(1), vw = vp.get(2), vh = vp.get(3);

                if(vw <= 0 || vh <= 0) return false;
                Camera cam = Core.camera;
                float sx = (wx - cam.position.x) / cam.width + 0.5f;
                float sy = (wy - cam.position.y) / cam.height + 0.5f;
                float rx = radius / cam.width, ry = radius / cam.height;
                int x0 = Math.max(vx, vx + (int)Math.floor((sx - rx) * vw));
                int y0 = Math.max(vy, vy + (int)Math.floor((sy - ry) * vh));
                int x1 = Math.min(vx + vw, vx + (int)Math.ceil((sx + rx) * vw));
                int y1 = Math.min(vy + vh, vy + (int)Math.ceil((sy + ry) * vh));
                int w = x1 - x0, h = y1 - y0;

                if(w <= 1 || h <= 1) return false;
                ensureTexture(vx + vw, vy + vh);
                tex.bind(1);
                Gl.copyTexSubImage2D(Gl.texture2d, 0, x0, y0, x0, y0, w, h);
                Gl.activeTexture(Gl.texture0);
                uMin = (x0 + 1f) / texW;
                vMin = (y0 + 1f) / texH;
                uMax = (x1 - 1f) / texW;
                vMax = (y1 - 1f) / texH;
                pxPerUnit = vw / cam.width;

                return true;

            } catch(Throwable t) {
                CrystLog.err("Khong chup duoc anh nen cho hieu ung tang hinh.", t);
                return false;
            }
        }
        
        private void ensureTexture(int needW, int needH) {
            if(tex != null && texW == needW && texH == needH) return;
            if(tex != null) tex.dispose();

            tex = new Texture(2, 2);
            tex.bind(1);
            Gl.copyTexImage2D(Gl.texture2d, 0, Gl.rgb, 0, 0, needW, needH, 0);
            tex.setFilter(Texture.TextureFilter.linear);
            tex.setWrap(Texture.TextureWrap.clampToEdge);
            texW = needW;
            texH = needH;
        }
    }

    public static class CloakShader extends Shader {
        public float cx, cy;
        public float cloak = 1f;
        public float rim = 0f;
        public float distort = 1.2f;
        public float flash = 0.4f;
        public float radius = 8f;
        public boolean hasScene = false;

        public final Color color = new Color(0.45f, 0.9f, 1f, 1f);

        public CloakShader() {
            super(Vars.tree.get("shaders/unitfx.vert"), Vars.tree.get("shaders/cloak.frag"));
        }

        @Override
        public void apply() {
            SceneGrab g = sceneGrab;
            TextureRegion white = Core.atlas.white();
            float tw = white.texture.width, th = white.texture.height;
            setUniformi("u_scene", 1);
            setUniformf("u_time", Time.time / 60f);
            setUniformf("u_center", cx, cy);
            setUniformf("u_cloak", cloak);
            setUniformf("u_rim", rim);
            setUniformf("u_distort", distort);
            setUniformf("u_flash", flash);
            setUniformf("u_radius", radius);
            setUniformf("u_pxPerUnit", g.pxPerUnit);
            setUniformf("u_hasScene", hasScene ? 1f : 0f);
            setUniformf("u_sceneSize", Math.max(1, g.width()), Math.max(1, g.height()));
            setUniformf("u_uvMin", g.uMin, g.vMin);
            setUniformf("u_uvMax", g.uMax, g.vMax);
            setUniformf("u_texel", 1f / tw, 1f / th);
            setUniformf("u_color", color.r, color.g, color.b);

            GradState gs = grad;
            if(gs.on) gs.bindLut();
            setUniformi("u_lut", 2);
            setUniformf("u_gon", gs.on && gs.lut != null ? 1f : 0f);
            setUniformf("u_gdir", gs.dx, gs.dy);
            setUniformf("u_ginv", gs.inv);
            setUniformf("u_gshift", gs.shift);
        }
    }
    
    public static class MoundShader extends Shader {
        public float cx, cy;
        public float radius = 12f;
        public float power = 1f;
        public float speed = 0f;
        public float angle = 0f;

        public final Color color = new Color(0.4f, 0.33f, 0.25f, 1f);

        public MoundShader() {
            super(Vars.tree.get("shaders/unitfx.vert"), Vars.tree.get("shaders/mound.frag"));
        }

        @Override
        public void apply() {
            setUniformf("u_time", Time.time / 60f);
            setUniformf("u_center", cx, cy);
            setUniformf("u_radius", radius);
            setUniformf("u_power", power);
            setUniformf("u_speed", speed);
            setUniformf("u_angle", angle * Mathf.degRad);
            setUniformf("u_color", color.r, color.g, color.b);
        }
    }

    public static class HexShieldShader extends Shader {
        public float cx, cy;
        public float radius = 100f;
        public float sides = 6f;
        public float rotation = 0f;
        public float cell = 12f;
        public float hit = 0f;
        public float health = 1f;

        public final Color color = new Color(1f, 1f, 1f, 1f);
        
        public final float[] hits = new float[16];

        public HexShieldShader() {
            super(Vars.tree.get("shaders/hexshield.vert"), Vars.tree.get("shaders/hexshield.frag"));
        }

        @Override
        public void apply() {
            setUniformf("u_time", Time.time / 60f);
            setUniformf("u_center", cx, cy);
            setUniformf("u_radius", radius);
            setUniformf("u_sides", sides);
            setUniformf("u_rot", rotation * Mathf.degRad);
            setUniformf("u_cell", cell);
            setUniformf("u_hit", hit);
            setUniformf("u_health", health);
            setUniformf("u_color", color.r, color.g, color.b);
            setUniformf("u_h0", hits[0], hits[1], hits[2], hits[3]);
            setUniformf("u_h1", hits[4], hits[5], hits[6], hits[7]);
            setUniformf("u_h2", hits[8], hits[9], hits[10], hits[11]);
            setUniformf("u_h3", hits[12], hits[13], hits[14], hits[15]);
        }
    }
}