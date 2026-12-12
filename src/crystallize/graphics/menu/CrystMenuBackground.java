package crystallize.graphics.menu;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Interp;
import arc.math.Mathf;
import arc.scene.Element;
import arc.struct.Seq;
import arc.util.Time;
import crystallize.util.CrystLog;

public class CrystMenuBackground extends Element {
    public static final float RERENDER_SECONDS = 10f * 60f;

    private static final float CLOSE_SECONDS = 2.5f, OPEN_SECONDS = 2.5f;
    private static final int SEGMENTS = 64;
    private static final float CLEAR = Color.toFloatBits(0f, 0f, 0f, 0f);
    
    private static final float[] COS = new float[SEGMENTS + 1], SIN = new float[SEGMENTS + 1];

    static {
        for(int i = 0; i <= SEGMENTS; i++) {
            float angle = 360f * i / SEGMENTS;
            COS[i] = Mathf.cosDeg(angle);
            SIN[i] = Mathf.sinDeg(angle);
        }
    }

    private enum Phase { opening, idle, closing }

    private final Seq<MenuConfig> setups;

    private CrystMenuRenderer renderer;
    private Phase phase = Phase.opening;
    private float time;
    private long renderedAt;

    public CrystMenuBackground(Seq<MenuConfig> setups) {
        this.setups = setups;

        create();
    }
    
    private void create() {
        MenuConfig cfg = MenuConfig.pick(setups);
        renderedAt = Time.millis();
        time = 0f;

        if(!cfg.hasTerrain()) {
            MenuConfig.info("menu render: @ has no floor/wall, background not rendered.", cfg.name);
            renderer = null;
            phase = Phase.idle;
            return;
        }

        MenuConfig.info("menu render: @", cfg.name);
        renderer = new CrystMenuRenderer(cfg);
        phase = Phase.opening;
    }
    
    private void recreate() {
        try {
            create();

        } catch(Throwable t) {
            CrystLog.err("cannot re-render menu.", t);
            renderedAt = Time.millis();
            phase = Phase.idle;
        }
    }

    private boolean rerenderDue() {
        return Time.timeSinceMillis(renderedAt) >= RERENDER_SECONDS * 1000f;
    }

    @Override
    public void draw() {
        if(renderer == null) {
            if(rerenderDue()) recreate();
            return;
        }

        float dt = Math.min(Core.graphics.getDeltaTime(), 0.1f);
        float open = 1f;

        switch(phase) {
            case opening -> {
                time += dt;
                open = Interp.smooth.apply(Mathf.clamp(time / OPEN_SECONDS));
                if(time >= OPEN_SECONDS) phase = Phase.idle;
            }
            case idle -> {
                if(rerenderDue()) {
                    phase = Phase.closing;
                    time = 0f;
                }
            }
            case closing -> {
                time += dt;
                open = 1f - Interp.smooth.apply(Mathf.clamp(time / CLOSE_SECONDS));

                if(time >= CLOSE_SECONDS) {
                    renderer.dispose();
                    renderer = null;
                    recreate();
                    open = 0f;
                }
            }
        }

        if(renderer == null) return;
        renderer.render();

        if(open < 1f) drawIris(open);
    }
    
    private void drawIris(float open) {
        float w = Core.graphics.getWidth(), h = Core.graphics.getHeight();
        float cx = w / 2f, cy = h / 2f;
        float rmax = Mathf.dst(cx, cy);
        float soft = rmax * 0.35f;
        float hole = open * (rmax + soft);
        float rOut = hole, rIn = Math.max(0f, hole - soft), big = rmax * 3f;
        float black = Color.blackFloatBits;
        Draw.reset();

        for(int i = 0; i < SEGMENTS; i++) {
            float c0 = COS[i], s0 = SIN[i], c1 = COS[i + 1], s1 = SIN[i + 1];

            if(rOut > rIn) {
                Fill.quad(
                    cx + c0 * rIn, cy + s0 * rIn, CLEAR,
                    cx + c1 * rIn, cy + s1 * rIn, CLEAR,
                    cx + c1 * rOut, cy + s1 * rOut, black,
                    cx + c0 * rOut, cy + s0 * rOut, black);
            }

            Fill.quad(
                cx + c0 * rOut, cy + s0 * rOut, black,
                cx + c1 * rOut, cy + s1 * rOut, black,
                cx + c1 * big, cy + s1 * big, black,
                cx + c0 * big, cy + s0 * big, black);
        }
    }
}