package crystallize.world.xeno.grow;

import arc.Events;
import arc.graphics.g2d.Draw;
import arc.math.Mathf;
import arc.math.Rand;
import arc.struct.IntFloatMap;
import arc.struct.Seq;
import arc.util.Time;
import crystallize.CrystPlanets;
import crystallize.world.xeno.XenoBlock;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.TargetPriority;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.world.Tile;
import mindustry.world.meta.BlockGroup;
import mindustry.world.meta.BuildVisibility;






public class XenoSpike extends XenoBlock {
    private static final Seq<XenoSpike> all = new Seq<>();
    private static boolean hooked;

    public XenoSpike(String name) {
        super(name);
        solid = false;
        
        targetable = false;
        underBullets = false;
        priority = TargetPriority.under;
        group = BlockGroup.none;
        buildVisibility = BuildVisibility.editorOnly;

        all.add(this);
        if(!hooked) {
            hooked = true;
            Events.run(Trigger.update, XenoSpike::updateAll);
            Events.on(WorldLoadEvent.class, e -> {
                for(XenoSpike s : all) s.spawnTimer = 0f;
            });
        }
    }

    
    
    public float spawnInterval = 10f * 60f;
    
    public int spawnAttempts = 12;
    
    public int spawnPerInterval = 1;
    
    public int maxSpikes = 30;
    
    public float avoidRadius = 8f;

    
    
    public float allowedSpeed = 0.5f;
    public float spikeDamage = 20f;
    
    public float hitCooldown = 30f;
    
    public float hitRange = 4f;
    public boolean hitGround = true;
    public boolean hitAir = false;
    public StatusEffect statusEffect = StatusEffects.none;
    public float statusDuration = 120f;
    public float statusChance = 0f;
    public Effect hitEffect = Fx.hitBulletSmall;

    
    
    public Seq<UnitType> deathUnits = new Seq<>();
    public float deathSpawnChance = 0.3f;

    private float spawnTimer;

    
    
    

    private static void updateAll() {
        if(Vars.net.client() || !Vars.state.isGame() || Vars.state.isPaused() || Vars.state.isEditor()) return;
        if(Vars.state.getPlanet() != CrystPlanets.virelith) return;

        for(int i = 0; i < all.size; i++) all.get(i).growStep();
    }

    private void growStep() {
        if(spawnInterval <= 0f || spawnPerInterval < 1) return;

        spawnTimer += Time.delta;
        if(spawnTimer < spawnInterval) return;
        spawnTimer = 0f;

        Team wave = Vars.state.rules.waveTeam;
        if(wave == null) return;

        int count = wave.data().getBuildings(this).size;
        int placed = 0;

        for(int i = 0; i < spawnAttempts && placed < spawnPerInterval && count + placed < maxSpikes; i++) {
            Tile t = Vars.world.tile(Mathf.random(Vars.world.width() - 1), Mathf.random(Vars.world.height() - 1));
            if(t == null || !canGrowAt(t, wave)) continue;

            t.setNet(this, wave, 0);
            if(t.build != null) placed++;
        }
    }

    
    private boolean canGrowAt(Tile t, Team wave) {
        for(int dx = 0; dx < size; dx++) {
            for(int dy = 0; dy < size; dy++) {
                Tile o = Vars.world.tile(t.x + sizeOffset + dx, t.y + sizeOffset + dy);
                if(o == null || o.build != null || o.block() != Blocks.air) return false;
                if(o.floor().isDeep()) return false;
            }
        }
        if(!canPlaceOn(t, wave, 0)) return false;

        int ir = Mathf.ceil(avoidRadius);
        float r2 = avoidRadius * avoidRadius;
        for(int dx = -ir; dx <= ir; dx++) {
            for(int dy = -ir; dy <= ir; dy++) {
                if(dx * dx + dy * dy > r2) continue;
                Tile o = Vars.world.tile(t.x + dx, t.y + dy);
                if(o != null && o.build != null && o.build.team != wave) return false;
            }
        }
        return true;
    }

    

    public class XenoSpikeBuild extends XenoBuild {
        private final IntFloatMap hitTimes = new IntFloatMap();
        private float scanTimer, kick;
        private float[] cluster;

        private static final int C_STRIDE = 5;

        
        @Override
        public void dying() {}

        @Override
        public void updateTile() {
            super.updateTile();
            kick = Mathf.lerpDelta(kick, 0f, 0.12f);

            scanTimer += Time.delta;
            if(scanTimer < 2f) return;
            scanTimer = 0f;
            scan();
        }

        private void scan() {
            float reach = block.size * Vars.tilesize / 2f + hitRange;

            Groups.unit.intersect(x - reach, y - reach, reach * 2f, reach * 2f, u -> {
                if(u.dead || u.team == team) return;
                if(u.isFlying() ? !hitAir : !hitGround) return;
                if(!u.within(this, reach + u.hitSize / 2f)) return;
                if(u.vel.len() <= allowedSpeed) return;

                float now = Time.time;
                if(now - hitTimes.get(u.id, -99999f) < hitCooldown) return;
                if(hitTimes.size > 48) hitTimes.clear();
                hitTimes.put(u.id, now);

                hit(u);
            });
        }

        private void hit(Unit u) {
            kick = 1f;
            if(hitEffect != null) hitEffect.at(u.x, u.y);

            if(Vars.net.client()) return;
            u.damage(spikeDamage);
            if(statusEffect != null && statusEffect != StatusEffects.none && Mathf.chance(statusChance)) {
                u.apply(statusEffect, statusDuration);
            }
        }

        @Override
        public void killed() {
            super.killed();
            if(Vars.net.client() || deathUnits.isEmpty() || !Mathf.chance(deathSpawnChance)) return;

            UnitType type = deathUnits.random();
            if(type != null) type.spawn(team, x, y);
        }

        private void buildCluster() {
            Rand r = new Rand(tile.pos() * 131L + 7L);
            int count = 2 + block.size * block.size * 2;
            float spread = block.size * Vars.tilesize / 2f * 0.75f;

            Seq<float[]> list = new Seq<>(count);
            for(int i = 0; i < count; i++) {
                list.add(new float[]{
                    (r.nextFloat() * 2f - 1f) * spread,                     
                    (r.nextFloat() * 2f - 1f) * spread,                     
                    Vars.tilesize * (0.7f + r.nextFloat() * 0.9f),          
                    Vars.tilesize * (0.16f + r.nextFloat() * 0.18f),        
                    0f                                                      
                });
                float[] sp = list.peek();
                sp[4] = (r.nextFloat() * 2f - 1f) * sp[2] * 0.2f;
            }
            list.sort((a, b) -> Float.compare(b[1], a[1]));

            cluster = new float[count * C_STRIDE];
            for(int i = 0; i < count; i++) System.arraycopy(list.get(i), 0, cluster, i * C_STRIDE, C_STRIDE);
        }

        @Override
        public void draw() {
            if(drawSpawn()) return;
            if(cluster == null) buildCluster();

            float pz = Draw.z();
            Draw.z(Layer.blockOver);
            Drawf.shadow(x, y, block.size * Vars.tilesize * 0.9f, 0.45f);

            float ext = 1f + 0.3f * kick;
            for(int i = 0; i < cluster.length; i += C_STRIDE) {
                drawSpike(x + cluster[i], y + cluster[i + 1], cluster[i + 2] * ext, cluster[i + 3], cluster[i + 4] * ext);
            }

            Draw.z(pz);
            Draw.reset();
        }
    }
}
