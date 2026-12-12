package crystallize.world.xeno.env;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.IntFloatMap;
import arc.struct.Seq;
import arc.util.Time;
import crystallize.content.CrystPlanets;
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
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.world.Tile;
import mindustry.world.meta.BlockGroup;
import mindustry.world.meta.BuildVisibility;

public class XenoSpike extends XenoBlock {
    private static final int VARIANTS = 3;
    
    private static final Seq<XenoSpike> all = new Seq<>();
    private static boolean hooked;
    
    public boolean autoSpawn = true;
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
    private TextureRegion[] regions = {};

    public XenoSpike(String name) {
        super(name);
        solid = false;
        targetable = false;
        underBullets = false;
        priority = TargetPriority.under;
        group = BlockGroup.none;
        buildVisibility = BuildVisibility.editorOnly;
        crystalSpawn = false;
        all.add(this);

        if(!hooked) {
            hooked = true;
            Events.run(Trigger.update, XenoSpike::updateAll);
            Events.on(WorldLoadEvent.class, e -> {
                for(XenoSpike s : all) s.spawnTimer = 0f;
            });
        }
    }

    @Override
    public void load() {
        super.load();
        regions = new TextureRegion[VARIANTS];
        
        for(int i = 0; i < VARIANTS; i++) {
            String n = name + "-v" + (i + 1);
            regions[i] = Core.atlas.has(n) ? Core.atlas.find(n) : region;
        }
    }

    private static void updateAll() {
        if(Vars.net.client() || !Vars.state.isGame() || Vars.state.isPaused() || Vars.state.isEditor()) return;
        if(Vars.state.getPlanet() != CrystPlanets.virelith) return;

        for(int i = 0; i < all.size; i++) all.get(i).growStep();
    }

    private void growStep() {
        if(!autoSpawn || spawnInterval <= 0f || spawnPerInterval < 1) return;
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
        if(!areaFree(t)) return false;
        if(!canPlaceOn(t, wave, 0)) return false;

        return !foreignBuildingNear(t, wave);
    }
    
    private boolean areaFree(Tile t) {
        for(int dx = 0; dx < size; dx++) {
            for(int dy = 0; dy < size; dy++) {
                Tile o = Vars.world.tile(t.x + sizeOffset + dx, t.y + sizeOffset + dy);

                if(o == null || o.build != null || o.block() != Blocks.air) return false;
                if(o.floor().isDeep()) return false;
            }
        }

        return true;
    }

    private boolean foreignBuildingNear(Tile t, Team wave) {
        int ir = Mathf.ceil(avoidRadius);
        float r2 = avoidRadius * avoidRadius;

        for(int dx = -ir; dx <= ir; dx++) {
            for(int dy = -ir; dy <= ir; dy++) {
                if(dx * dx + dy * dy > r2) continue;
                Tile o = Vars.world.tile(t.x + dx, t.y + dy);
                if(o != null && o.build != null && o.build.team != wave) return true;
            }
        }

        return false;
    }

    public class XenoSpikeBuild extends XenoBuild {
        private final IntFloatMap hitTimes = new IntFloatMap();

        private float scanTimer, kick;
        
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

        @Override
        public void draw() {
            if(drawSpawn()) return;
            TextureRegion r = regions[Mathf.randomSeed(tile.pos(), 0, regions.length - 1)];
            float s = block.size * Vars.tilesize;
            float k = 1f + 0.18f * kick;

            if(kick > 0.02f) Draw.mixcol(Color.white, kick * 0.5f);
            Draw.rect(r, x, y + s * (k - 1f) / 2f, s, s * k);
            Draw.mixcol();
        }
    }
}