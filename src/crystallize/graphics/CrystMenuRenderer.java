package crystallize.graphics;

import arc.Core;
import arc.graphics.Camera;
import arc.graphics.Color;
import arc.graphics.g2d.Batch;
import arc.graphics.g2d.CacheBatch;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.SpriteCache;
import arc.graphics.gl.FrameBuffer;
import arc.math.Angles;
import arc.math.Mat;
import arc.math.Mathf;
import arc.scene.ui.layout.Scl;
import arc.struct.Seq;
import arc.util.Disposable;
import arc.util.Log;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.noise.Simplex;
import mindustry.content.Blocks;
import mindustry.content.UnitTypes;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.units.WeaponMount;
import mindustry.game.Team;
import mindustry.gen.Mechc;
import mindustry.gen.Tankc;
import mindustry.gen.Unit;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.world.Block;
import mindustry.world.CachedTile;
import mindustry.world.Tile;
import mindustry.world.Tiles;

import static mindustry.Vars.*;

public class CrystMenuRenderer implements Disposable {
    private final int width = !mobile ? 100 : 60, height = !mobile ? 50 : 40;

    private final MenuConfig cfg;
    private final Camera camera = new Camera();
    private final Mat mat = new Mat();
    private FrameBuffer shadows;
    private CacheBatch batch;
    private int cacheFloor, cacheWall;
    
    private final Seq<Soldier> soldiers = new Seq<>();
    private final Seq<Shot> shots = new Seq<>();
    private final Seq<Puff> puffs = new Seq<>();
    private final Seq<UnitType> typesA = new Seq<>(), typesB = new Seq<>();
    private float[] laneY;
    private float[][] spawnTimer;
    private boolean battle;

    public CrystMenuRenderer(MenuConfig cfg) {
        this.cfg = cfg;
        Time.mark();
        generate();
        cache();
        initBattle();
        Log.debug("[Crystallize] Time to generate menu: @", Time.elapsed());
    }

    private boolean inLane(int y) {
        if(laneY == null) return false;
        for(float ly : laneY) if(Math.abs(y + 0.5f - ly / tilesize) <= cfg.laneWidth / 2f) return true;
        return false;
    }

    private void generate() {
        if(cfg.battle) {
            laneY = new float[cfg.lanes];
            for(int i = 0; i < cfg.lanes; i++) laneY[i] = height * (i + 1f) / (cfg.lanes + 1f) * tilesize;
        }

        world.setGenerating(true);

        Tiles tiles = world.resize(width, height);
        shadows = new FrameBuffer(width, height);

        int offset = Mathf.random(100000);
        int s1 = offset, s2 = offset + 1, s3 = offset + 2;

        Block[] main = cfg.primary.random();
        Block[] sec = cfg.secondary.random();

        Block ore1 = cfg.ores.random();
        Block ore2 = cfg.ores.size > 1 ? cfg.ores.select(o -> o != ore1).random() : ore1;

        double tr1 = Mathf.random(0.65f, 0.85f);
        double tr2 = Mathf.random(0.65f, 0.85f);

        for(int x = 0; x < width; x++) {
            for(int y = 0; y < height; y++) {
                Block floor = main[0];
                Block ore = Blocks.air;
                Block wall = Blocks.air;

                if(Simplex.noise2d(s1, 3, 0.5, 1 / 20.0, x, y) > 0.5) {
                    wall = main[1];
                }

                if(Simplex.noise2d(s3, 3, 0.5, 1 / 20.0, x, y) > 0.5) {
                    floor = sec[0];
                    if(wall != Blocks.air) wall = sec[1];
                }

                if(Simplex.noise2d(s2, 3, 0.3, 1 / 30.0, x, y) > tr1) ore = ore1;
                if(Simplex.noise2d(s2, 2, 0.2, 1 / 15.0, x, y + 99999) > tr2) ore = ore2;

                if(inLane(y)) {
                    wall = Blocks.air;
                    if(cfg.roadFloor != null) {
                        floor = cfg.roadFloor;
                        ore = Blocks.air;
                    }
                }

                Tile tile;
                tiles.set(x, y, (tile = new CachedTile()));
                tile.x = (short)x;
                tile.y = (short)y;
                tile.setFloor(floor.asFloor());
                tile.setBlock(wall);
                tile.setOverlay(ore);
            }
        }

        world.setGenerating(false);
    }

