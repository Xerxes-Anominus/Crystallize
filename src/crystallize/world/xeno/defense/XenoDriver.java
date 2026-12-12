package crystallize.world.xeno.defense;

import arc.audio.Sound;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.struct.IntSeq;
import arc.struct.Seq;
import arc.util.Nullable;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import crystallize.type.unit.XenoCrystalType;
import crystallize.type.unit.burrow.BurrowUnitType;
import crystallize.type.unit.segment.SegmentUnitType;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.core.World;
import mindustry.entities.Damage;
import mindustry.entities.Effect;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.gen.WaterMovec;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.unit.MissileUnitType;
import mindustry.world.Tile;
import mindustry.world.blocks.payloads.Payload;
import mindustry.world.blocks.payloads.UnitPayload;

public class XenoDriver extends XenoTurret {
    private static final int CMD_GRAB = 0, CMD_LAUNCH = 1, CMD_RELEASE = 2;
    private static final int LANDING_SEARCH = 12;
    
    public float grabRange = 64f;
    public float grabTime = 20f;
    public float minGrabHealth = 0.5f;
    public float maxHoldTime = 120f;
    
    public float damagePerHealth = 0.5f;
    public float baseImpactRadius = 16f;
    public float impactRadiusPerSize = 2f;
    
    public float healthCost = 0.5f;
    public float stunTime = 60f;
    
    public float launchSpeed = 5f;
    public float minFlightTime = 30f;
    public float arcHeight = 48f;
    public Effect impactEffect = Fx.massiveExplosion;
    public Sound impactSound = Sounds.explosion;

    public XenoDriver(String name) {
        super(name);
        targetAir = false;
        maxRange = 240f;
        reload = 180f;
        rotateSpeed = 4f;
        recoil = 4f;
        
        shootType = new BulletType();

        config(IntSeq.class, (XenoDriverBuild build, IntSeq data) -> build.driverCommand(data));
    }

    @Override
    protected boolean needsShootType() {
        return false;
    }

    @Override
    public void init() {
        minGrabHealth = Math.max(minGrabHealth, healthCost);
        super.init();
        clipSize = Math.max(clipSize, (maxRange + arcHeight) * 2f + 96f);
    }
    
    public boolean canGrab(Unit u, Team team) {
        if(u == null || u.team != team || !u.isAdded() || u.dead) return false;
        if(u.health <= u.maxHealth * minGrabHealth) return false;
        
        if(u.isPlayer() || u.spawnedByCore || !u.type.allowedInPayloads) return false;
        if(u.type instanceof MissileUnitType || u instanceof WaterMovec) return false;
        
        if(SegmentUnitType.isSegmentPart(u.type) || u.type instanceof XenoCrystalType) return false;
        
        return !(u.type instanceof BurrowUnitType b && (b.isBurrowed(u) || b.isTransitioning(u)));
    }
    
    private static boolean isLastEnemy(Team team) {
        var rules = Vars.state.rules;

        return team == rules.waveTeam && rules.waves && rules.winWave > 0 && Vars.state.wave >= rules.winWave
            && Groups.unit.count(u -> u.team == team && u.isEnemy()) <= 1;
    }
    
    protected static class Flight {
        UnitPayload payload;
        float fromX, fromY, toX, toY;
        
        float homeX, homeY;
        float time, duration, damage, radius;

        float fin() {
            return Mathf.clamp(time / duration);
        }

        float x() {
            return Mathf.lerp(fromX, toX, fin());
        }

        float y() {
            return Mathf.lerp(fromY, toY, fin());
        }
    }

    public class XenoDriverBuild extends XenoTurretBuild {
        public @Nullable UnitPayload held;
        public final Seq<Flight> flights = new Seq<>();

        private float grabX, grabY, grabProgress, idleTime;
        private final Vec2 aim = new Vec2();

        @Override
        protected void findTarget() {
            Building b = Units.findEnemyTile(team, x, y, maxRange, other -> targetGround && inRange(other));

            if(b != null) {
                target = b;
                return;
            }

            target = Units.closestEnemy(team, x, y, maxRange,
                u -> !u.dead() && u.checkTarget(targetAir, targetGround) && inRange(u));
        }

        @Override
        public void updateTile() {
            dying();
            
            if(!isValid()) return;

            curRecoil = Mathf.lerpDelta(curRecoil, 0f, restitution);
            heat = Mathf.approachDelta(heat, 0f, 1f / cooldownTime);
            recoilOffset.trns(turretRotation, -curRecoil);

            updateFlights();
            if(!isValid()) return;

            if(reloadCounter < reload) reloadCounter += delta();
            retargetCounter += delta();

            if(!validateTarget()) target = null;
            
            if(retargetCounter >= retargetTime) {
                retargetCounter = 0f;
                findTarget();
            }

            shootWarmup = Mathf.approachDelta(shootWarmup, held != null ? 1f : 0f, shootWarmupSpeed);

            if(held != null) updateHeld();
            else if(target != null && reloadCounter >= reload) tryGrab();
        }

