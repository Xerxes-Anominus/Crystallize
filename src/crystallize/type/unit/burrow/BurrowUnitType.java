package crystallize.type.unit.burrow;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.Mat;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.Tmp;
import crystallize.graphics.CrystShaders;
import crystallize.type.unit.XenoUnitType;
import java.util.WeakHashMap;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.entities.Damage;
import mindustry.entities.Effect;
import mindustry.entities.Units;
import mindustry.entities.units.WeaponMount;
import mindustry.game.Team;
import mindustry.gen.Legsc;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.StatusEffect;
import mindustry.world.Tile;

public class BurrowUnitType extends XenoUnitType {
    public enum TransitionStyle { slow, leap }
    
    public float surfaceHealthFraction = 0.4f;
    public float reburrowHealthFraction = 0.6f;
    public float burrowDrainPerSecond = 0f;
    
    public float transitionTime = 45f;
    public float leapTime = 80f;
    public float switchCooldown = 180f;
    public TransitionStyle burrowStyle = TransitionStyle.slow;
    public TransitionStyle surfaceStyle = TransitionStyle.slow;
    
    public boolean leapIn, leapOut;
    public float burrowSpeedMultiplier = 0.6f;
    public float transitionSpeedMultiplier = 0.1f;
    
    public float burrowDamage = 20f;
    public float burrowRadius = 48f;
    public float burrowInterval = 20f;
    public StatusEffect slowEffect = StatusEffects.slow;
    public float slowDuration = 40f;
    public float diveDamage = 400f;
    public float diveRadius = 96f;
    public float surfaceDamage = 400f;
    public float surfaceRadius = 96f;
    
    public StatusEffect burrowedEffect;
    public StatusEffect burrowingEffect;
    public StatusEffect surfacingEffect;
    public StatusEffect cooldownEffect;
    
    public float jumpHeight = 0f;
    public float emergeDepth = 16f;
    public float diveSquash = 0.6f;
    public float leapShake = 1f;
    public float jumpEnd = 0.3f, diveEnd = 0.5f;
    public float moundScale = 0.85f;
    public boolean moundEffect = true;
    public boolean trailDents = true;
    public float trailSpacing = 0f;
    
    public Effect dustFx = BurrowFx.dust;
    public Effect trailFx = BurrowFx.trail;
    public Effect burstFx = BurrowFx.burst;
    public Effect debrisFx = BurrowFx.debris;
    public Effect fallFx = BurrowFx.fall;
    public Effect craterFx = BurrowFx.crater;
    public Effect furrowFx = BurrowFx.furrow;
    public Effect impactFx = BurrowFx.impact;
    public Effect columnFx = BurrowFx.column;

    private final WeakHashMap<Unit, TrailMark> trailState = new WeakHashMap<>();
    private final Mat animMat = new Mat();
    private final Mat prevMat = new Mat();
    
    private final BurrowPose eventPose = new BurrowPose();
    
    private static final class TrailMark {
        final int unitId;
        float x, y;

        TrailMark(Unit unit) {
            unitId = unit.id;
            x = unit.x;
            y = unit.y;
        }
    }

    public BurrowUnitType(String name) {
        super(name);
        burrowedEffect = new StatusEffect(name + "-burrowed") {{
            permanent = true;
        }};

        burrowingEffect = new StatusEffect(name + "-burrowing");
        surfacingEffect = new StatusEffect(name + "-surfacing");
        cooldownEffect = new StatusEffect(name + "-burrow-cooldown");
    }

    @Override
    public void init() {
        super.init();

        if(leapIn) burrowStyle = TransitionStyle.leap;
        if(leapOut) surfaceStyle = TransitionStyle.leap;

        if(reburrowHealthFraction <= surfaceHealthFraction) {
            reburrowHealthFraction = Math.min(1f, surfaceHealthFraction + 0.1f);
        }

        burrowedEffect.speedMultiplier = burrowSpeedMultiplier;
        burrowingEffect.speedMultiplier = transitionSpeedMultiplier;
        surfacingEffect.speedMultiplier = transitionSpeedMultiplier / burrowSpeedMultiplier;
    }

