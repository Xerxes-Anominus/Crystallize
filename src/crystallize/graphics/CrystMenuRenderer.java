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
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.LaserBulletType;
import mindustry.entities.units.WeaponMount;
import arc.graphics.g2d.TextureRegion;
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
import mindustry.core.World;
import arc.math.geom.Geometry;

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
    private final float[] spawnTimer = new float[2];
    private boolean battle;
    private int[][] flow;

    public CrystMenuRenderer(MenuConfig cfg) {
        this.cfg = cfg;
        Time.mark();
        generate();
        cache();
        initBattle();
        Log.debug("[Crystallize] Time to generate menu: @", Time.elapsed());
    }


    private void generate() {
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
        int side;
        float dir;
        float x, y, rot, baseRot, walk, hs, age;
        float hp;
        boolean dead, leave;
        float[] reload, mrot, recoil, heat;
        int[] count;
    }

    private static class Shot {
        Soldier owner;
        BulletType type;
        int side;
        Color color;
        float x, y, vx, vy, life, maxLife, aimX, aimY;
        float delay, xo, yo, ao;
        int weapon = -1;
        boolean beam;
        float beamLen, beamAng;
        final Seq<Soldier> hit = new Seq<>();
    }

    private static class Puff {
        float x, y, vx, vy, life, maxLife, size;
        int kind;
        Color color = new Color();
    }

    private void initBattle() {
        battle = cfg.battle;
        if(!battle) return;

        for(UnitType t : cfg.unitsA) if(canFight(t)) typesA.add(t);
        for(UnitType t : cfg.unitsB) if(canFight(t)) typesB.add(t);
        if(typesA.isEmpty()) typesA.add(UnitTypes.dagger);
        if(typesB.isEmpty()) typesB.add(UnitTypes.dagger);

        solidGrid = new boolean[width * height];
        for(int x = 0; x < width; x++) {
            for(int y = 0; y < height; y++) {
                Tile t = world.tile(x, y);
                solidGrid[x + y * width] = t == null || t.solid();
            }
        }

        buildFlow();
        spawnTimer[0] = Mathf.random(0f, 60f);
        spawnTimer[1] = Mathf.random(0f, 60f);
    }

    private static boolean usable(Weapon w) {
        return w.bullet != null && w.shoot != null && (w.bullet.damage > 0f || w.bullet.splashDamage > 0f);
    }

    private static boolean canFight(UnitType t) {
        if(t.sample == null || !Core.atlas.isFound(t.region)) return false;
        for(Weapon w : t.weapons) if(usable(w)) return true;
        return false;
    }
    
    private boolean[] solidGrid;

    private boolean solidTile(int x, int y) {
        if(x < 0 || y < 0 || x >= width || y >= height) return true;
        return solidGrid[x + y * width];
    }

    private void buildFlow() {
        boolean[] open = new boolean[width * height];
        int count = 0;
        for(int x = 0; x < width; x++) {
            for(int y = 0; y < height; y++) {
                boolean ok = !solidTile(x, y);
                if(ok) {
                    for(int d = 0; d < 4 && ok; d++) {
                        int nx = x + Geometry.d4x(d), ny = y + Geometry.d4y(d);
                        if(nx >= 0 && ny >= 0 && nx < width && ny < height && solidTile(nx, ny)) ok = false;
                    }
                }
                open[x + y * width] = ok;
                if(ok) count++;
            }
        }
        if(count < width * height / 10) {
            for(int x = 0; x < width; x++) for(int y = 0; y < height; y++) open[x + y * width] = !solidTile(x, y);
        }

        flow = new int[2][];
        for(int side = 0; side < 2; side++) {
            int[] dist = new int[width * height];
            java.util.Arrays.fill(dist, -1);
            int[] queue = new int[width * height];
            int head = 0, tail = 0;
            int gx = side == 0 ? width - 1 : 0;
            for(int y = 0; y < height; y++) {
                int i = gx + y * width;
                if(open[i]) {
                    dist[i] = 0;
                    queue[tail++] = i;
                }
            }
            while(head < tail) {
                int i = queue[head++];
                int cx = i % width, cy = i / width;
                for(int d = 0; d < 4; d++) {
                    int nx = cx + Geometry.d4x(d), ny = cy + Geometry.d4y(d);
                    if(nx < 0 || ny < 0 || nx >= width || ny >= height) continue;
                    int ni = nx + ny * width;
                    if(!open[ni] || dist[ni] != -1) continue;
                    dist[ni] = dist[i] + 1;
                    queue[tail++] = ni;
                }
            }
            flow[side] = dist;
        }
    }

    private int flowAt(int side, int tx, int ty) {
        if(tx < 0 || ty < 0 || tx >= width || ty >= height) return -1;
        return flow[side][tx + ty * width];
    }

    private static boolean ignoresWalls(UnitType t) {
        return t.flying || t.allowLegStep || t.hovering;
    }

    private boolean solidAt(float px, float py, float r) {
        return solidTile(World.toTile(px - r), World.toTile(py - r)) || solidTile(World.toTile(px + r), World.toTile(py - r))
        || solidTile(World.toTile(px - r), World.toTile(py + r)) || solidTile(World.toTile(px + r), World.toTile(py + r));
    }

    private void tryMove(Soldier s, float dx, float dy) {
        if(ignoresWalls(s.type)) {
            s.x += dx;
            s.y += dy;
            return;
        }
        float r = Math.min(s.hs * 0.4f, 5f);
        if(!solidAt(s.x + dx, s.y, r)) s.x += dx;
        if(!solidAt(s.x, s.y + dy, r)) s.y += dy;
    }

    private float leftEdge() {
        return camera.width > 0 ? camera.position.x - camera.width / 2f : 0f;
    }

    private float rightEdge() {
        return camera.width > 0 ? camera.position.x + camera.width / 2f : width * tilesize;
    }

    private float bottomEdge() {
        return camera.height > 0 ? camera.position.y - camera.height / 2f : 0f;
    }

    private float topEdge() {
        return camera.height > 0 ? camera.position.y + camera.height / 2f : height * tilesize;
    }

    private void update(float delta) {
        for(int side = 0; side < 2; side++) {
            spawnTimer[side] -= delta;
            if(spawnTimer[side] > 0f) continue;
            spawnTimer[side] = cfg.spawnInterval * 60f * Mathf.random(0.7f, 1.3f);
            int alive = 0;
            for(int i_s = 0; i_s < soldiers.size; i_s++) for(Soldier s = soldiers.get(i_s); s != null; s = null) if(s.side == side) alive++;
            if(alive < cfg.maxPerSide && !spawn(side)) spawnTimer[side] = 30f;
        }

        for(int i_s = 0; i_s < soldiers.size; i_s++) for(Soldier s = soldiers.get(i_s); s != null; s = null) updateSoldier(s, delta);
        separate(delta);

        float l = leftEdge() - 48f, r = rightEdge() + 48f;
        soldiers.removeAll(s -> s.dead || s.leave || s.age > 60f * 300f || s.x < l || s.x > r);

        for(int i_sh = 0; i_sh < shots.size; i_sh++) for(Shot sh = shots.get(i_sh); sh != null; sh = null) updateShot(sh, delta);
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

    private boolean spawn(int side) {
        Seq<UnitType> list = side == 0 ? typesA : typesB;
        UnitType type = list.random();
        float dir = side == 0 ? 1f : -1f;
        float hs = Math.max(4f, type.hitSize);

        float sx, sy;
        if(type.flying) {
            sx = side == 0 ? leftEdge() - 12f : rightEdge() + 12f;
            sy = Mathf.random(bottomEdge() + 12f, topEdge() - 12f);
        }else{
            int tx = Mathf.clamp(World.toTile(side == 0 ? leftEdge() - 6f : rightEdge() + 6f), 1, width - 2);
            int ty = -1;
            for(int step = 0; step < 12 && ty < 0; step++) {
                int cx = Mathf.clamp(tx + (side == 0 ? step : -step), 1, width - 2);
                int cand = -1, seen = 0;
                for(int y = 0; y < height; y++) {
                    if(y * tilesize < bottomEdge() || y * tilesize > topEdge()) continue;
                    if(flowAt(side, cx, y) > 1 && ++seen > 0 && Mathf.random(seen - 1) == 0) cand = y;
                }
                if(cand >= 0) {
                    ty = cand;
                    tx = cx;
                }
            }
            if(ty < 0) return false;
            sx = tx * tilesize;
            sy = ty * tilesize;
        }

        for(int i_o = 0; i_o < soldiers.size; i_o++) for(Soldier o = soldiers.get(i_o); o != null; o = null) {
            if(o.type.flying != type.flying) continue;
            if(Mathf.dst(o.x, o.y, sx, sy) < (o.hs + hs) * 0.5f + 2f) return false;
        }

        Soldier s = new Soldier();
        s.type = type;
        s.team = side == 0 ? cfg.teamA : cfg.teamB;
        s.side = side;
        s.dir = dir;
        s.x = sx;
        s.y = sy;
        s.hs = hs;
        s.rot = s.baseRot = side == 0 ? 0f : 180f;
        s.hp = Math.max(1f, type.health * cfg.hpScale);

        int n = type.weapons.size;
        s.reload = new float[n];
        s.mrot = new float[n];
        s.recoil = new float[n];
        s.heat = new float[n];
        s.count = new int[n];
        for(int i = 0; i < n; i++) {
            Weapon w = type.weapons.get(i);
            s.reload[i] = Mathf.random(0f, Math.min(w.reload, 40f));
            if(w.alternate && w.otherSide != -1 && w.flipSprite) s.reload[i] += w.reload / 2f;
        }

        soldiers.add(s);
        return true;
    }

    private float wrange(Weapon w) {
        float r = w.range();
        if(r <= 0f || r > 100000f) r = w.bullet.speed * w.bullet.lifetime;
        if(r <= 0f) r = 60f;
        return Math.min(r, cfg.maxRange);
    }

    private Soldier nearest(Soldier s, float ox, float oy, float range, BulletType b) {
        Soldier best = null;
        float bd = range;
        for(int i_o = 0; i_o < soldiers.size; i_o++) for(Soldier o = soldiers.get(i_o); o != null; o = null) {
            if(o.dead || o.side == s.side) continue;
            if(b != null && !(o.type.flying ? b.collidesAir : b.collidesGround)) continue;
            float d = Mathf.dst(ox, oy, o.x, o.y) - o.hs / 2f;
            if(d < bd) {
                bd = d;
                best = o;
            }
        }
        return best;
    }

    private void updateSoldier(Soldier s, float delta) {
        UnitType t = s.type;
        s.age += delta;
        float rs = Mathf.clamp(t.rotateSpeed * 2f, 5f, 12f);

        int n = t.weapons.size;
        Soldier[] targets = new Soldier[n];
        Soldier faceT = null;
        float faceD = Float.MAX_VALUE, maxW = 0f;
        for(int i = 0; i < n; i++) {
            Weapon w = t.weapons.get(i);
            s.recoil[i] = Math.max(0f, s.recoil[i] - delta / Math.max(1f, w.recoilTime > 0f ? w.recoilTime : w.reload));
            s.heat[i] = Math.max(0f, s.heat[i] - delta / Math.max(1f, w.cooldownTime));
            s.reload[i] -= delta;
            if(!usable(w)) continue;

            float range = wrange(w);
            maxW = Math.max(maxW, range);
            float mx = s.x + Angles.trnsx(s.rot - 90f, w.x, w.y), my = s.y + Angles.trnsy(s.rot - 90f, w.x, w.y);
            Soldier tg = nearest(s, mx, my, range, w.bullet);
            targets[i] = tg;
            if(tg != null && !w.rotate) {
                float d = Mathf.dst(s.x, s.y, tg.x, tg.y);
                if(d < faceD) {
                    faceD = d;
                    faceT = tg;
                }
            }
        }
        
        float hold = Mathf.clamp(t.range > 0f && t.range < 100000f ? t.range * 0.9f : maxW * 0.9f, 24f, cfg.maxRange);
        Soldier engage = nearest(s, s.x, s.y, hold, null);

        float moveAng = s.dir > 0 ? 0f : 180f;
        boolean moving = engage == null;
        if(moving) moving = move(s, delta);

        if(faceT != null) {
            s.rot = Angles.moveToward(s.rot, Angles.angle(s.x, s.y, faceT.x, faceT.y), rs * delta);
        }else if(engage != null) {
            s.rot = Angles.moveToward(s.rot, Angles.angle(s.x, s.y, engage.x, engage.y), rs * delta);
        }else{
            s.rot = Angles.moveToward(s.rot, s.baseRot, rs * delta);
        }

        for(int i = 0; i < n; i++) {
            Weapon w = t.weapons.get(i);
            if(!usable(w)) continue;
            Soldier tg = targets[i];

            float mx = s.x + Angles.trnsx(s.rot - 90f, w.x, w.y), my = s.y + Angles.trnsy(s.rot - 90f, w.x, w.y);
            float aim = tg != null ? Angles.angle(mx, my, tg.x, tg.y) : 0f;

            if(w.rotate) {
                float want = tg != null ? aim - s.rot : 0f;
                s.mrot[i] = Angles.moveToward(s.mrot[i], want, Math.max(w.rotateSpeed, 4f) * delta);
            }
            if(tg == null || s.reload[i] > 0f) continue;

            float shootAng = s.rot + (w.rotate ? s.mrot[i] : w.baseRotation);
            if(!Angles.within(shootAng, aim, Math.max(w.shootCone, 8f))) continue;

            fire(s, i, tg);
        }
    }
    
    private boolean move(Soldier s, float delta) {
        UnitType t = s.type;
        float speed = Math.min(t.speed, t.flying ? 1.2f : 3f) * cfg.speedScale * delta;
        if(speed <= 0f) return false;

        float vx = s.dir, vy = 0f;
        if(!ignoresWalls(t)) {
            int tx = World.toTile(s.x), ty = World.toTile(s.y);
            int c = flowAt(s.side, tx, ty);
            if(c >= 0 && c <= 1) {
                s.leave = true;
                return false;
            }
            if(c > 1 || c < 0) {
                if(c < 0) c = Integer.MAX_VALUE;
                int minC = c;
                for(int i = 0; i < 8; i++) {
                    int nc = flowAt(s.side, tx + Geometry.d8[i].x, ty + Geometry.d8[i].y);
                    if(nc >= 0 && nc < minC && diagonalOpen(s.side, tx, ty, i)) minC = nc;
                }
                float bestDot = -2f;
                for(int i = 0; i < 8; i++) {
                    int dx = Geometry.d8[i].x, dy = Geometry.d8[i].y;
                    int nc = flowAt(s.side, tx + dx, ty + dy);
                    if(nc != minC || !diagonalOpen(s.side, tx, ty, i)) continue;
                    float len = Mathf.len(dx, dy);
                    float dot = dx / len * s.dir;
                    if(dot > bestDot) {
                        bestDot = dot;
                        vx = dx / len;
                        vy = dy / len;
                    }
                }
            }
        }

        float before = s.x + s.y;
        tryMove(s, vx * speed, vy * speed);
        s.walk += speed;
        float ang = Mathf.angle(vx, vy);
        s.baseRot = Angles.moveToward(s.baseRot, ang, 10f * delta);
        return Math.abs(s.x + s.y - before) > 0.0001f;
    }

    private boolean diagonalOpen(int side, int tx, int ty, int i) {
        int dx = Geometry.d8[i].x, dy = Geometry.d8[i].y;
        if(dx == 0 || dy == 0) return true;
        return flowAt(side, tx + dx, ty) >= 0 && flowAt(side, tx, ty + dy) >= 0;
    }
    
    private void separate(float delta) {
        for(int i = 0; i < soldiers.size; i++) {
            Soldier a = soldiers.get(i);
            if(a.dead) continue;
            for(int j = i + 1; j < soldiers.size; j++) {
                Soldier b = soldiers.get(j);
                if(b.dead || a.type.flying != b.type.flying) continue;

                float min = (a.hs + b.hs) * 0.5f;
                float dx = b.x - a.x, dy = b.y - a.y;
                float d2 = dx * dx + dy * dy;
                if(d2 >= min * min) continue;

                float d = (float)Math.sqrt(d2);
                if(d < 0.01f) {
                    float ang = Mathf.random(360f);
                    dx = Mathf.cosDeg(ang);
                    dy = Mathf.sinDeg(ang);
                    d = 0f;
                }else{
                    dx /= d;
                    dy /= d;
                }

                float push = Math.min((min - d) * 0.5f * Math.min(delta, 2f), 2.5f);
                float ma = a.hs * a.hs, mb = b.hs * b.hs;
                float wa = mb / (ma + mb), wb = ma / (ma + mb);
                tryMove(a, -dx * push * wa * 2f, -dy * push * wa * 2f);
                tryMove(b, dx * push * wb * 2f, dy * push * wb * 2f);
            }
        }
    }

    private void fire(Soldier s, int wi, Soldier target) {
        Weapon w = s.type.weapons.get(wi);
        s.reload[wi] = w.reload;
        s.recoil[wi] = 1f;
        s.heat[wi] = 1f;
        if(w.alternate && w.otherSide != -1 && w.otherSide < s.reload.length) {
            s.reload[w.otherSide] = Math.max(s.reload[w.otherSide], w.reload / 2f);
        }

        final float ax = target.x, ay = target.y;
        w.shoot.shoot(s.count[wi], (xo, yo, ao, delay, mover) -> {
            Shot sh = new Shot();
            sh.owner = s;
            sh.weapon = wi;
            sh.xo = xo;
            sh.yo = yo;
            sh.ao = ao;
            sh.aimX = ax;
            sh.aimY = ay;
            sh.delay = delay;
            if(sh.delay <= 0f) launch(sh);
            else shots.add(sh);
        });
        s.count[wi] += Math.max(1, w.shoot.shots);
    }
    
    private void launch(Shot sh) {
        Soldier s = sh.owner;
        Weapon w = s.type.weapons.get(sh.weapon);
        BulletType b = w.bullet;

        float wr = s.rot - 90f + (w.rotate ? s.mrot[sh.weapon] : w.baseRotation);
        float mx = s.x + Angles.trnsx(s.rot - 90f, w.x, w.y), my = s.y + Angles.trnsy(s.rot - 90f, w.x, w.y);
        float sx = w.shootX + sh.xo + Mathf.range(w.xRand), sy = w.shootY + sh.yo + Mathf.range(w.yRand);
        float bx = mx + Angles.trnsx(wr, sx, sy), by = my + Angles.trnsy(wr, sx, sy);
        float ang = wr + 90f + sh.ao + Mathf.range(w.inaccuracy + b.inaccuracy);

        sh.type = b;
        sh.side = s.side;
        sh.color = s.team.color;
        sh.x = bx;
        sh.y = by;
        sh.delay = 0f;
        sh.life = 0f;

        float lifeScl = 1f;
        if(b.scaleLife && b.range > 0f) {
            lifeScl = Mathf.clamp(Mathf.dst(bx, by, sh.aimX, sh.aimY) / b.range, 0.1f, 1f);
        }
        float speed = b.speed * (1f + Mathf.range(w.velocityRnd));

        if(b instanceof LaserBulletType lb || speed <= 0.001f) {
            sh.beam = true;
            sh.beamAng = ang;
            sh.beamLen = b instanceof LaserBulletType lb2 ? lb2.length : Math.max(b.range, 24f);
            sh.maxLife = sh.life = 16f;
            sh.vx = sh.vy = 0f;
            beamDamage(sh);
        }else{
            sh.vx = Angles.trnsx(ang, speed);
            sh.vy = Angles.trnsy(ang, speed);
            sh.maxLife = sh.life = Math.max(1f, b.lifetime * lifeScl);
            sh.beam = false;
        }

        puff(1, bx, by, 0f, 0f, 6f, 2.5f, Color.white);
        if(!shots.contains(sh)) shots.add(sh);
    }

    private float damageOf(Soldier o, float dmg, BulletType b) {
        dmg *= cfg.damageScale;
        return b.pierceArmor ? dmg : Math.max(dmg - o.type.armor, dmg * 0.25f);
    }

    private void hurt(Soldier o, float dmg) {
        if(o.dead) return;
        o.hp -= dmg;
        if(o.hp <= 0f) kill(o);
    }

    private boolean canHit(Shot sh, Soldier o) {
        return !o.dead && o.side != sh.side && (o.type.flying ? sh.type.collidesAir : sh.type.collidesGround);
    }

    private void beamDamage(Shot sh) {
        float ex = sh.x + Angles.trnsx(sh.beamAng, sh.beamLen), ey = sh.y + Angles.trnsy(sh.beamAng, sh.beamLen);
        float width = sh.type instanceof LaserBulletType lb ? lb.width : 6f;
        for(int i_o = 0; i_o < soldiers.size; i_o++) for(Soldier o = soldiers.get(i_o); o != null; o = null) {
            if(!canHit(sh, o)) continue;
            float px = o.x - sh.x, py = o.y - sh.y;
            float dx = ex - sh.x, dy = ey - sh.y;
            float t = Mathf.clamp((px * dx + py * dy) / Math.max(1f, dx * dx + dy * dy), 0f, 1f);
            float d = Mathf.dst(o.x, o.y, sh.x + dx * t, sh.y + dy * t);
            if(d > Math.max(width * 0.5f, 3f) + o.hs / 2f) continue;
            impact(sh, o, o.x, o.y);
        }
        puff(1, ex, ey, 0f, 0f, 10f, 4f, sh.type.hitColor != null ? sh.type.hitColor : sh.color);
    }
    
    private void impact(Shot sh, Soldier o, float x, float y) {
        BulletType b = sh.type;
        if(b.damage > 0f) hurt(o, damageOf(o, b.damage, b));
        if(b.knockback > 0f && !o.dead) {
            float ang = sh.beam ? sh.beamAng : Mathf.angle(sh.vx, sh.vy);
            float k = Math.min(b.knockback * 0.5f, 4f) * 8f / Math.max(8f, o.hs);
            tryMove(o, Angles.trnsx(ang, k), Angles.trnsy(ang, k));
        }
        Color c = b.hitColor != null ? b.hitColor : sh.color;
        spark(x, y, c, 4, 1.4f);
        puff(1, x, y, 0f, 0f, 9f, 3f, c);
    }

    private void splash(Shot sh, float x, float y) {
        BulletType b = sh.type;
        if(b.splashDamage <= 0f || b.splashDamageRadius <= 0f) return;
        Color c = b.hitColor != null ? b.hitColor : sh.color;
        for(int i_o = 0; i_o < soldiers.size; i_o++) for(Soldier o = soldiers.get(i_o); o != null; o = null) {
            if(!canHit(sh, o)) continue;
            float d = Mathf.dst(x, y, o.x, o.y) - o.hs / 2f;
            if(d > b.splashDamageRadius) continue;
            float falloff = Mathf.lerp(1f - Mathf.clamp(d / b.splashDamageRadius), 1f, 0.4f);
            hurt(o, damageOf(o, b.splashDamage * falloff, b));
        }
        puff(1, x, y, 0f, 0f, 16f, b.splashDamageRadius, c);
        spark(x, y, c, 8, 2f);
    }

    private void updateShot(Shot sh, float delta) {
        if(sh.weapon >= 0 && sh.type == null) {
            sh.delay -= delta;
            if(sh.owner.dead) {
                sh.life = -1f;
            }else if(sh.delay <= 0f) {
                launch(sh);
            }
            return;
        }

        if(sh.beam) {
            sh.life -= delta;
            return;
        }

        BulletType b = sh.type;

        if(b.homingPower > 0.0001f) {
            Soldier target = null;
            float best = b.homingRange > 0f ? b.homingRange : 60f;
            for(int i_o = 0; i_o < soldiers.size; i_o++) for(Soldier o = soldiers.get(i_o); o != null; o = null) {
                if(!canHit(sh, o)) continue;
                float d = Mathf.dst(sh.x, sh.y, o.x, o.y);
                if(d < best) {
                    best = d;
                    target = o;
                }
            }
            if(target != null) {
                float speed = Mathf.len(sh.vx, sh.vy);
                float ang = Angles.moveToward(Mathf.angle(sh.vx, sh.vy), Angles.angle(sh.x, sh.y, target.x, target.y), b.homingPower * delta * 50f);
                sh.vx = Angles.trnsx(ang, speed);
                sh.vy = Angles.trnsy(ang, speed);
            }
        }

        sh.x += sh.vx * delta;
        sh.y += sh.vy * delta;
        if(b.drag > 0f) {
            float k = Math.max(0f, 1f - b.drag * delta);
            sh.vx *= k;
            sh.vy *= k;
        }
        sh.life -= delta;

        if(b.collides) {
            for(int i_o = 0; i_o < soldiers.size; i_o++) for(Soldier o = soldiers.get(i_o); o != null; o = null) {
                if(!canHit(sh, o) || sh.hit.contains(o)) continue;
                if(Mathf.dst(sh.x, sh.y, o.x, o.y) > o.hs / 2f + Math.max(b.hitSize, 2f) / 2f) continue;

                sh.hit.add(o);
                impact(sh, o, sh.x, sh.y);
                boolean stop = !b.pierce || (b.pierceCap > 0 && sh.hit.size >= b.pierceCap);
                if(stop) {
                    splash(sh, sh.x, sh.y);
                    sh.life = -1f;
                    return;
                }
            }
        }

        if(sh.life <= 0f) {
            splash(sh, sh.x, sh.y);
            sh.life = -1f;
        }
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
        soldiers.sort(s -> (s.type.flying ? 10000f : 0f) - s.y);
        for(int i_s = 0; i_s < soldiers.size; i_s++) for(Soldier s = soldiers.get(i_s); s != null; s = null) drawSoldier(s);

        for(int i_sh = 0; i_sh < shots.size; i_sh++) for(Shot sh = shots.get(i_sh); sh != null; sh = null) {
            if(sh.type != null) drawShot(sh);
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

    private void drawShot(Shot sh) {
        BulletType b = sh.type;
        float fout = Mathf.clamp(sh.life / sh.maxLife);

        if(sh.beam) {
            Color[] cols = b instanceof LaserBulletType lb && lb.colors != null && lb.colors.length > 0 ? lb.colors : new Color[]{sh.color, Color.white};
            float w = (b instanceof LaserBulletType lb2 ? lb2.width : 6f) * fout;
            for(int i = 0; i < cols.length; i++) {
                Draw.color(cols[i]);
                Lines.stroke(Math.max(1f, w * (1f - i * 0.25f)));
                Lines.lineAngle(sh.x, sh.y, sh.beamAng, sh.beamLen);
            }
            Lines.stroke(1f);
            Draw.color();
            return;
        }

        float ang = Mathf.angle(sh.vx, sh.vy);

        if(b.trailLength > 0 && b.trailWidth > 0f) {
            Color tc = b.trailColor != null ? b.trailColor : sh.color;
            float len = b.trailLength * Mathf.len(sh.vx, sh.vy);
            Draw.color(tc);
            Draw.alpha(0.7f);
            Lines.stroke(b.trailWidth);
            Lines.line(sh.x, sh.y, sh.x - Angles.trnsx(ang, len), sh.y - Angles.trnsy(ang, len));
            Draw.alpha(1f);
        }

        if(b instanceof BasicBulletType bb) {
            float h = bb.height * ((1f - bb.shrinkY) + bb.shrinkY * fout);
            float w = bb.width * ((1f - bb.shrinkX) + bb.shrinkX * fout);
            float off = -90f + bb.rotationOffset + (bb.spin != 0f ? sh.life * bb.spin : 0f);
            if(bb.backRegion != null && bb.backRegion.found()) {
                Draw.color(bb.backColor);
                Draw.rect(bb.backRegion, sh.x, sh.y, w, h, ang + off);
            }
            Draw.color(bb.frontColor);
            TextureRegion front = bb.frontRegion != null && bb.frontRegion.found() ? bb.frontRegion : Core.atlas.find("bullet");
            Draw.rect(front, sh.x, sh.y, w, h, ang + off);
        }else{
            Color c = b.hitColor != null ? b.hitColor : sh.color;
            Draw.color(c);
            Fill.circle(sh.x, sh.y, 2.5f);
            Draw.color(Color.white);
            Fill.circle(sh.x, sh.y, 1.2f);
        }
        Draw.reset();
    }

    private void drawSoldier(Soldier s) {
        UnitType t = s.type;
        Unit u = t.sample;
        if(u == null) return;

        if(u.type != t) u.setType(t);
        u.team = s.team;
        u.rotation = s.rot;
        u.elevation = t.flying ? 1f : 0f;
        u.heal();
        u.set(s.x, s.y);

        if(u instanceof Mechc m) {
            m.baseRotation(s.baseRot);
            m.walkTime(s.walk);
        }
        if(u instanceof Tankc k) {
            k.treadTime(s.walk);
        }
        for(int i = 0; i < u.mounts.length && i < s.recoil.length; i++) {
            WeaponMount mount = u.mounts[i];
            Weapon w = t.weapons.get(i);
            mount.recoil = s.recoil[i];
            mount.heat = s.heat[i];
            mount.rotation = s.mrot[i];
            mount.reload = Math.max(0f, s.reload[i]);
            mount.smoothReload = w.reload > 0f ? Mathf.clamp(1f - s.reload[i] / w.reload) : 1f;
            if(mount.recoils != null) java.util.Arrays.fill(mount.recoils, s.recoil[i]);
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