    private void cache() {
        Draw.proj().setOrtho(0, 0, shadows.getWidth(), shadows.getHeight());
        shadows.begin(Color.clear);
        Draw.color(Color.black);
        for(Tile tile : world.tiles) {
            if(tile.block() != Blocks.air) Fill.rect(tile.x + 0.5f, tile.y + 0.5f, 1, 1);
        }
        Draw.color();
        shadows.end();

        Batch prev = Core.batch;
        Core.batch = batch = new CacheBatch(new SpriteCache(width * height * 6, false));

        batch.beginCache();
        for(Tile tile : world.tiles) tile.floor().drawBase(tile);
        for(Tile tile : world.tiles) tile.overlay().drawBase(tile);
        cacheFloor = batch.endCache();

        batch.beginCache();
        for(Tile tile : world.tiles) tile.block().drawBase(tile);
        cacheWall = batch.endCache();

        Core.batch = prev;
    }

    private void initBattle() {
        battle = cfg.battle;
        if(!battle) return;
        
        for(UnitType t : cfg.unitsA) if(t.sample != null && Core.atlas.isFound(t.region)) typesA.add(t);
        for(UnitType t : cfg.unitsB) if(t.sample != null && Core.atlas.isFound(t.region)) typesB.add(t);
        if(typesA.isEmpty()) typesA.add(UnitTypes.dagger);
        if(typesB.isEmpty()) typesB.add(UnitTypes.dagger);

        spawnTimer = new float[laneY.length][2];
        for(int i = 0; i < laneY.length; i++) {
            spawnTimer[i][0] = Mathf.random(0f, 90f);
            spawnTimer[i][1] = Mathf.random(0f, 90f);
        }
    }

    public void render() {
        float delta = Math.min(Time.delta, 3f);

        float scaling = Math.max(Scl.scl(4f), Math.max(Core.graphics.getWidth() / ((width - 1f) * tilesize), Core.graphics.getHeight() / ((height - 1f) * tilesize)));
        camera.position.set(width * tilesize / 2f, height * tilesize / 2f);
        camera.resize(Core.graphics.getWidth() / scaling, Core.graphics.getHeight() / scaling);

        if(battle) update(delta);

        mat.set(Draw.proj());
        Draw.flush();
        Draw.proj(camera);
        batch.setProjection(camera.mat);
        batch.beginDraw();
        batch.drawCache(cacheFloor);
        batch.endDraw();
        Draw.color();
        Draw.rect(Draw.wrap(shadows.getTexture()),
        width * tilesize / 2f - 4f, height * tilesize / 2f - 4f,
        width * tilesize, -height * tilesize);
        Draw.flush();
        batch.beginDraw();
        batch.drawCache(cacheWall);
        batch.endDraw();

        if(battle) drawBattle();

        Draw.proj(mat);
        Draw.color(0f, 0f, 0f, cfg.darkness);
        Fill.crect(0, 0, Core.graphics.getWidth(), Core.graphics.getHeight());
        Draw.color();
    }

    private static class Soldier {
        UnitType type;
        Team team;
        int lane, side;
        float dir;
        float x, y, rot, baseRot, walk;
        float hp;
        float range, damage, reload, bulletSpeed, bulletSize;
        int burst;
        float cooldown, recoil;
        boolean dead;
    }

    private static class Shot {
        float x, y, vx, vy, tx, ty, damage, size, life;
        Soldier target;
        Color color;
    }

    private static class Puff {
        float x, y, vx, vy, life, maxLife, size;
        int kind;
        Color color = new Color();
    }

    private float leftEdge() {
        return camera.width > 0 ? camera.position.x - camera.width / 2f : 0f;
    }

    private float rightEdge() {
        return camera.width > 0 ? camera.position.x + camera.width / 2f : width * tilesize;
    }