    public boolean isBurrowed(Unit unit) {
        return unit.hasEffect(burrowedEffect);
    }

    public boolean isTransitioning(Unit unit) {
        return unit.hasEffect(burrowingEffect) || unit.hasEffect(surfacingEffect);
    }

    protected float durationOf(TransitionStyle style) {
        return style == TransitionStyle.leap ? leapTime : transitionTime;
    }

    protected float burrowDuration() {
        return durationOf(burrowStyle);
    }

    protected float surfaceDuration() {
        return durationOf(surfaceStyle);
    }

    protected float leapHeight(Unit unit) {
        return jumpHeight > 0f ? jumpHeight : unit.hitSize * 3f + 20f;
    }
    
    protected float progress(Unit unit, StatusEffect eff, float total) {
        return Mathf.clamp(1f - unit.getDuration(eff) / Math.max(1f, total));
    }

    protected static boolean crossed(float p0, float p1, float t) {
        return p0 < t && p1 >= t;
    }

    @Override
    public boolean targetable(Unit unit, Team targetter) {
        if(isBurrowed(unit)) return false;

        return super.targetable(unit, targetter);
    }

    @Override
    public boolean hittable(Unit unit) {
        if(isBurrowed(unit)) return false;

        return super.hittable(unit);
    }

    @Override
    public void update(Unit unit) {
        if(isBurrowed(unit)) disableWeapons(unit);
        super.update(unit);

        if(!unit.isValid()) return;
        updateState(unit);

        if(!isBurrowed(unit)) {
            trailState.remove(unit);
            return;
        }

        disableWeapons(unit);

        if(burrowDrainPerSecond > 0f) {
            unit.health -= burrowDrainPerSecond * Time.delta / 60f;
        }

        spawnMoveEffects(unit);

        if(trailDents) updateFurrow(unit);
        else if(Time.time % 6f < Time.delta) Fx.smoke.at(unit.x, unit.y);

        if((Time.time + unit.id) % burrowInterval < Time.delta) damageSurroundings(unit);
    }

    private void spawnMoveEffects(Unit unit) {
        if(!moundEffect || unit.vel.len() <= 0.1f) return;
        Color gc = groundColor(unit);
        float ang = unit.vel.angle();

        if((Time.time + unit.id) % 5f < Time.delta) dustFx.at(unit.x, unit.y, ang + 180f, gc, unit.hitSize);
        if((Time.time + unit.id) % 9f < Time.delta) trailFx.at(unit.x, unit.y, ang, gc, unit.hitSize);
    }
    
    private void damageSurroundings(Unit unit) {
        float r = burrowRadius;

        Vars.indexer.allBuildings(unit.x, unit.y, r, b -> {
            if(b.team != unit.team && b.team != Team.derelict) {
                b.damage(unit.team, burrowDamage);
            }
        });

        Units.nearbyEnemies(unit.team, unit.x - r, unit.y - r, r * 2f, r * 2f, u -> {
            if(u.within(unit, r) && u.isGrounded() && !(u instanceof Legsc)) {
                u.apply(slowEffect, slowDuration);
            }
        });
    }
    
    protected void updateFurrow(Unit unit) {
        if(Vars.headless) return;
        TrailMark mark = trailState.get(unit);

        if(mark == null || mark.unitId != unit.id) {
            trailState.put(unit, new TrailMark(unit));
            return;
        }

        float spacing = trailSpacing > 0f ? trailSpacing : Math.max(4f, unit.hitSize * 0.5f);
        float dx = unit.x - mark.x, dy = unit.y - mark.y;
        float dist = Mathf.len(dx, dy);

        if(dist < spacing) return;
        float ang = Mathf.angle(dx, dy);
        Color gc = groundColor(unit);
        int count = Math.min(4, (int)(dist / spacing));

        for(int i = 1; i <= count; i++) {
            float t = i * spacing / dist;
            furrowFx.at(mark.x + dx * t, mark.y + dy * t, ang, gc, unit.hitSize);
        }

        float used = count * spacing / dist;
        mark.x += dx * used;
        mark.y += dy * used;
        
        if(dist / spacing > 4f) {
            mark.x = unit.x;
            mark.y = unit.y;
        }
    }
    
