package crystallize.type.unit.segment;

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
final class SegmentChain {

    private static final float SWEEP_INTERVAL = 120f;

    
    private static final IntMap<SegmentChain> chains = new IntMap<>();
    
    private static final IntMap<SegmentChain> bodyOwner = new IntMap<>();
    private static final ObjectSet<UnitType> bodyTypes = new ObjectSet<>();

    private static boolean hooked;
    private static float sweepTimer;

    final Unit head;
    final SegmentUnitType type;
    final Seq<Unit> bodies = new Seq<>();
    final Seq<Unit> detached = new Seq<>();
    final float originX, originY, originRot;
    final float buffer;
    boolean growing;
    int spawned;

    private SegmentChain(Unit head, SegmentUnitType type) {
        this.head = head;
        this.type = type;
        this.buffer = type.bodyType instanceof SegmentBodyType s ? s.damageBuffer : SegmentBodyType.DEFAULT_BUFFER;
        this.originX = head.x;
        this.originY = head.y;
        this.originRot = head.rotation;
    }
    
    static void install() {
        if(hooked) return;
        hooked = true;

        Events.run(Trigger.update, SegmentChain::updateAll);
        Events.on(EventType.WorldLoadEvent.class, e -> {
            chains.clear();
            bodyOwner.clear();
        });
    }

    static void registerBodyType(UnitType bodyType) {
        bodyTypes.add(bodyType);
    }

    static boolean isBodyType(UnitType type) {
        return bodyTypes.contains(type);
    }
    
    static void ensure(Unit head, SegmentUnitType type) {
        SegmentChain c = chains.get(head.id);

        if(c == null || c.head != head) spawn(head, type);
    }

    private static void spawn(Unit head, SegmentUnitType type) {
        SegmentChain c = new SegmentChain(head, type);
        chains.put(head.id, c);

        if(type.gradualSpawn) {
            c.growing = true;
            return;
        }

        float back = head.rotation + 180f;

        for(int i = 0; i < type.segments; i++) {
            float dist = type.segmentSpacing * (i + 1);
            c.addBody(head.x + Angles.trnsx(back, dist), head.y + Angles.trnsy(back, dist), head.rotation);
        }

        c.refill();
    }

    private static void updateAll() {
        if(!Vars.state.isGame() || Vars.net.client()) return;

        for(SegmentChain c : chains.values().toArray()) {
            if(!c.head.isAdded() || c.head.dead) {
                c.dispose();
                chains.remove(c.head.id);
                continue;
            }

            c.update();
        }

        sweepTimer += Time.delta;

        if(sweepTimer >= SWEEP_INTERVAL) {
            sweepTimer = 0f;
            removeOrphans();
        }
    }
    
    private static void removeOrphans() {
        if(bodyTypes.size == 0) return;

        Seq<Unit> orphans = new Seq<>();
        Groups.unit.each(u -> bodyTypes.contains(u.type) && !bodyOwner.containsKey(u.id), orphans::add);
        orphans.each(Unit::remove);
    }
    
    private void dispose() {
        for(Unit b : allBodies()) {
            bodyOwner.remove(b.id);
            if(!b.isAdded()) continue;

            if(head.dead) b.kill();
            else b.remove();
        }
    }

    private void addBody(float x, float y, float rot) {
        Unit b = type.bodyType.create(head.team);
        b.set(x, y);
        b.rotation = rot;
        b.add();
        bodies.add(b);
        bodyOwner.put(b.id, this);
        spawned++;
    }

    private void update() {
        if(type.reconnectOnLoss) dropLostBodies();
        else detachAfterLoss();

        decayDetached();
        grow();

        float lost = type.immortalBody ? damageTaken() : 0f;

        if(lost > 0f) {
            float unitHealth = Vars.state.rules.unitHealth(head.team);
            head.damagePierce(lost * unitHealth * type.segmentDamageMultiplier);
            if(head.dead) return;
        }

        followHead();
        refill();
    }
    
    private void grow() {
        if(!growing) return;

        while(spawned < type.segments) {
            Unit lead = bodies.isEmpty() ? head : bodies.peek();
            if(Mathf.dst(lead.x, lead.y, originX, originY) < type.segmentSpacing) return;

            addBody(originX, originY, originRot);
            refill();
        }

        growing = false;
    }
    
    private void dropLostBodies() {
        for(int i = bodies.size - 1; i >= 0; i--) {
            Unit b = bodies.get(i);

            if(!b.isAdded() || b.dead) {
                growing = false;
                bodyOwner.remove(b.id);
                bodies.remove(i);
            }
        }
    }
    
    private void detachAfterLoss() {
        int cut = -1;

        for(int i = 0; i < bodies.size; i++) {
            Unit b = bodies.get(i);

            if(!b.isAdded() || b.dead) {
                cut = i;
                break;
            }
        }

        if(cut < 0) return;
        growing = false;

        for(int i = cut; i < bodies.size; i++) {
            Unit b = bodies.get(i);

            if(b.isAdded() && !b.dead) detached.add(b);
            else bodyOwner.remove(b.id);
        }

        bodies.truncate(cut);
    }

    private void decayDetached() {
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
    
    private float damageTaken() {
        float lost = 0f;

        for(Unit b : bodies) {
            float dmg = Math.max(0f, b.maxHealth - b.health);
            if(dmg > 0f) lost += dmg * b.healthMultiplier;
        }

        return lost;
    }
    
    private void followHead() {
        Unit prev = head;
        float spacing = type.segmentSpacing;

        for(Unit b : bodies) {
            float dx = prev.x - b.x, dy = prev.y - b.y;
            float len = Mathf.len(dx, dy);

            if(len > 0.001f) {
                b.set(prev.x - dx / len * spacing, prev.y - dy / len * spacing);
                b.rotation = Mathf.angle(dx, dy);
            }

            b.vel.setZero();
            prev = b;
        }
    }

    private Seq<Unit> allBodies() {
        Seq<Unit> all = new Seq<>(bodies);
        all.addAll(detached);

        return all;
    }
    
    private void refill() {
        if(!type.immortalBody) return;

        for(Unit b : bodies) {
            b.maxHealth = buffer;
            b.health = buffer;
            b.shield = 0f;
        }
    }
}