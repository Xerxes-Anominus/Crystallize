package crystallize.world.xeno.evolve;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.struct.IntSet;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import crystallize.graphics.CrystGradient;
import crystallize.graphics.CrystSpawnFx;
import mindustry.Vars;
import mindustry.game.EventType.TileChangeEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Mechc;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.blocks.defense.turrets.LiquidTurret;
import mindustry.world.blocks.defense.turrets.Turret;

final class EvolveTracker {
    private static final String TAG_INDEPENDENT = "crystallize.evolve.independent";
    private static final float ORPHAN_TICKS = 15f * 60f, STEP = 30f, RESCAN = 180f, GRACE = 600f, GROW = 90f;
    private static final long SALT = randomSeed();

    private static final ObjectMap<Building, Entry> entries = new ObjectMap<>();
    private static final Seq<Entry> list = new Seq<>();
    
    private static final IntSet independentPos = new IntSet();

    private static float step, rescan, graceUntil;

    private EvolveTracker() {}

    private static class Entry {
        final Building build;
        Building owner;
        boolean independent;
        final long seed = randomSeed();
        float born = Time.time, orphan;

        Entry(Building build) {
            this.build = build;
        }
    }

    static void hook() {
        Events.run(Trigger.update, EvolveTracker::update);
        Events.run(Trigger.draw, EvolveTracker::draw);
        Events.on(TileChangeEvent.class, e -> {
            if(e.tile.build != null && XenoEvolution.isEvolved(e.tile.build)) track(e.tile.build);
        });
        Events.on(WorldLoadEvent.class, e -> {
            entries.clear();
            list.clear();
            independentPos.clear();
            graceUntil = Time.time + GRACE;

            String saved = Vars.state.rules.tags.get(TAG_INDEPENDENT);

            if(saved != null) {
                for(String s : saved.split(",")) {
                    try {
                        independentPos.add(Integer.parseInt(s));

                    } catch(NumberFormatException ignored) {}
                }
            }

            rescan();
        });
    }

    private static Entry track(Building b) {
        Entry e = entries.get(b);

        if(e != null) return e;
        e = new Entry(b);
        e.independent = independentPos.contains(b.tile.pos());
        entries.put(b, e);
        list.add(e);

        return e;
    }

    static void adopt(Building b, Building owner) {
        if(b == null || !XenoEvolution.authority() || !XenoEvolution.isEvolved(b)) return;
        Entry e = track(b);
        e.owner = owner;
        e.orphan = 0f;
        e.independent = owner == null;

        if(e.independent && independentPos.add(b.tile.pos())) saveIndependent();
    }

    static void setOwner(Building b, Building owner) {
        if(b == null || !XenoEvolution.authority() || !XenoEvolution.isEvolved(b)) return;
        Entry e = track(b);
        e.owner = owner;
        e.orphan = 0f;
    }

    private static void saveIndependent() {
        if(!XenoEvolution.authority()) return;
        StringBuilder sb = new StringBuilder();
        var it = independentPos.iterator();

        while(it.hasNext) {
            if(sb.length() > 0) sb.append(',');
            sb.append(it.next());
        }

        if(sb.length() == 0) Vars.state.rules.tags.remove(TAG_INDEPENDENT);
        else Vars.state.rules.tags.put(TAG_INDEPENDENT, sb.toString());
    }

    private static void rescan() {
        Groups.build.each(b -> {
            if(b.isValid() && XenoEvolution.isEvolved(b)) track(b);
        });
    }

    private static void update() {
        if(!Vars.state.isGame() || Vars.state.isPaused()) return;
        rescan += Time.delta;
        step += Time.delta;

        if(rescan >= RESCAN) {
            rescan = 0f;
            rescan();
        }

        if(step < STEP) return;
        float dt = step;
        step = 0f;
        boolean server = !Vars.net.client();
        boolean changed = false;

        for(int i = list.size - 1; i >= 0; i--) {
            Entry e = list.get(i);
            Building b = e.build;

            if(!b.isValid()) {
                list.remove(i);
                entries.remove(b);
                
                if(server && e.independent && independentPos.remove(b.tile.pos())) changed = true;
                continue;
            }

            if(!server) continue;
            supply(b);

            if(e.independent) continue;

            if(e.owner != null && e.owner.isValid()) {
                e.orphan = 0f;
                continue;
            }
            
            if(Time.time < graceUntil) continue;
            e.orphan += dt;
            if(e.orphan >= ORPHAN_TICKS) b.kill();
        }

        if(changed) saveIndependent();
    }
    
    private static void supply(Building b) {
        if(!(b.block instanceof Turret)) return;

        if(b instanceof ItemTurret.ItemTurretBuild t && b.block instanceof ItemTurret it) {
            if(it.ammoTypes.isEmpty()) return;
            Item best = it.ammoTypes.keys().toSeq().peek();

            for(int i = 0; i < 32 && t.acceptItem(t, best); i++) t.handleItem(t, best);

        } else if(b instanceof LiquidTurret.LiquidTurretBuild t && b.block instanceof LiquidTurret lt) {
            if(lt.ammoTypes.isEmpty() || t.liquids == null) return;
            Liquid best = lt.ammoTypes.keys().toSeq().peek();

            if(t.liquids.currentAmount() < lt.liquidCapacity * 0.5f || t.liquids.current() != best) {
                t.liquids.clear();
                t.liquids.add(best, lt.liquidCapacity);
            }
        }
    }