    protected void updateState(Unit unit) {
        float threshold = Time.delta * 2f;

        if(unit.hasEffect(burrowingEffect)) {
            updateBurrowing(unit, threshold);
            return;
        }

        if(unit.hasEffect(surfacingEffect)) {
            updateSurfacing(unit, threshold);
            return;
        }

        if(unit.hasEffect(cooldownEffect)) return;

        if(isBurrowed(unit)) {
            if(unit.health <= unit.maxHealth * surfaceHealthFraction) {
                unit.apply(surfacingEffect, surfaceDuration());
            }
        } else if(unit.health >= unit.maxHealth * reburrowHealthFraction) {
            unit.apply(burrowingEffect, burrowDuration());
        }
    }

    private void updateBurrowing(Unit unit, float threshold) {
        float total = burrowDuration();
        float p1 = progress(unit, burrowingEffect, total);
        float p0 = p1 - Time.delta / total;
        transitionEvents(unit, true, burrowStyle, p0, p1);

        if(burrowStyle == TransitionStyle.leap && crossed(p0, p1, BurrowPose.DOWN_LAND)) {
            groundBlast(unit, diveDamage, diveRadius);
        }

        if(unit.getDuration(burrowingEffect) <= threshold) {
            unit.unapply(burrowingEffect);
            unit.apply(burrowedEffect, 60f);
            unit.apply(cooldownEffect, switchCooldown);
            Fx.smoke.at(unit.x, unit.y);

            if(burrowStyle == TransitionStyle.slow) {
                burstFx.at(unit.x, unit.y, burrowRadius * 0.6f, groundColor(unit), unit.hitSize);
            }
        }
    }

    private void updateSurfacing(Unit unit, float threshold) {
        float total = surfaceDuration();
        float p1 = progress(unit, surfacingEffect, total);
        float p0 = p1 - Time.delta / total;
        transitionEvents(unit, false, surfaceStyle, p0, p1);
        boolean leap = surfaceStyle == TransitionStyle.leap;

        if(leap && crossed(p0, p1, BurrowPose.UP_RUMBLE)) {
            groundBlast(unit, surfaceDamage, surfaceRadius);
        }

        if(leap && isBurrowed(unit) && crossed(p0, p1, BurrowPose.UP_LAND)) {
            surface(unit);
        }

        if(unit.getDuration(surfacingEffect) <= threshold) {
            unit.unapply(surfacingEffect);
            if(isBurrowed(unit)) surface(unit);
            unit.apply(cooldownEffect, switchCooldown);
        }
    }

    protected void surface(Unit unit) {
        unit.unapply(burrowedEffect);

        if(surfaceStyle == TransitionStyle.slow) {
            burstFx.at(unit.x, unit.y, unit.hitSize * 1.2f, groundColor(unit), unit.hitSize);
        }
    }

    protected void groundBlast(Unit unit, float damage, float radius) {
        if(!Vars.net.client() && damage > 0f) {
            Damage.damage(unit.team, unit.x, unit.y, radius, damage, true, true, true);
        }

        if(Vars.headless) return;
        Fx.massiveExplosion.at(unit.x, unit.y);
        Effect.shake(6f * leapShake, 20f, unit.x, unit.y);
        burstFx.at(unit.x, unit.y, radius, groundColor(unit), unit.hitSize);
    }

    protected void disableWeapons(Unit unit) {
        unit.isShooting = false;

        for(WeaponMount mount : unit.mounts) {
            mount.shoot = false;
            mount.rotate = false;
            mount.reload = mount.weapon.reload;
            mount.warmup = 0f;
            if(mount.bullet != null) mount.bullet.remove();
        }
    }

