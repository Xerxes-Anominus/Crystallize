package crystallize.type.unit;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import crystallize.CrystSounds;
import crystallize.graphics.CrystGradient;
import crystallize.graphics.CrystShaders;
import mindustry.Vars;
import mindustry.content.StatusEffects;
import mindustry.content.Weathers;
import mindustry.entities.part.DrawPart;
import mindustry.entities.part.RegionPart;
import mindustry.entities.units.WeaponMount;
import mindustry.game.Team;
import mindustry.gen.Crawlc;
import mindustry.gen.Legsc;
import mindustry.gen.Mechc;
import mindustry.gen.Tankc;
import mindustry.gen.UnderwaterMovec;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.type.Weather;

import java.util.WeakHashMap;

public class XenoUnitType extends UnitType {
    public XenoUnitType(String name) {
        super(name);
        useUnitCap = false;
        lightColor = Color.valueOf("ae16d2");
        deathSound = CrystSounds.xenoBreak();
    }

    public Weather weather = Weathers.fog;
    public StatusEffect revealedEffect = StatusEffects.none;
    
    public boolean cloakEffect = true;
    public float cloakAlphaAlly = 0.2f;
    public float cloakAlphaEnemy = 0f;
    public float cloakFadeTime = 30f;
    public float cloakDistortion = 1.2f;
    public float cloakHitFlash = 0.4f;
    public Color cloakColor = new Color(0.45f, 0.9f, 1f, 1f);
    
    public Seq<CrystGradient> gradients = new Seq<>();
    public boolean gradientEnabled = true;
    
    private final WeakHashMap<Unit, float[]> cloakState = new WeakHashMap<>();

    @Override
    public void init() {
        super.init();
        if(Vars.headless) return;
        
        for(int i = 0; i < parts.size; i++) {
            DrawPart p = parts.get(i);
            if(!(p instanceof TintedPart)) parts.set(i, new TintedPart(this, p, i));
        }
    }

    public CrystGradient gradientFor(String key) {
        return gradientFor(key, null, null);
    }

    public CrystGradient gradientFor(String key1, String key2, String key3) {
        if(!gradientEnabled || Vars.headless) return null;
        CrystGradient g = CrystGradient.find(gradients, key1, key2, key3);
        return g.enabled ? g : null;
    }

    public float gradientSize() {
        return Math.max(hitSize, 8f);
    }

    
    protected void shadeUnit(Unit unit, float z, CrystGradient g, Runnable body) {
        final float ux = unit.x, uy = unit.y;
        g.shade(z, ux, uy, unit.rotation, gradientSize(), () -> {
            float px = unit.x, py = unit.y;
            unit.x = ux;
            unit.y = uy;
            try {
                body.run();
            } finally {
                unit.x = px;
                unit.y = py;
            }
        });
    }

    
    protected boolean shaded(Unit unit, String key, Runnable body) {
        CrystGradient g = gradientFor(key);
        if(g == null || !CrystGradient.canShade()) return false;
        shadeUnit(unit, Draw.z(), g, body);
        return true;
    }

    @Override
    public void drawBody(Unit unit) {
        CrystGradient g = gradientFor("body");
        if(g == null || unit instanceof UnderwaterMovec || !region.found()) {
            super.drawBody(unit);
            return;
        }

        applyColor(unit);
        g.draw(region, unit.x, unit.y, unit.rotation - 90f, unit.x, unit.y, gradientSize());
        Draw.reset();
    }

    @Override
    public void drawCell(Unit unit) {
        CrystGradient g = gradientFor("cell");
        CrystGradient own = CrystGradient.explicit(gradients, "cell");
        if(g == null || own == null || !cellRegion.found()) {
            super.drawCell(unit);
            return;
        }

        applyColor(unit);
        g.draw(cellRegion, unit.x, unit.y, unit.rotation - 90f, unit.x, unit.y, gradientSize());
        Draw.reset();
    }

    @Override
    public void drawWeapons(Unit unit) {
        if(!gradientEnabled || !CrystGradient.canShade()) {
            super.drawWeapons(unit);
            return;
        }

        applyColor(unit);

        for(WeaponMount mount : unit.mounts) {
            final Weapon w = mount.weapon;
            final WeaponMount m = mount;

            CrystGradient g = gradientFor(w.name, "weapons", null);
            if(g == null) {
                w.draw(unit, m);
                continue;
            }

            float z = Draw.z();
            shadeUnit(unit, z + w.layerOffset, g, () -> w.draw(unit, m));
            Draw.z(z);
        }

        Draw.reset();
    }

    @Override
    public <T extends Unit & Legsc> void drawLegs(T unit) {
        if(!shaded(unit, "legs", () -> super.drawLegs(unit))) super.drawLegs(unit);
    }

    @Override
    public void drawMech(Mechc mech) {
        Unit unit = (Unit)mech;
        if(!shaded(unit, "mech", () -> super.drawMech(mech))) super.drawMech(mech);
    }

    @Override
    public <T extends Unit & Tankc> void drawTank(T unit) {
        if(!shaded(unit, "tank", () -> super.drawTank(unit))) super.drawTank(unit);
    }

    @Override
    public void drawCrawl(Crawlc crawl) {
        Unit unit = (Unit)crawl;
        if(!shaded(unit, "crawl", () -> super.drawCrawl(crawl))) super.drawCrawl(crawl);
    }

    
    public static class TintedPart extends DrawPart {
        public final XenoUnitType type;
        public final DrawPart inner;
        public final int index;