    private static void draw() {
        if(Vars.headless || !Vars.state.isGame() || Core.camera == null) return;
        var view = Core.camera.bounds(Tmp.r1).grow(Vars.tilesize * 4f);
        var team = Vars.player.team();

        for(int i = 0; i < list.size; i++) {
            Entry e = list.get(i);
            Building b = e.build;

            if(!b.isValid() || !view.contains(b.x, b.y) || b.inFogTo(team)) continue;
            float k = Mathf.clamp((Time.time - e.born) / GROW);
            float z = b.block instanceof Turret ? Layer.turret + 1f : Layer.blockOver;
            int s = b.block.size;
            shards(b.x, b.y, s * Vars.tilesize, e.seed, 2 + s, 5 + 3 * s, k, z, 0f, 0f);
        }

        if(XenoEvolutionUnits.none()) return;

        Groups.unit.each(u -> {
            if(u.dead || !XenoEvolution.isClone(u.type) || !view.contains(u.x, u.y) || u.inFogTo(team)) return;
            unitShards(u);
        });

        Draw.reset();
    }
    
    /**
     * Spikes on a unit copy. They are laid out in the unit's own frame, so they follow its rotation, its walking
     * sway (mechs) and its hit flash. Their number, size and angles are random for every copy.
     */
    private static void unitShards(Unit u) {
        float size = Math.max(u.type.hitSize, 8f);
        int min = Math.max(2, Mathf.round(size / 6f));
        int max = Mathf.clamp(Mathf.round(size / 2.2f), 4, 28);
        float x = u.x, y = u.y;

        if(u instanceof Mechc mech) {
            float e = u.elevation;
            float sway = Mathf.sin(mech.walkExtend(true), 2f / Mathf.PI, 1f);
            float front = Mathf.sin(mech.walkExtend(true), 1f / Mathf.PI, 1f);

            offset.trns(mech.baseRotation(), 0f, Mathf.lerp(sway * u.type.mechSideSway, 0f, e));
            offset.add(frontOffset.trns(mech.baseRotation() + 90f, 0f, Mathf.lerp(front * u.type.mechFrontSway, 0f, e)));
            x += offset.x;
            y += offset.y;
        }

        float z = u.type.flying ? Layer.flyingUnit + 1f : Layer.groundUnit + 1f;

        shards(x, y, size, u.id * 7919L + SALT, min, max, 1f, z, u.rotation, Mathf.clamp(u.hitTime));
    }

    /**
     * Draws a random cluster of crystal spikes on a body: random count (between min and max), random position,
     * size and angle, all fixed by the seed so that they stay put from frame to frame. The colour comes from the same
     * animated gradient as the xeno blocks.
     */
    private static void shards(float cx, float cy, float size, long seed, int min, int max, float grow, float z,
                               float rotation, float flash) {
        arc.math.Rand rand = EvolveTracker.rand;
        rand.setSeed(seed);
        int count = Math.min(max, min + (int)(rand.nextFloat() * (max - min + 1)));
        CrystGradient g = CrystGradient.fallback();

        if(!g.enabled) g = null;
        else g.begin(cx, cy, rotation, size);

        Draw.z(z);
        float half = size / 2f;

        for(int i = 0; i < count; i++) {
            float pa = rand.nextFloat() * 360f + rotation;
            float dist = half * 0.9f * Mathf.sqrt(rand.nextFloat());
            float bx = cx + Angles.trnsx(pa, dist), by = cy + Angles.trnsy(pa, dist);
            float ang = rand.nextFloat() * 360f + rotation;
            float len = size * (0.15f + rand.nextFloat() * 0.55f);
            float wid = len * (0.24f + rand.nextFloat() * 0.2f);
            float k = Mathf.clamp((grow - rand.nextFloat() * 0.4f) / 0.6f);

            if(k <= 0f) continue;
            float ck = arc.math.Interp.pow3Out.apply(k);

            if(g != null) {
                CrystSpawnFx.crystal(bx, by, ang, len * ck, wid * (0.6f + 0.4f * ck), g, 1f, flash);
            } else {
                CrystSpawnFx.crystal(bx, by, ang, len * ck, wid * (0.6f + 0.4f * ck), FALLBACK_LIGHT, FALLBACK_DARK, 1f, flash);
            }
        }

        Draw.reset();
    }

    private static long randomSeed() {
        return ((long)Mathf.random(Integer.MAX_VALUE) << 32) ^ Mathf.random(Integer.MAX_VALUE);
    }

    private static final Color FALLBACK_LIGHT = Color.valueOf("ecb3ff"), FALLBACK_DARK = Color.valueOf("ae16d2");

    private static final Vec2 offset = new Vec2(), frontOffset = new Vec2();

    private static final arc.math.Rand rand = new arc.math.Rand();
    
    private static final class XenoEvolutionUnits {
        static boolean none() {
            return EvolveFactory.unitOriginOf.isEmpty();
        }
    }
}