    protected void dustAround(Unit unit, Color gc, int count) {
        for(int i = 0; i < count; i++) {
            Tmp.v1.trns(Mathf.random(360f), Mathf.random(unit.hitSize * 0.6f));
            dustFx.at(unit.x + Tmp.v1.x, unit.y + Tmp.v1.y, Mathf.random(360f), gc, unit.hitSize);
        }
    }
    
    protected void transitionEvents(Unit unit, boolean down, TransitionStyle style, float p0, float p1) {
        if(Vars.headless) return;
        Color gc = groundColor(unit);
        float shk = leapShake * (1f + unit.hitSize / 40f);

        if(style == TransitionStyle.slow) slowEvents(unit, down, gc, shk, p0, p1);
        else if(down) leapDownEvents(unit, gc, p0, p1);
        else leapUpEvents(unit, gc, shk, p0, p1);
    }

    private boolean tick(Unit unit, float every) {
        return (Time.time + unit.id) % every < Time.delta;
    }

    private void slowEvents(Unit unit, boolean down, Color gc, float shk, float p0, float p1) {
        float size = unit.hitSize, x = unit.x, y = unit.y;

        if(p0 <= 0f) Effect.shake(1.5f * shk, 12f, x, y);
        if(crossed(p0, p1, 0.001f)) craterFx.at(x, y, 0.7f, gc, size);
        if(tick(unit, 4f)) dustAround(unit, gc, 1);
        if(tick(unit, 10f)) debrisFx.at(x, y, 0.35f, gc, size);

        if(!down && crossed(p0, p1, 0.92f)) {
            impactFx.at(x, y, 0.45f, gc, size);
            Effect.shake(2f * shk, 10f, x, y);
        }
    }

    private void leapDownEvents(Unit unit, Color gc, float p0, float p1) {
        float size = unit.hitSize, x = unit.x, y = unit.y;

        if(p1 < BurrowPose.DOWN_CROUCH && tick(unit, 4f)) dustAround(unit, gc, 1);

        if(crossed(p0, p1, BurrowPose.DOWN_CROUCH)) {
            impactFx.at(x, y, 0.55f, gc, size);
            debrisFx.at(x, y, 0.6f, gc, size);
            dustAround(unit, gc, 3);
            Effect.shake((2f + size * 0.06f) * leapShake, 14f, x, y);
        }

        if(crossed(p0, p1, BurrowPose.DOWN_LAND)) {
            impactFx.at(x, y, 1.1f, gc, size);
            debrisFx.at(x, y, 1.1f, gc, size);
            craterFx.at(x, y, 0.7f, gc, size);
            columnFx.at(x, y, 0.6f, gc, size);
            Effect.shake((4f + size * 0.15f) * leapShake, 22f, x, y);
        }
    }

    private void leapUpEvents(Unit unit, Color gc, float shk, float p0, float p1) {
        float size = unit.hitSize, x = unit.x, y = unit.y;
        boolean tick3 = tick(unit, 3f);

        if(p1 < BurrowPose.UP_RUMBLE) {
            if(tick3) dustAround(unit, gc, 1);
            if(tick(unit, 6f)) Effect.shake((1f + p1 * 4f) * shk, 8f, x, y);
        }

        if(crossed(p0, p1, BurrowPose.UP_RUMBLE)) {
            craterFx.at(x, y, 1f, gc, size);
            columnFx.at(x, y, 1f, gc, size);
            impactFx.at(x, y, 1f, gc, size);
            debrisFx.at(x, y, 1.5f, gc, size);
            Effect.shake((6f + size * 0.25f) * leapShake, 26f, x, y);
        }

        if(p1 > BurrowPose.UP_RUMBLE && p1 < BurrowPose.UP_LAND - 0.1f && tick3) {
            eventPose.reset();
            BurrowPose.compute(this, unit, false, surfaceStyle, p1, eventPose);
            if(eventPose.h > 2f) fallFx.at(x, y, 0f, gc, new float[]{size, eventPose.h});
        }

        if(crossed(p0, p1, BurrowPose.UP_LAND)) {
            impactFx.at(x, y, 1.3f, gc, size);
            debrisFx.at(x, y, 1.0f, gc, size);
            dustAround(unit, gc, 4);
            Effect.shake((5f + size * 0.2f) * leapShake, 22f, x, y);
        }
    }
    