    private void update(float delta) {
        for(int lane = 0; lane < laneY.length; lane++) {
            for(int side = 0; side < 2; side++) {
                spawnTimer[lane][side] -= delta;
                if(spawnTimer[lane][side] > 0f) continue;
                spawnTimer[lane][side] = cfg.spawnInterval * 60f * Mathf.random(0.7f, 1.3f);
                int alive = 0;
                for(Soldier s : soldiers) if(s.lane == lane && s.side == side) alive++;
                if(alive < cfg.maxPerSide) spawn(lane, side);
            }
        }
        
        for(Soldier s : soldiers) {
            s.recoil = Math.max(0f, s.recoil - 0.08f * delta);

            Soldier target = null;
            float best = s.range;
            for(Soldier o : soldiers) {
                if(o.dead || o.lane != s.lane || o.side == s.side) continue;
                if((o.x - s.x) * s.dir < -6f) continue;
                float d = Mathf.dst(o.x, o.y, s.x, s.y);
                if(d < best) {
                    best = d;
                    target = o;
                }
            }

            if(target != null) {
                float ang = Angles.angle(s.x, s.y, target.x, target.y);
                s.rot = Angles.moveToward(s.rot, ang, 14f * delta);
                s.cooldown -= delta;
                if(s.cooldown <= 0f && Angles.within(s.rot, ang, 12f)) {
                    fire(s, target);
                    s.cooldown = s.reload;
                }
            }else{
                float speed = Math.min(s.type.speed, s.type.flying ? 1.2f : 3f) * cfg.speedScale;
                s.x += s.dir * speed * delta;
                s.walk += speed * delta;
                float want = s.dir > 0 ? 0f : 180f;
                s.rot = Angles.moveToward(s.rot, want, 10f * delta);
            }
            s.baseRot = s.dir > 0 ? 0f : 180f;
        }
        
        float l = leftEdge() - 48f, r = rightEdge() + 48f;
        soldiers.removeAll(s -> s.dead || s.x < l || s.x > r);
        
        for(Shot sh : shots) {
            float step = Mathf.len(sh.vx, sh.vy) * delta;
            sh.x += sh.vx * delta;
            sh.y += sh.vy * delta;
            sh.life -= delta;
            if(Mathf.dst(sh.x, sh.y, sh.tx, sh.ty) <= Math.max(step, 2f) || sh.life <= 0f) {
                sh.life = -1f;
                spark(sh.tx, sh.ty, sh.color, 4, 1.4f);
                puff(1, sh.tx, sh.ty, 0f, 0f, 9f, 3f, sh.color);
                Soldier t = sh.target;
                if(t != null && !t.dead) {
                    t.hp -= sh.damage;
                    if(t.hp <= 0f) kill(t);
                }
            }
        }
        shots.removeAll(sh -> sh.life < 0f);
        
        for(Puff p : puffs) {
            p.life -= delta;
            p.x += p.vx * delta;
            p.y += p.vy * delta;
            p.vx *= 1f - 0.05f * delta;
            p.vy *= 1f - 0.05f * delta;
        }
        puffs.removeAll(p -> p.life <= 0f);
    }

    private void spawn(int lane, int side) {
        Seq<UnitType> list = side == 0 ? typesA : typesB;
        UnitType type = list.random();

        Soldier s = new Soldier();
        s.type = type;
        s.team = side == 0 ? cfg.teamA : cfg.teamB;
        s.lane = lane;
        s.side = side;
        s.dir = side == 0 ? 1f : -1f;
        s.x = side == 0 ? leftEdge() - 12f : rightEdge() + 12f;
        s.y = laneY[lane] + Mathf.range(cfg.laneWidth * tilesize * 0.28f);
        s.rot = s.baseRot = side == 0 ? 0f : 180f;
        s.hp = Math.max(1f, type.health * cfg.hpScale);
        s.range = Mathf.clamp(type.maxRange > 0 ? type.maxRange : 60f, 40f, cfg.maxRange);

        float dmg = 0f, rel = 0f, spd = 0f, size = 0f;
        int shotsPer = 1;
        for(Weapon w : type.weapons) {
            if(w.bullet != null && w.bullet.damage > dmg) {
                dmg = w.bullet.damage;
                rel = w.reload;
                spd = w.bullet.speed;
                size = w.bullet instanceof BasicBulletType bb ? Math.max(bb.width, bb.height) : 5f;
                shotsPer = w.shoot != null ? w.shoot.shots : 1;
            }
        }
        s.damage = Math.max(dmg, 8f) * cfg.damageScale;
        s.reload = Mathf.clamp(rel <= 1f ? 40f : rel, 14f, 90f);
        s.bulletSpeed = Mathf.clamp(spd <= 0.1f ? 5f : spd, 3f, 7f);
        s.bulletSize = Mathf.clamp(size / 5f, 1f, 3f);
        s.burst = Mathf.clamp(shotsPer, 1, 3);
        s.cooldown = Mathf.random(10f, s.reload);

        soldiers.add(s);
    }

