package crystallize.type.unit;

import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Interp;
import arc.math.Mathf;
import arc.math.Rand;
import arc.struct.IntFloatMap;
import arc.struct.IntIntMap;
import arc.util.Time;
import crystallize.content.CrystSounds;
import crystallize.graphics.CrystSpawnFx;
import crystallize.world.xeno.evolve.XenoEvolution;
import crystallize.world.xeno.fluid.XenoFluid;
import crystallize.world.xeno.fluid.XenoFluidSystem;
import mindustry.Vars;
import mindustry.content.StatusEffects;
import mindustry.entities.units.AIController;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.MechUnit;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.world.Tile;

public class XenoCrystalType extends UnitType {
    private static final float STEP = 10f;
    private static final Rand rand = new Rand();
    
    private static final IntIntMap hostOf = new IntIntMap();
    
    private static final IntIntMap crystalOf = new IntIntMap();
    private static final IntFloatMap born = new IntFloatMap();
    private static final IntFloatMap lastStep = new IntFloatMap();
    private static final IntFloatMap goneSince = new IntFloatMap();
    
    private static final IntFloatMap heldUntil = new IntFloatMap();
    private static boolean hooked;
    private static float lastGrowSound = -99999f;
    
    public float growSeconds = 2.5f;
    
    public float lingerSeconds = 2f;
    
    public float buildingDamagePercent = 3f;
    
    public float unitDamagePercent = 6f;
    
    public StatusEffect slowStatus = StatusEffects.none;
    
    public int crystalCount = 4;
    public Color crystalLight = Color.valueOf("ecb3ff");
    public Color crystalDark = Color.valueOf("ae16d2");
    public float growSoundVolume = 0.5f;

    public XenoCrystalType(String name) {
        super(name);
        constructor = MechUnit::create;
        aiController = () -> new AIController() {
            @Override
            public void updateMovement() {}

            @Override
            public void updateTargeting() {}
        };

        speed = 0f;
        hitSize = 8f;
        health = 90f;
        flying = false;
        physics = false;
        canDrown = false;
        createWreck = false;
        createScorch = false;
        isEnemy = false;
        useUnitCap = false;
        playerControllable = false;
        logicControllable = false;
        allowedInPayloads = false;
        pickupUnits = false;
        canAttack = false;
        autoFindTarget = false;
        bounded = false;
        internal = true;
        drawCell = false;
        drawBody = false;
        drawItems = false;
        drawMinimap = false;
        deathSound = CrystSounds.xenoBreak();

        if(!hooked) {
            hooked = true;
            Events.on(WorldLoadEvent.class, e -> clearAll());
        }
    }

    @Override
    public void init() {
        super.init();

        if(deathExplosionEffect == null || deathExplosionEffect == mindustry.content.Fx.none) {
            if(!Vars.headless) deathExplosionEffect = CrystSpawnFx.create(1, 36f, 0.02f, crystalLight, crystalDark);
        }
    }
    
    public static void attach(Unit crystal, int hostId) {
        hostOf.put(crystal.id, hostId);
        born.put(crystal.id, Time.time);

        if(hostId >= 0) crystalOf.put(hostId, crystal.id);
    }
    
    public static boolean hasCrystal(Unit host) {
        int cid = crystalOf.get(host.id, -1);

        if(cid < 0) return false;
        Unit c = Groups.unit.getByID(cid);

        if(c == null || !c.isValid()) {
            crystalOf.remove(host.id, -1);
            return false;
        }

        return true;
    }
    
    public static boolean crystallized(Unit host) {
        return heldUntil.get(host.id, 0f) > Time.time;
    }

    public static void forgetHost(Unit host) {
        heldUntil.remove(host.id, 0f);
        crystalOf.remove(host.id, -1);
    }

    public static void forget(Unit crystal) {
        int host = hostOf.remove(crystal.id, -1);

        if(host >= 0 && crystalOf.get(host, -1) == crystal.id) crystalOf.remove(host, -1);
        born.remove(crystal.id, 0f);
        lastStep.remove(crystal.id, 0f);
        goneSince.remove(crystal.id, 0f);
    }

    private static void clearAll() {
        hostOf.clear();
        crystalOf.clear();
        born.clear();
        lastStep.clear();
        goneSince.clear();
        heldUntil.clear();
    }

    private float growTicks() {
        return Math.max(1f, growSeconds * 60f);
    }
    
    private float growth(Unit u) {
        if(!born.containsKey(u.id)) {
            born.put(u.id, Vars.net.client() ? Time.time : Time.time - growTicks());

            if(Vars.net.client()) playGrowSound(u);
        }

        return Mathf.clamp((Time.time - born.get(u.id, Time.time)) / growTicks());
    }

