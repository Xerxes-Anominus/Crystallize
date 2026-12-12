package crystallize.graphics;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Interp;
import arc.math.Mathf;
import arc.math.Rand;
import arc.scene.Element;
import arc.scene.event.Touchable;
import arc.struct.IntFloatMap;
import arc.util.Time;
import crystallize.type.status.InfectEffect;
import crystallize.world.xeno.fluid.XenoFluid;
import crystallize.world.xeno.fluid.XenoFluidSystem;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.BlockUnitc;
import mindustry.gen.Building;
import mindustry.gen.Player;
import mindustry.gen.Unit;

public final class InfectOverlay {
    private static final Color PINK = Color.valueOf("ff2e9f"), PINK_DEEP = Color.valueOf("b0106e");
    private static final Color LIGHT = Color.valueOf("ffa6e8"), DARK = Color.valueOf("c0188f");
    private static final int SPIKES = 64, BANDS = 12;
    
    private static final IntFloatMap infectTotal = new IntFloatMap();
    private static final Rand rand = new Rand();
    
    private static long burnKey = -1;
    private static float burnBase;
    private static float shown;

    private InfectOverlay() {}

    public static void init() {
        if(Vars.headless) return;

        Events.on(ClientLoadEvent.class, e -> install());
        Events.on(WorldLoadEvent.class, e -> reset());
    }

    private static void reset() {
        infectTotal.clear();
        burnKey = -1;
        shown = 0f;
    }

    private static void install() {
        if(Vars.ui == null || Vars.ui.hudGroup == null) return;

        Element overlay = new Element() {
            @Override
            public void act(float delta) {
                super.act(delta);
                step(Core.graphics.getDeltaTime() * 60f);
            }

            @Override
            public void draw() {
                render();
            }
        };

        overlay.setFillParent(true);
        overlay.touchable = Touchable.disabled;
        
        Vars.ui.hudGroup.addChildAt(0, overlay);
    }

    private static void step(float dt) {
        float target = Vars.state != null && Vars.state.isGame() ? target() : 0f;

        if(target > shown) shown += (target - shown) * (1f - (float) Math.pow(0.9f, dt)) + 0.0006f * dt;
        else shown = Math.max(0f, shown - 0.02f * dt);

        shown = Mathf.clamp(shown);
    }
    
    private static float target() {
        Player p = Vars.player;
        Unit u = p == null ? null : p.unit();

        if(u == null || !u.isValid()) {
            infectTotal.clear();
            burnKey = -1;
            return 0f;
        }

        Building b = u instanceof BlockUnitc bu ? bu.tile() : null;
        float burn = b != null ? burning(b) : burning(u);

        return Math.max(burn, b != null ? 0f : infection(u));
    }

    private static float infection(Unit u) {
        InfectEffect fx = InfectEffect.of(u);

        if(fx == null) {
            infectTotal.remove(u.id, 0f);
            return 0f;
        }

        float time = u.getDuration(fx);
        float total = Math.max(infectTotal.get(u.id, 0f), time);
        infectTotal.put(u.id, total);

        return total <= 0f ? 0f : Mathf.clamp(1f - time / total);
    }

    private static float burning(Unit u) {
        XenoFluid f = XenoFluidSystem.under(u);

        if(f == null || f.crystal == null) {
            burnKey = -1;
            return 0f;
        }

        return burnShare(u.id, u.health);
    }

    private static float burning(Building b) {
        Team wave = Vars.state.rules.waveTeam;

        if(b.team == wave || XenoFluidSystem.source(b, wave) == null) {
            burnKey = -1;
            return 0f;
        }

        return burnShare(-2L - b.pos(), b.health);
    }
    
    private static float burnShare(long key, float health) {
        if(burnKey != key) {
            burnKey = key;
            burnBase = health;
        }

        burnBase = Math.max(burnBase, health);

        return burnBase <= 0f ? 0f : Mathf.clamp(1f - health / burnBase);
    }

    private static void render() {
        if(shown <= 0.003f || Vars.state == null || !Vars.state.isGame()) return;

        float w = Core.graphics.getWidth(), h = Core.graphics.getHeight();
        float s = shown;
        float pulse = 0.88f + 0.12f * Mathf.sin(Time.time / (22f - 12f * s));
        
        Draw.color(PINK, s * 0.34f * pulse);
        Fill.crect(0f, 0f, w, h);
        
        float depth = Math.min(w, h) * (0.12f + 0.3f * s);
        float band = depth / BANDS;

        for(int i = 0; i < BANDS; i++) {
            float t = i / (float) BANDS;
            float a = (1f - t) * (1f - t) * s * 0.6f * pulse;
            float in = i * band;

            Draw.color(PINK_DEEP, a);
            Fill.crect(0f, h - in - band, w, band);
            Fill.crect(0f, in, w, band);
            Fill.crect(in, in + band, band, h - 2f * (in + band));
            Fill.crect(w - in - band, in + band, band, h - 2f * (in + band));
        }

        spikes(w, h, s);
        Draw.reset();
    }
    
    private static void spikes(float w, float h, float s) {
        float perimeter = 2f * (w + h);
        float unit = Math.min(w, h);
        rand.setSeed(31337L);

        for(int i = 0; i < SPIKES; i++) {
            float pos = (i + rand.nextFloat() * 0.9f) / SPIKES * perimeter;
            float delay = rand.nextFloat() * 0.75f;
            float length = unit * (0.07f + rand.nextFloat() * 0.2f);
            float width = length * (0.2f + rand.nextFloat() * 0.12f);
            float skew = (rand.nextFloat() - 0.5f) * 55f;
            float k = Mathf.clamp((s - delay) / 0.3f);

            if(k <= 0f) continue;
            float grow = Interp.pow3Out.apply(k) * (0.55f + 0.45f * s);

            float x, y, angle;
            
            if(pos < w) {
                x = pos;
                y = 0f;
                angle = 90f;

            } else if(pos < w + h) {
                x = w;
                y = pos - w;
                angle = 180f;

            } else if(pos < 2f * w + h) {
                x = w - (pos - w - h);
                y = h;
                angle = 270f;

            } else {
                x = 0f;
                y = h - (pos - 2f * w - h);
                angle = 0f;
            }

            CrystSpawnFx.crystal(x, y, angle + skew, length * grow, width * (0.6f + 0.4f * grow), LIGHT, DARK, 1f, 0f);
        }
    }
}