    private void fire(Soldier s, Soldier target) {
        s.recoil = 1f;
        float ang = Angles.angle(s.x, s.y, target.x, target.y);
        float hs = Math.max(4f, s.type.hitSize / 2f);

        for(int i = 0; i < s.burst; i++) {
            float a = ang + Mathf.range(5f);
            Shot sh = new Shot();
            sh.x = s.x + Angles.trnsx(a, hs);
            sh.y = s.y + Angles.trnsy(a, hs);
            sh.tx = target.x + Mathf.range(3f);
            sh.ty = target.y + Mathf.range(3f);
            float dir = Angles.angle(sh.x, sh.y, sh.tx, sh.ty);
            sh.vx = Angles.trnsx(dir, s.bulletSpeed);
            sh.vy = Angles.trnsy(dir, s.bulletSpeed);
            sh.damage = s.damage;
            sh.size = s.bulletSize;
            sh.life = 90f;
            sh.target = target;
            sh.color = s.team.color;
            shots.add(sh);
        }
        puff(1, s.x + Angles.trnsx(ang, hs + 2f), s.y + Angles.trnsy(ang, hs + 2f), 0f, 0f, 6f, 2.5f, Color.white);
    }

    private void kill(Soldier s) {
        s.dead = true;
        float size = Math.max(6f, s.type.hitSize);
        puff(1, s.x, s.y, 0f, 0f, 22f, size * 0.9f, Color.white);
        puff(1, s.x, s.y, 0f, 0f, 30f, size * 1.4f, s.team.color);
        spark(s.x, s.y, s.team.color, 10, 2.4f);
        for(int i = 0; i < 6; i++) {
            puff(2, s.x + Mathf.range(size / 3f), s.y + Mathf.range(size / 3f), Mathf.range(0.5f), Mathf.range(0.5f), Mathf.random(40f, 70f), Mathf.random(3f, 6f), Color.gray);
        }
    }

    private void spark(float x, float y, Color color, int n, float speed) {
        for(int i = 0; i < n; i++) {
            float a = Mathf.random(360f), v = Mathf.random(0.4f, 1f) * speed;
            puff(0, x, y, Angles.trnsx(a, v), Angles.trnsy(a, v), Mathf.random(12f, 26f), Mathf.random(1f, 2f), color);
        }
    }

    private void puff(int kind, float x, float y, float vx, float vy, float life, float size, Color color) {
        Puff p = new Puff();
        p.kind = kind;
        p.x = x;
        p.y = y;
        p.vx = vx;
        p.vy = vy;
        p.life = p.maxLife = life;
        p.size = size;
        p.color.set(color);
        puffs.add(p);
    }

    private void drawBattle() {
        soldiers.sort(s -> -s.y);
        for(Soldier s : soldiers) drawSoldier(s);

        for(Shot sh : shots) {
            float ang = Mathf.angle(sh.vx, sh.vy);
            Draw.color(sh.color);
            Lines.stroke(sh.size + 1.2f);
            Lines.lineAngleCenter(sh.x, sh.y, ang, 5f + sh.size * 2f);
            Draw.color(Color.white);
            Lines.stroke(sh.size * 0.6f);
            Lines.lineAngleCenter(sh.x, sh.y, ang, 3f + sh.size * 2f);
        }

        for(Puff p : puffs) {
            float f = p.life / p.maxLife;
            switch(p.kind) {
                case 0 -> {
                    Draw.color(Color.white, p.color, 1f - f);
                    Draw.alpha(f);
                    Lines.stroke(p.size * f);
                    Lines.lineAngle(p.x, p.y, Mathf.angle(p.vx, p.vy), 1f + p.size * 2f * f);
                }
                case 1 -> {
                    Draw.color(p.color);
                    Draw.alpha(f * 0.9f);
                    Lines.stroke(1.5f * f + 0.3f);
                    Lines.circle(p.x, p.y, p.size * (1f - f) + 1f);
                }
                default -> {
                    Draw.color(p.color);
                    Draw.alpha(f * 0.45f);
                    Fill.circle(p.x, p.y, p.size * (1.4f - f));
                }
            }
        }
        Lines.stroke(1f);
        Draw.color();
    }

    private void drawSoldier(Soldier s) {
        UnitType t = s.type;
        Unit u = t.sample;
        if(u == null) return;

        u.team = s.team;
        u.rotation = s.rot;
        u.elevation = t.flying ? 1f : 0f;
        u.setType(t);
        u.heal();
        u.set(s.x, s.y);

        if(u instanceof Mechc m) {
            m.baseRotation(s.baseRot);
            m.walkTime(s.walk);
        }
        if(u instanceof Tankc k) {
            k.treadTime(s.walk);
        }
        for(WeaponMount mount : u.mounts) {
            mount.recoil = s.recoil;
            mount.heat = s.recoil;
        }

        Draw.color();
        t.drawShadow(u);
        t.draw(u);
        Draw.reset();
    }

    @Override
    public void dispose() {
        batch.dispose();
        shadows.dispose();
    }
}