        public TintedPart(XenoUnitType type, DrawPart inner, int index) {
            this.type = type;
            this.inner = inner;
            this.index = index;
            this.under = inner.under;
            this.weaponIndex = inner.weaponIndex;
            this.recoilIndex = inner.recoilIndex;
            this.turretShading = inner.turretShading;
        }

        @Override
        public void draw(PartParams params) {
            String byIndex = "part" + index;
            String bySuffix = inner instanceof RegionPart rp && !rp.suffix.isEmpty() ? rp.suffix : byIndex;

            CrystGradient g = type.gradientFor(byIndex, bySuffix, "parts");
            if(g == null || !CrystGradient.canShade()) {
                inner.draw(params);
                return;
            }

            g.shadePart(inner, params, Draw.z(), params.x, params.y, params.rotation, type.gradientSize());
        }

        @Override
        public void load(String name) {
            inner.load(name);
        }

        @Override
        public void getOutlines(Seq<TextureRegion> out) {
            inner.getOutlines(out);
        }
    }

    protected boolean weatherHides() {
        return weather != null && weather.isActive();
    }
    
    public boolean isCloaked(Unit unit) {
        if(unit.hasEffect(revealedEffect)) return false;
        return weatherHides();
    }
    
    public float cloakLevel(Unit unit) {
        float target = isCloaked(unit) ? 1f : 0f;
        float[] st = cloakState.get(unit);
        if(st == null || st[1] != unit.id) return target;
        return st[0];
    }

    @Override
    public void update(Unit unit) {
        super.update(unit);

        float target = isCloaked(unit) ? 1f : 0f;
        float[] st = cloakState.get(unit);
        if(st == null || st[1] != unit.id) {
            st = new float[]{target, unit.id};
            cloakState.put(unit, st);
        }
        st[0] = Mathf.approach(st[0], target, Time.delta / Math.max(1f, cloakFadeTime));
    }

    @Override
    public boolean targetable(Unit unit, Team targetter) {
        if(unit.hasEffect(revealedEffect)) return true;
        return !isCloaked(unit) && super.targetable(unit, targetter);
    }
    
    protected float drawZ(Unit unit) {
        return unit.elevation > 0.5f
            ? (lowAltitude ? Layer.flyingUnitLow : Layer.flyingUnit)
            : groundLayer + Mathf.clamp(hitSize / 4000f, 0f, 0.01f);
    }

    protected float cloakAlphaFor(Unit unit) {
        return unit.team == Vars.player.team() ? cloakAlphaAlly : cloakAlphaEnemy;
    }
    
    protected float cloakGrabRadius(Unit unit) {
        float reg = region != null ? Math.max(region.width, region.height) * Draw.scl * 0.5f : 0f;
        return Math.max(hitSize * 0.75f, reg) + Math.max(legLength, 0f) + cloakDistortion * 4f + 12f;
    }

    @Override
    public void draw(Unit unit) {
        float level = cloakLevel(unit);
        CrystShaders.CloakShader sh = CrystShaders.cloak;

        if(!cloakEffect || sh == null) {
            if(level > 0.5f) return;
            super.draw(unit);
            return;
        }

        if(level <= 0.001f) {
            super.draw(unit);
            return;
        }
        
        if(level >= 0.999f && cloakAlphaFor(unit) <= 0.003f && cloakDistortion <= 0.001f) return;

        Draw.draw(drawZ(unit), () -> drawNow(unit));
    }
    
    @Override
    public void drawSoftShadow(Unit unit, float alpha) {
        super.drawSoftShadow(unit, alpha * (1f - cloakLevel(unit)));
    }

    @Override
    public void drawShadow(Unit unit) {
        if(cloakEffect && cloakLevel(unit) > 0.05f) return;
        super.drawShadow(unit);
    }

    @Override
    public void drawLight(Unit unit) {
        if(cloakEffect && cloakLevel(unit) > 0.05f) return;
        super.drawLight(unit);
    }

    @Override
    public void drawItems(Unit unit) {
        if(cloakEffect && cloakLevel(unit) > 0.5f) return;
        super.drawItems(unit);
    }

    protected void drawNow(Unit unit) {
        float level = cloakLevel(unit);
        CrystShaders.CloakShader sh = CrystShaders.cloak;

        if(!cloakEffect || sh == null) {
            if(level <= 0.5f) super.draw(unit);
            return;
        }
        if(level <= 0.001f) {
            super.draw(unit);
            return;
        }
        
        Draw.flush();
        boolean scene = cloakDistortion > 0.001f
            && CrystShaders.sceneGrab.grab(unit.x, unit.y, cloakGrabRadius(unit));
        if(scene) CrystShaders.sceneGrab.bind();

        sh.cx = unit.x;
        sh.cy = unit.y;
        sh.cloak = level;
        sh.rim = cloakAlphaFor(unit);
        sh.distort = cloakDistortion;
        sh.flash = cloakHitFlash;
        sh.radius = Math.max(hitSize * 0.5f, 4f);
        sh.hasScene = scene;
        sh.color.set(cloakColor);

        Draw.shader(sh);
        CrystShaders.cloakActive = true;
        try {
            super.draw(unit);
        } finally {
            CrystShaders.cloakActive = false;
            Draw.flush();
            Draw.shader();
        }
    }
}