    private void playGrowSound(Unit u) {
        if(Vars.headless || Time.time - lastGrowSound < 20f) return;
        lastGrowSound = Time.time;
        var s = CrystSounds.xenoGrow();

        if(s != null) s.at(u.x, u.y, Mathf.random(0.85f, 1.0f), growSoundVolume);
    }

    @Override
    public void update(Unit unit) {
        super.update(unit);
        unit.vel.setZero();
        float p = growth(unit);

        if(Vars.net.client() || unit.dead) return;
        float now = Time.time;
        float dt = now - lastStep.get(unit.id, now - STEP);

        if(dt < STEP) return;
        lastStep.put(unit.id, now);

        int host = hostOf.get(unit.id, -1);
        float k = p >= 1f ? 1f : Interp.pow2In.apply(p);

        if(host >= 0) {
            Unit h = Groups.unit.getByID(host);

            if(h == null || !h.isValid() || h.team == unit.team || !h.isGrounded()) {
                unit.kill();
                return;
            }

            unit.set(h.x, h.y);
            burnUnit(unit, h, k, dt);
            return;
        }

        Tile t = unit.tileOn();
        Building b = t == null ? null : t.build;

        if(b == null || b.team == unit.team || !b.isValid()) {
            unit.kill();
            return;
        }

        hurtBuilding(unit, b, k, dt);
    }

    private void burnUnit(Unit crystal, Unit host, float k, float dt) {
        XenoFluid s = XenoFluidSystem.under(host);

        if(fadeIfFluidGone(crystal, s != null)) return;

        heldUntil.put(host.id, Time.time + STEP * 3f);
        if(slowStatus != null && slowStatus != StatusEffects.none) host.apply(slowStatus, STEP * 3f);

        float amount = host.maxHealth * unitDamagePercent / 100f * dt / 60f * k * XenoFluidSystem.damageScale(host);

        if(amount > 0f) host.damagePierce(amount);
    }

    private void hurtBuilding(Unit crystal, Building b, float k, float dt) {
        XenoFluidSystem.Source src = XenoFluidSystem.source(b, Vars.state.rules.waveTeam);

        if(fadeIfFluidGone(crystal, src != null)) return;
        float amount = b.maxHealth * buildingDamagePercent / 100f * dt / 60f * k;
        var block = b.block;

        if(amount > 0f) b.damage(amount * Vars.state.rules.blockHealth(b.team) + b.block.armor);
        if(!b.isValid() && src != null) XenoEvolution.learn(src.species(), block);
    }
    
    private boolean fadeIfFluidGone(Unit crystal, boolean fluidPresent) {
        if(fluidPresent) {
            goneSince.remove(crystal.id, 0f);
            return false;
        }

        float since = goneSince.get(crystal.id, -1f);

        if(since < 0f) {
            goneSince.put(crystal.id, Time.time);
            return false;
        }

        if(Time.time - since < lingerSeconds * 60f) return false;
        crystal.kill();

        return true;
    }

    @Override
    public void draw(Unit unit) {
        if(unit.inFogTo(Vars.player.team())) return;
        float p = growth(unit);

        if(p <= 0.001f) return;

        float k = Interp.pow3Out.apply(p);
        float flash = Math.max(p < 1f ? Mathf.clamp((p - 0.8f) / 0.2f) * 0.7f : 0f, unit.hitTime);
        float s = hitSize;
        Draw.z(Layer.groundUnit + 1f);
        rand.setSeed(unit.id * 7919L + 13L);

        for(int i = 0; i < crystalCount; i++) {
            float dist = Mathf.sqrt(rand.nextFloat()) * s * 0.4f;
            float pa = rand.nextFloat() * 360f;
            float bx = unit.x + Angles.trnsx(pa, dist);
            float by = unit.y + Angles.trnsy(pa, dist);
            float ang = pa + (rand.nextFloat() - 0.5f) * 90f;
            float len = s * (0.55f + rand.nextFloat() * 0.5f);
            float wid = len * (0.26f + rand.nextFloat() * 0.16f);
            float delay = rand.nextFloat() * 0.4f;
            float cp = Mathf.clamp((p - delay) / 0.6f);

            if(cp <= 0f) continue;
            float ck = Interp.pow3Out.apply(cp);
            
            Draw.color(CrystSpawnFx.CRACK, 0.85f * Mathf.clamp(cp * 2f));
            Lines.stroke(0.7f);
            Lines.lineAngle(bx, by, rand.nextFloat() * 360f, len * 0.9f * ck);
            Lines.lineAngle(bx, by, rand.nextFloat() * 360f, len * 0.7f * ck);

            float shake = flash > 0f && p < 1f ? Mathf.range(0.4f) * flash : 0f;
            CrystSpawnFx.crystal(bx + shake, by + shake, ang, len * ck, wid * (0.6f + 0.4f * ck), crystalLight, crystalDark, 1f, flash * 0.7f);
        }

        Draw.reset();
    }
    
    @Override
    public void drawShadow(Unit unit) {}
}