    protected Color groundColor(Unit unit) {
        Tile t = unit.tileOn();

        if(t == null || t.floor() == null) return Tmp.c1.set(0.42f, 0.35f, 0.28f, 1f);

        return Tmp.c1.set(t.floor().mapColor);
    }

    @Override
    public void draw(Unit unit) {
        boolean burrowing = unit.hasEffect(burrowingEffect);
        boolean surfacing = unit.hasEffect(surfacingEffect);

        if(burrowing || surfacing) {
            drawTransition(unit, burrowing);
            return;
        }

        if(isBurrowed(unit)) {
            drawMound(unit, 1f, 1f);
            return;
        }

        super.draw(unit);
    }
    
    protected void drawMound(Unit unit, float power, float radiusMul) {
        CrystShaders.MoundShader sh = CrystShaders.mound;

        if(!moundEffect || sh == null || power <= 0.01f) return;
        float spd = unit.vel.len();
        float speedFrac = Mathf.clamp(spd / Math.max(0.01f, speed * burrowSpeedMultiplier));
        float ang = spd > 0.05f ? unit.vel.angle() : unit.rotation;
        float r = hitSize * moundScale * radiusMul;
        float x = unit.x, y = unit.y;
        Color gc = groundColor(unit);
        float cr = gc.r, cg = gc.g, cb = gc.b;

        Draw.draw(Layer.groundUnit - 1f, () -> {
            sh.cx = x;
            sh.cy = y;
            sh.radius = r;
            sh.power = power;
            sh.speed = speedFrac;
            sh.angle = ang;
            sh.color.set(cr, cg, cb, 1f);
            Draw.color();
            Draw.shader(sh);
            float size = r * 6.4f;
            Draw.rect(Core.atlas.white(), x, y, size, size);
            Draw.shader();
            Draw.reset();
        });
    }

    protected void drawTransition(Unit unit, boolean down) {
        TransitionStyle style = down ? burrowStyle : surfaceStyle;
        StatusEffect eff = down ? burrowingEffect : surfacingEffect;
        float p = progress(unit, eff, durationOf(style));
        
        final BurrowPose o = new BurrowPose();
        BurrowPose.compute(this, unit, down, style, p, o);
        drawMound(unit, o.mound, o.moundR);

        if(!o.draw || o.scale <= 0.02f) return;
        Draw.draw(drawZ(unit), () -> drawPosed(unit, o));
    }
    
    protected void drawPosed(Unit unit, BurrowPose o) {
        float ox = unit.x, oy = unit.y;
        boolean softShadow = drawSoftShadow;
        float shadowElev = shadowElevation;
        prevMat.set(Draw.trans());

        try {
            drawGroundShadow(unit, o, ox, oy);
            drawSoftShadow = false;
            shadowElevation = 0f;
            unit.x = ox + o.jx;
            unit.y = oy + o.h;
            Draw.flush();
            animMat.setToTranslation(unit.x, unit.y)
                .scale(o.sx * o.scale, o.sy * o.scale)
                .translate(-unit.x, -unit.y);
            Draw.trans(animMat);
            drawNow(unit);
            Draw.flush();

        } finally {
            Draw.flush();
            Draw.trans(prevMat);
            unit.x = ox;
            unit.y = oy;
            drawSoftShadow = softShadow;
            shadowElevation = shadowElev;
        }
    }
    
    protected void drawGroundShadow(Unit unit, BurrowPose o, float gx, float gy) {
        if(shadowRegion == null) return;
        float a = o.shadowA * (1f - cloakLevel(unit));

        if(a <= 0.01f) return;
        float s = Math.max(0f, o.shadowS);
        Draw.color(Pal.shadow, Pal.shadow.a * 2.2f * a);
        Draw.rect(shadowRegion, gx, gy,
            shadowRegion.width * Draw.scl * s, shadowRegion.height * Draw.scl * s,
            unit.rotation - 90f);
        Draw.color();
    }
}