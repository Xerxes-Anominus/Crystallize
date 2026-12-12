package crystallize.type.unit.burrow;

import arc.math.Interp;
import arc.math.Mathf;
import arc.util.Time;
import crystallize.type.unit.burrow.BurrowUnitType.TransitionStyle;
import mindustry.gen.Unit;

final class BurrowPose {
    static final float DOWN_CROUCH = 0.20f, DOWN_LAND = 0.72f;
    static final float UP_RUMBLE = 0.22f, UP_LAND = 0.78f;

    float h;
    float sx = 1f, sy = 1f;
    float scale = 1f;
    float jx;
    float mound;
    float moundR = 1f;
    float shadowA = 1f;
    float shadowS = 1f;
    boolean draw = true;

    void reset() {
        h = 0f;
        sx = 1f;
        sy = 1f;
        scale = 1f;
        jx = 0f;
        mound = 0f;
        moundR = 1f;
        shadowA = 1f;
        shadowS = 1f;
        draw = true;
    }
    
    static void compute(BurrowUnitType type, Unit unit, boolean down, TransitionStyle style, float p, BurrowPose o) {
        if(style == TransitionStyle.slow) {
            if(down) slowDown(type, unit, p, o);
            else slowUp(type, unit, p, o);
        } else if(down) {
            leapDown(type, unit, p, o);
        } else {
            leapUp(type, unit, p, o);
        }
    }

    private static void slowDown(BurrowUnitType type, Unit unit, float p, BurrowPose o) {
        float e = Interp.smooth.apply(Mathf.clamp((p - 0.1f) / 0.9f));
        o.scale = 1f - e;
        o.h = -type.emergeDepth * e;
        o.sx = 1f + 0.06f * e;
        o.sy = 1f - 0.12f * e;
        o.jx = Mathf.sin(Time.time, 1.3f, 0.7f) * (1f - e) * unit.hitSize / 16f;
        o.mound = Interp.smooth.apply(Mathf.clamp(p * 1.2f));
        o.shadowA = 1f - e;
        o.shadowS = 1f - 0.4f * e;
    }

    private static void slowUp(BurrowUnitType type, Unit unit, float p, BurrowPose o) {
        float e = Interp.smooth.apply(Mathf.clamp((p - 0.15f) / 0.85f));
        o.scale = e;
        o.h = -type.emergeDepth * (1f - e);
        float settle = p > 0.85f ? Mathf.sin((p - 0.85f) / 0.15f * Mathf.PI) * 0.06f : 0f;
        o.sy = 1f + settle;
        o.sx = 1f - settle * 0.5f;
        o.jx = Mathf.sin(Time.time, 1.1f, 0.7f) * (1f - e) * unit.hitSize / 16f;
        o.mound = 1f - Interp.smooth.apply(Mathf.clamp((p - 0.3f) / 0.7f));
        o.moundR = 0.8f + 0.2f * Interp.smooth.apply(Mathf.clamp(p / 0.3f));
        o.shadowA = e;
        o.shadowS = 0.6f + 0.4f * e;
        o.draw = e > 0.03f;
    }
    
    private static void leapDown(BurrowUnitType type, Unit unit, float p, BurrowPose o) {
        float squash = 1f - type.diveSquash;
        float size = unit.hitSize;

        if(p < DOWN_CROUCH) {
            float u = p / DOWN_CROUCH;
            float s = Interp.pow2.apply(u);
            o.sy = 1f - squash * 0.65f * s;
            o.sx = 1f + squash * 0.33f * s;
            o.h = -size * 0.08f * s;
            o.mound = 0f;

        } else if(p < DOWN_LAND) {
            float u = (p - DOWN_CROUCH) / (DOWN_LAND - DOWN_CROUCH);
            float par = 4f * u * (1f - u);
            float launch = Mathf.clamp(1f - u / 0.22f);
            launch *= launch;
            float fall = Mathf.clamp((u - 0.72f) / 0.28f);
            fall *= fall;
            float release = Interp.smooth.apply(Mathf.clamp(u / 0.1f));
            float crouchSy = 1f - squash * 0.65f, crouchSx = 1f + squash * 0.33f;
            o.h = type.leapHeight(unit) * par;
            o.sy = Mathf.lerp(crouchSy, 1f + 0.22f * launch + 0.18f * fall, release);
            o.sx = Mathf.lerp(crouchSx, 1f - 0.10f * launch - 0.08f * fall, release);
            o.scale = 1f + 0.18f * par;
            o.shadowA = 1f - 0.5f * par;
            o.shadowS = 1f - 0.3f * par;
            o.mound = 0f;

        } else {
            float u = (p - DOWN_LAND) / (1f - DOWN_LAND);
            float e = Interp.pow2Out.apply(u);
            o.scale = 1f - e;
            o.h = -type.emergeDepth * e;
            float a = spring(u, squash * 0.75f, 3.2f, 0.6f);
            o.sy = 1f - a;
            o.sx = 1f + a * 0.55f;
            o.mound = Interp.smooth.apply(u);
            o.shadowA = 1f - e;
            o.shadowS = 1f - 0.3f * e;
        }
    }
    
    private static void leapUp(BurrowUnitType type, Unit unit, float p, BurrowPose o) {
        float squash = 1f - type.diveSquash;

        if(p < UP_RUMBLE) {
            float u = p / UP_RUMBLE;
            o.draw = false;
            o.mound = 1f;
            o.moundR = 0.7f + 0.5f * Interp.pow2In.apply(u) + Mathf.sin(Time.time, 1.4f, 0.04f * u);

        } else if(p < UP_LAND) {
            float u = (p - UP_RUMBLE) / (UP_LAND - UP_RUMBLE);
            float par = 4f * u * (1f - u);
            float emerge = Interp.pow2Out.apply(Mathf.clamp(u / 0.14f));
            float launch = Mathf.clamp(1f - u / 0.3f);
            launch *= launch;
            float fall = Mathf.clamp((u - 0.72f) / 0.28f);
            fall *= fall;
            o.h = type.leapHeight(unit) * par;
            o.scale = (0.35f + 0.65f * emerge) * (1f + 0.18f * par);
            o.sy = 1f + 0.30f * launch + 0.18f * fall;
            o.sx = 1f - 0.14f * launch - 0.08f * fall;
            o.shadowA = (0.2f + 0.8f * emerge) * (1f - 0.5f * par);
            o.shadowS = 1f - 0.3f * par;
            o.mound = Mathf.clamp(1f - u / 0.25f);
            o.moundR = 1.2f;

        } else {
            float u = (p - UP_LAND) / (1f - UP_LAND);
            float a = spring(u, squash * 0.75f, 3.2f, 1.1f);
            o.sy = 1f - a;
            o.sx = 1f + a * 0.55f;
        }
    }
    
    private static float spring(float u, float amp, float decay, float freq) {
        return amp * (float)Math.exp(-decay * u) * Mathf.cos(u * Mathf.PI * 2f * freq);
    }
}