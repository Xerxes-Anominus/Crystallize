package crystallize.type.unit;

import arc.Events;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.IntMap;
import arc.struct.ObjectSet;
import arc.struct.Seq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.game.EventType.Trigger;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.type.UnitType;

public class SegmentUnitType extends XenoUnitType {
    public UnitType bodyType;
    public int segments = 6;
    public float segmentSpacing = 12f;
    public float segmentDamageMultiplier = 0.5f;

    private static final float DEFAULT_BUFFER = 100000f;

    private static final IntMap<Chain> chains = new IntMap<>();
    private static final IntMap<Chain> bodyOwner = new IntMap<>();
    private static final ObjectSet<UnitType> bodyTypes = new ObjectSet<>();
    private static boolean hooked;
    private static float sweepTimer;

    public SegmentUnitType(String name) {
        super(name);
        if(!hooked) {
            hooked = true;
            Events.run(Trigger.update, SegmentUnitType::updateAll);
            Events.on(EventType.WorldLoadEvent.class, e -> {
                chains.clear();
                bodyOwner.clear();
            });
        }
    }

    @Override
    public void init() {
        super.init();
        if(bodyType != null) bodyTypes.add(bodyType);
    }

    @Override
    public void update(Unit unit) {
        super.update(unit);
        if(Vars.net.client() || bodyType == null || segments <= 0 || unit.dead) return;

        Chain c = chains.get(unit.id);
        if(c == null || c.head != unit) spawnChain(unit);
    }

    protected void spawnChain(Unit head) {
        Chain c = new Chain(head, this);
        float back = head.rotation + 180f;
        for(int i = 0; i < segments; i++) {
            Unit b = bodyType.create(head.team);
            float d = segmentSpacing * (i + 1);
            b.set(head.x + Angles.trnsx(back, d), head.y + Angles.trnsy(back, d));
            b.rotation = head.rotation;
            b.add();
            c.bodies.add(b);
            bodyOwner.put(b.id, c);
        }
        chains.put(head.id, c);
        c.refill();
    }

    private static void updateAll() {
        if(!Vars.state.isGame() || Vars.net.client()) return;

        for(Chain c : chains.values().toArray()) {
            if(!c.head.isAdded() || c.head.dead) {
                for(Unit b : c.bodies) {
                    bodyOwner.remove(b.id);
                    if(!b.isAdded()) continue;
                    if(c.head.dead) b.kill(); else b.remove();
                }
                chains.remove(c.head.id);
                continue;
            }
            c.update();
        }
        
        sweepTimer += Time.delta;
        if(sweepTimer >= 120f) {
            sweepTimer = 0f;
            if(bodyTypes.size > 0) {
                Seq<Unit> orphans = new Seq<>();
                Groups.unit.each(u -> bodyTypes.contains(u.type) && !bodyOwner.containsKey(u.id), orphans::add);
                orphans.each(Unit::remove);
            }
        }
    }

    private static class Chain {
        final Unit head;
        final SegmentUnitType type;
        final Seq<Unit> bodies = new Seq<>();
        final float buffer;

        Chain(Unit head, SegmentUnitType type) {
            this.head = head;
            this.type = type;
            this.buffer = type.bodyType instanceof SegmentBodyType s ? s.damageBuffer : DEFAULT_BUFFER;
        }

        void update() {
            float lost = 0f;
            for(Unit b : bodies) {
                if(!b.isAdded() || b.dead) {
                    head.kill();
                    return;
                }
                float dmg = Math.max(0f, b.maxHealth - b.health);
                
                if(dmg > 0f) lost += dmg * b.healthMultiplier;
            }
            if(lost > 0f) {
                float uh = Vars.state.rules.unitHealth(head.team);
                head.damagePierce(lost * uh * type.segmentDamageMultiplier);
                if(head.dead) return;
            }
            
            Unit prev = head;
            float s = type.segmentSpacing;
            for(Unit b : bodies) {
                float dx = prev.x - b.x, dy = prev.y - b.y;
                float len = Mathf.len(dx, dy);
                if(len > 0.001f) {
                    b.set(prev.x - dx / len * s, prev.y - dy / len * s);
                    b.rotation = Mathf.angle(dx, dy);
                }
                b.vel.setZero();
                prev = b;
            }
            
            refill();
        }

        void refill() {
            for(Unit b : bodies) {
                b.maxHealth = buffer;
                b.health = buffer;
                b.shield = 0f;
            }
        }
    }
}