        private void tryGrab() {
            if(Vars.net.client() || isLastEnemy(team)) return;
            Unit ally = Units.closest(team, x, y, grabRange, u -> canGrab(u, team));

            if(ally != null) configureAny(IntSeq.with(CMD_GRAB, ally.id));
        }

        private void updateHeld() {
            grabProgress = Mathf.approachDelta(grabProgress, 1f, 1f / grabTime);

            if(target == null) {
                idleTime += Time.delta;
                if(!Vars.net.client() && idleTime >= maxHoldTime) configureAny(IntSeq.with(CMD_RELEASE));
                return;
            }

            idleTime = 0f;
            float angle = angleTo(target);
            turretRotation = Angles.moveToward(turretRotation, angle, rotateSpeed * delta());

            if(Vars.net.client() || grabProgress < 1f || !Angles.within(turretRotation, angle, shootCone)) return;
            aim.set(target.x(), target.y());
            
            if(target instanceof Unit u) {
                float t = flightTime(aim.x, aim.y);
                aim.add(u.vel.x * t, u.vel.y * t);
            }

            configureAny(IntSeq.with(CMD_LAUNCH, Float.floatToIntBits(aim.x), Float.floatToIntBits(aim.y)));
        }

        private float flightTime(float tx, float ty) {
            return Math.max(minFlightTime, Mathf.dst(x, y, tx, ty) / launchSpeed);
        }

        private void updateFlights() {
            for(int i = flights.size - 1; i >= 0; i--) {
                if(i >= flights.size) continue;
                Flight f = flights.get(i);
                f.time += Time.delta;

                if(f.time < f.duration) continue;
                flights.remove(i);
                impact(f, f.toX, f.toY);
            }
        }
        
        protected void driverCommand(IntSeq data) {
            if(data.size == 0) return;
            int type = data.get(0);

            if(type == CMD_GRAB && data.size >= 2) grabUnit(Groups.unit.getByID(data.get(1)));
            else if(type == CMD_LAUNCH && data.size >= 3) throwUnit(Float.intBitsToFloat(data.get(1)), Float.intBitsToFloat(data.get(2)));
            else if(type == CMD_RELEASE) releaseHeld();
        }

        private void grabUnit(Unit u) {
            if(held != null || u == null) return;
            
            if(!Vars.net.client() && (!canGrab(u, team) || !u.within(this, grabRange + u.hitSize))) return;

            grabX = u.x;
            grabY = u.y;
            grabProgress = 0f;
            idleTime = 0f;
            u.remove();
            
            if(Vars.net.client()) Vars.netClient.clearRemovedEntity(u.id);
            held = new UnitPayload(u);
            Fx.unitPickup.at(grabX, grabY);
        }

        private void throwUnit(float tx, float ty) {
            if(held == null) return;
            if(!Vars.net.client() && Mathf.dst(x, y, tx, ty) > maxRange * 1.5f) return;

            Flight f = new Flight();
            f.payload = held;
            f.fromX = x + Angles.trnsx(turretRotation, shootY);
            f.fromY = y + Angles.trnsy(turretRotation, shootY);
            f.toX = tx;
            f.toY = ty;
            f.homeX = grabX;
            f.homeY = grabY;
            f.duration = flightTime(tx, ty);
            f.damage = held.unit.health * damagePerHealth;
            f.radius = baseImpactRadius + held.unit.hitSize * impactRadiusPerSize;
            flights.add(f);

            held = null;
            reloadCounter = 0f;
            curRecoil = recoil;
            heat = 1f;
            shootEffect.at(f.fromX, f.fromY, turretRotation);
            shootSound.at(f.fromX, f.fromY, Mathf.random(0.9f, 1.1f));
        }
        
        private void releaseHeld() {
            if(held == null) return;
            Unit u = held.unit;
            held = null;
            idleTime = 0f;
            reloadCounter = 0f;
            Fx.unitDrop.at(grabX, grabY);

            if(Vars.net.client()) return;
            placeSafely(u, grabX, grabY, grabX, grabY);
            returnToWorld(u);
        }
        
        private void impact(Flight f, float ix, float iy) {
            impactEffect.at(ix, iy);
            impactSound.at(ix, iy);
            Fx.dynamicExplosion.at(ix, iy, f.radius / 16f);
            Effect.shake(Math.min(8f, f.radius / 12f), 16f, ix, iy);

            if(Vars.net.client()) return;
            
            Damage.damage(team, ix, iy, f.radius, f.damage, true, targetAir, true);

            Unit u = f.payload.unit;
            placeSafely(u, ix, iy, f.homeX, f.homeY);
            u.health = Math.max(1f, u.health - u.maxHealth * healthCost);
            u.apply(StatusEffects.unmoving, stunTime);
            u.apply(StatusEffects.disarmed, stunTime);
            returnToWorld(u);
        }
        
