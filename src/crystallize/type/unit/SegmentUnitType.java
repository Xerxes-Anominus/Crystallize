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
    public boolean immortalBody = true;
    public boolean reconnectOnLoss = true;
    public boolean gradualSpawn = true;
    public float detachedDecay = 0.1f;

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
        chains.put(head.id, c);

        if(gradualSpawn) {
            c.growing = true;
            return;
        }

        float back = head.rotation + 180f;
        for(int i = 0; i < segments; i++) {
            c.addBody(head.x + Angles.trnsx(back, segmentSpacing * (i + 1)),
                      head.y + Angles.trnsy(back, segmentSpacing * (i + 1)), head.rotation);
        }
        c.refill();
    }

    private static void updateAll() {
        if(!Vars.state.isGame() || Vars.net.client()) return;

        for(Chain c : chains.values().toArray()) {
            if(!c.head.isAdded() || c.head.dead) {
                for(Unit b : c.allBodies()) {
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
        final Seq<Unit> detached = new Seq<>();
        final float originX, originY, originRot;
        boolean growing;
        int spawned;
        final float buffer;

        Chain(Unit head, SegmentUnitType type) {
            this.head = head;
            this.type = type;
            this.buffer = type.bodyType instanceof SegmentBodyType s ? s.damageBuffer : DEFAULT_BUFFER;
            this.originX = head.x;
            this.originY = head.y;
            this.originRot = head.rotation;
        }

        void addBody(float x, float y, float rot) {
            Unit b = type.bodyType.create(head.team);
            b.set(x, y);
            b.rotation = rot;
            b.add();
            bodies.add(b);
            bodyOwner.put(b.id, this);
            spawned++;
        }
        
        void grow() {
            if(!growing) return;
            while(spawned < type.segments) {
                Unit lead = bodies.isEmpty() ? head : bodies.peek();
                if(Mathf.dst(lead.x, lead.y, originX, originY) < type.segmentSpacing) return;
                addBody(originX, originY, originRot);
                refill();
            }
            growing = false;
        }

        void update() {
            float lost = 0f;
            if(type.reconnectOnLoss) {
                for(int i = bodies.size - 1; i >= 0; i--) {
                    Unit b = bodies.get(i);
                    if(!b.isAdded() || b.dead) {
                        growing = false;
                        bodyOwner.remove(b.id);
                        bodies.remove(i);
                    }
                }
            } else {
                int cut = -1;
                for(int i = 0; i < bodies.size; i++) {
                    Unit b = bodies.get(i);
                    if(!b.isAdded() || b.dead) {
                        cut = i;
                        break;
                    }
                }
                if(cut >= 0) {
                    growing = false;
                    for(int i = cut; i < bodies.size; i++) {
                        Unit b = bodies.get(i);
                        if(b.isAdded() && !b.dead) detached.add(b);
                        else bodyOwner.remove(b.id);
                    }
                    bodies.truncate(cut);
                }
            }
            decayDetached();
            grow();

            if(!type.immortalBody) lost = 0f;
            else for(Unit b : bodies) {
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

        Seq<Unit> allBodies() {
            Seq<Unit> all = new Seq<>(bodies);
            all.addAll(detached);
            return all;
        }

        void decayDetached() {
            if(detached.isEmpty()) return;
            float rate = type.detachedDecay * Time.delta / 60f;
            for(int i = detached.size - 1; i >= 0; i--) {
                Unit b = detached.get(i);
                if(!b.isAdded() || b.dead) {
                    bodyOwner.remove(b.id);
                    detached.remove(i);
                    continue;
                }
                b.vel.setZero();
                b.health -= b.maxHealth * rate;
                if(b.health <= 0f) b.kill();
            }
        }

        void refill() {
            if(!type.immortalBody) return;
            for(Unit b : bodies) {
                b.maxHealth = buffer;
                b.health = buffer;
                b.shield = 0f;
            }
        }
    }
}