        private void placeSafely(Unit u, float px, float py, float fallbackX, float fallbackY) {
            if(!u.type.flying) u.elevation = 0f;
            var solid = u.solidity();

            if(solid == null) {
                u.set(px, py);
                return;
            }

            int cx = World.toTile(px), cy = World.toTile(py);

            for(int r = 0; r <= LANDING_SEARCH; r++) {
                for(int dx = -r; dx <= r; dx++) {
                    for(int dy = -r; dy <= r; dy++) {
                        if(Math.max(Math.abs(dx), Math.abs(dy)) != r) continue;
                        Tile t = Vars.world.tile(cx + dx, cy + dy);

                        if(t == null || t.floor().isDeep() || solid.solid(t.x, t.y)) continue;

                        if(r == 0) u.set(px, py);
                        else u.set(t.worldx(), t.worldy());
                        return;
                    }
                }
            }

            u.set(fallbackX, fallbackY);
        }

        private void returnToWorld(Unit u) {
            u.vel.setZero();
            u.add();
            Units.notifyUnitSpawn(u);
        }

        @Override
        public void onRemoved() {
            if(Vars.state.isGame() && !Vars.world.isGenerating()) {
                releaseHeld();

                while(!flights.isEmpty()) {
                    Flight f = flights.pop();
                    impact(f, f.x(), f.y());
                }
            }

            super.onRemoved();
        }

        @Override
        public void draw() {
            super.draw();

            if(held != null) {
                float mx = x + Angles.trnsx(turretRotation, shootY - curRecoil);
                float my = y + Angles.trnsy(turretRotation, shootY - curRecoil);
                drawCarried(held.unit, Mathf.lerp(grabX, mx, grabProgress), Mathf.lerp(grabY, my, grabProgress),
                    turretRotation, 0f, Layer.turret + 1f);
            }

            for(Flight f : flights) {
                float height = Mathf.sin(f.fin() * Mathf.PI) * arcHeight;
                drawCarried(f.payload.unit, f.x(), f.y(), Angles.angle(f.fromX, f.fromY, f.toX, f.toY), height,
                    Layer.flyingUnit + 1f);
                
                Draw.z(Layer.bullet);
                Lines.stroke(1.5f, team.color);
                Lines.circle(f.toX, f.toY, f.radius * f.fin());
                Draw.reset();
            }
        }

        private void drawCarried(Unit u, float ux, float uy, float rot, float height, float layer) {
            TextureRegion region = u.type.fullIcon;
            float scale = 1f + height / 128f;
            float w = region.width * Draw.scl * scale, h = region.height * Draw.scl * scale;

            if(height > 0f) {
                Draw.z(Layer.flyingUnit - 1f);
                Draw.color(Pal.shadow);
                Draw.rect(region, ux - height * 0.4f, uy - height * 0.4f, w, h, rot - 90f);
                Draw.color();
            }

            Draw.z(layer);
            Draw.rect(region, ux, uy + height, w, h, rot - 90f);
            Draw.reset();
        }

        @Override
        public void drawSelect() {
            super.drawSelect();
            Drawf.dashCircle(x, y, grabRange, Pal.accent);
            Drawf.dashCircle(x, y, maxRange, team.color);
        }

        @Override
        public void write(Writes w) {
            super.write(w);
            w.f(reloadCounter);
            w.f(grabX);
            w.f(grabY);
            Payload.write(held, w);
            w.b(flights.size);

            for(Flight f : flights) {
                Payload.write(f.payload, w);
                w.f(f.fromX);
                w.f(f.fromY);
                w.f(f.toX);
                w.f(f.toY);
                w.f(f.homeX);
                w.f(f.homeY);
                w.f(f.time);
                w.f(f.duration);
                w.f(f.damage);
                w.f(f.radius);
            }
        }

        @Override
        public void read(Reads r, byte revision) {
            super.read(r, revision);
            reloadCounter = r.f();
            grabX = r.f();
            grabY = r.f();
            held = Payload.read(r);
            grabProgress = held == null ? 0f : 1f;
            flights.clear();
            int count = r.ub();

            for(int i = 0; i < count; i++) {
                Flight f = new Flight();
                f.payload = Payload.read(r);
                f.fromX = r.f();
                f.fromY = r.f();
                f.toX = r.f();
                f.toY = r.f();
                f.homeX = r.f();
                f.homeY = r.f();
                f.time = r.f();
                f.duration = r.f();
                f.damage = r.f();
                f.radius = r.f();

                if(f.payload != null) flights.add(f);
            }
        }
    }
}