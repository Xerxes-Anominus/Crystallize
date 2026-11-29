package crystallize.graphics;

import arc.Core;
import arc.graphics.Blending;
import arc.graphics.Camera;
import arc.graphics.Color;
import arc.graphics.Texture.TextureFilter;
import arc.graphics.g2d.Batch;
import arc.graphics.g2d.CacheBatch;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.SpriteCache;
import arc.graphics.g2d.TextureRegion;
import arc.graphics.gl.FrameBuffer;
import arc.math.Angles;
import arc.math.Mat;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.math.geom.Vec2;
import arc.scene.ui.layout.Scl;
import arc.struct.ObjectSet;
import arc.struct.Seq;
import arc.util.Disposable;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.noise.Simplex;
import mindustry.content.Blocks;
import mindustry.content.Fx;
import mindustry.content.UnitTypes;
import mindustry.core.World;
import mindustry.entities.Effect;
import mindustry.graphics.InverseKinematics;
import mindustry.entities.Leg;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.ContinuousBulletType;
import mindustry.entities.bullet.LaserBulletType;
import mindustry.entities.bullet.ShrapnelBulletType;
import mindustry.entities.effect.MultiEffect;
import mindustry.entities.units.WeaponMount;
import mindustry.game.Team;
import mindustry.gen.Bullet;
import mindustry.gen.Legsc;
import mindustry.gen.Mechc;
import mindustry.gen.Tankc;
import mindustry.gen.Unit;
import mindustry.gen.WaterMovec;
import mindustry.graphics.Trail;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.world.Block;
import mindustry.world.CachedTile;
import mindustry.world.Tile;
import mindustry.world.Tiles;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.StaticTree;
import mindustry.world.blocks.environment.StaticWall;

import static mindustry.Vars.*;

public class CrystMenuRenderer implements Disposable {
    private static final int FLY = -1, GROUND = 0, LEGS = 1, NAVAL = 2, CLASSES = 3;
    private static final int MAX_EFFECTS = 300;
    private static final ObjectSet<BulletType> badBullets = new ObjectSet<>();
    private static final ObjectSet<Effect> badEffects = new ObjectSet<>();

    private final int width = !mobile ? 100 : 60, height = !mobile ? 50 : 40;

    private final MenuConfig cfg;
    private final Camera camera = new Camera();
    private final Mat mat = new Mat();
    private FrameBuffer shadows, darkBuf;
    private CacheBatch batch;
    private int cacheFloor, cacheWall, cacheProps;

    private final Seq<Soldier> soldiers = new Seq<>();
    private final Seq<Shot> shots = new Seq<>();
    private final Seq<Fxi> effects = new Seq<>();
    private final ObjectSet<Effect> fxReady = new ObjectSet<>();
    private int fxCounter;
    private Bullet drawBullet;
    private final Seq<UnitType> typesA = new Seq<>(), typesB = new Seq<>();
    private final float[] spawnTimer = new float[2];
    private boolean battle;
    private boolean[][] blocked;
    private int[][][] flow;

    public CrystMenuRenderer(MenuConfig cfg) {
        this.cfg = cfg;
        Time.mark();
        generate();
        cache();
        initBattle();
        MenuConfig.debug("[Crystallize] Time to generate menu: @", Time.elapsed());
    }

    private static boolean isWallOre(Block b) {
        return b instanceof Floor f && f.wallOre;
    }
    
    private static boolean isTerrainWall(Block b) {
        return b instanceof StaticWall && !(b instanceof StaticTree);
    }

    private static int darkness(Tile t) {
        return t.isDarkened() ? t.data : 0;
    }

    private void generate() {
        world.setGenerating(true);

        Tiles tiles = world.resize(width, height);
        shadows = new FrameBuffer(width, height);
        darkBuf = new FrameBuffer(width, height);

        int offset = Mathf.random(100000);
        int s1 = offset, s2 = offset + 1, s3 = offset + 2, s4 = offset + 3;

        Block[] main = cfg.primary.random();
        Block[] sec = cfg.secondary.random();
        
        Seq<Block> floorOres = cfg.ores.select(o -> !isWallOre(o));
        Seq<Block> wallOres = cfg.ores.select(CrystMenuRenderer::isWallOre);

        final Block ore1 = floorOres.isEmpty() ? null : floorOres.random();
        final Block ore2 = floorOres.size > 1 ? floorOres.select(o -> o != ore1).random() : ore1;
        final Block wore1 = wallOres.isEmpty() ? null : wallOres.random();
        final Block wore2 = wallOres.size > 1 ? wallOres.select(o -> o != wore1).random() : wore1;

        double tr1 = Mathf.random(0.65f, 0.85f);
        double tr2 = Mathf.random(0.65f, 0.85f);
        double trw1 = Mathf.random(0.55f, 0.7f);
        double trw2 = Mathf.random(0.55f, 0.7f);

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
                
                boolean pooled = false;
                for(int pi = 0; pi < cfg.pools.size; pi++) {
                    MenuConfig.Pool p = cfg.pools.get(pi);
                    double n = Simplex.noise2d(s4 + pi * 7, 3, 0.5, 1.0 / p.scale, x, y);
                    if(n > p.threshold) {
                        floor = p.floor;
                        pooled = true;
                        if(p.carve) wall = Blocks.air;
                    }else if(p.shore != null && n > p.threshold - p.shoreWidth && !pooled) {
                        floor = p.shore;
                    }
                }

                Floor fl = floor.asFloor();
                
                if(wall == Blocks.air && !fl.isLiquid) {
                    if(ore1 != null && Simplex.noise2d(s2, 3, 0.3, 1 / 30.0, x, y) > tr1) ore = ore1;
                    if(ore2 != null && Simplex.noise2d(s2, 2, 0.2, 1 / 15.0, x, y + 99999) > tr2) ore = ore2;
                }
                
                if(wall != Blocks.air && wall.solid) {
                    if(wore1 != null && Simplex.noise2d(s2, 3, 0.3, 1 / 20.0, x + 4242, y) > trw1) ore = wore1;
                    if(wore2 != null && Simplex.noise2d(s2, 2, 0.2, 1 / 12.0, x, y + 31337) > trw2) ore = wore2;
                }
                
                if(wall == Blocks.air) {
                    for(int di = 0; di < cfg.decor.size; di++) {
                        MenuConfig.Decor d = cfg.decor.get(di);
                        if(d.liquid != fl.isLiquid) continue;
                        if(!d.floors.isEmpty() && !d.floors.contains(floor)) continue;

                        float p = d.chance;
                        if(d.cluster > 0f) {
                            float n = (float)Simplex.noise2d(s4 + 100 + di * 13, 2, 0.5, 1.0 / d.scale, x, y);
                            p *= Mathf.lerp(1f, Mathf.clamp((n - 0.5f) * 4f + 1f, 0f, 2.5f), d.cluster);
                        }
                        if(Mathf.chance(p)) {
                            wall = d.block;
                            break;
                        }
                    }
                }

                Tile tile;
                tiles.set(x, y, (tile = new CachedTile()));
                tile.x = (short)x;
                tile.y = (short)y;
                tile.setFloor(fl);
                tile.setBlock(wall);
                tile.setOverlay(ore);
            }
        }
        
        world.addDarkness(tiles);

        world.setGenerating(false);
    }

    private void cache() {
        Draw.flush();
        Mat savedProj = new Mat().set(Draw.proj());
        
        Draw.proj().setOrtho(0, 0, shadows.getWidth(), shadows.getHeight());
        shadows.begin(Color.clear);
        Draw.color(Color.black);
        for(Tile tile : world.tiles) {
            if(isTerrainWall(tile.block())) Fill.rect(tile.x + 0.5f, tile.y + 0.5f, 1, 1);
        }
        Draw.flush();
        Draw.color();
        shadows.end();
        
        darkBuf.getTexture().setFilter(TextureFilter.linear);
        Draw.proj().setOrtho(0, 0, darkBuf.getWidth(), darkBuf.getHeight());
        darkBuf.begin(Color.clear);
        Draw.blend(Blending.disabled);
        for(Tile tile : world.tiles) {
            if(!tile.isDarkened()) continue;
            float a = Math.min((tile.data + 0.5f) / 4f, 1f) * cfg.wallDarkness;
            Draw.color(0f, 0f, 0f, a);
            Fill.rect(tile.x + 0.5f, tile.y + 0.5f, 1, 1);
        }
        Draw.flush();
        Draw.blend();
        Draw.color();
        darkBuf.end();

        Draw.proj(savedProj);

        Batch prev = Core.batch;
        Core.batch = batch = new CacheBatch(new SpriteCache(width * height * 12, false));

        batch.beginCache();
        for(Tile tile : world.tiles) tile.floor().drawBase(tile);
        
        for(Tile tile : world.tiles) {
            if(!isWallOre(tile.overlay())) tile.overlay().drawBase(tile);
        }
        cacheFloor = batch.endCache();

        batch.beginCache();
        for(Tile tile : world.tiles) {
            if(isTerrainWall(tile.block())) tile.block().drawBase(tile);
        }
        cacheWall = batch.endCache();
        
        batch.beginCache();
        for(int y = height - 1; y >= 0; y--) {
            for(int x = 0; x < width; x++) {
                Tile tile = world.tile(x, y);
                Block b = tile.block();
                if(b != Blocks.air && !isTerrainWall(b)) b.drawBase(tile);
            }
        }
        cacheProps = batch.endCache();

        Core.batch = prev;
    }

    private void drawDarkness() {
        if(cfg.wallDarkness <= 0f) return;
        Draw.flush();
        Draw.color();
        Draw.rect(Draw.wrap(darkBuf.getTexture()),
        width * tilesize / 2f - 4f, height * tilesize / 2f - 4f,
        width * tilesize, -height * tilesize);
        Draw.flush();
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
        batch.drawCache(cacheProps);
        batch.endDraw();

        if(battle) drawBattle();
        drawDarkness();

        Draw.proj(mat);
        Draw.color(0f, 0f, 0f, cfg.darkness);
        Fill.crect(0, 0, Core.graphics.getWidth(), Core.graphics.getHeight());
        Draw.color();
    }

    private static class Soldier {
        UnitType type;
        Team team;
        int side, cls;
        float dir;
        float x, y, rot, baseRot, walk, hs, age, hp, flash, moveAng;
        boolean dead, leave, moving;
        float[] reload, mrot, recoil, heat;
        int[] count;
        Leg[] legs;
    }

    private static class Shot {
        Soldier owner;
        BulletType type;
        int side;
        Color color;
        float x, y, vx, vy, life, maxLife, aimX, aimY;
        float delay, xo, yo, ao;
        float sxo, syo, aOff;
        int weapon = -1;
        boolean beam, follow;
        float beamLen, beamAng, dmgTimer;
        Trail trail;
        final Seq<Soldier> hit = new Seq<>();
    }
    
    private static class Fxi {
        Effect effect;
        float x, y, rot, life, lifetime;
        Color color;
        Object data;
        int id;
    }

    private static int classOf(UnitType t) {
        if(t.flying) return FLY;
        if(t.sample instanceof WaterMovec) return NAVAL;
        
        if(t.allowLegStep || t.hovering || t.sample instanceof Legsc) return LEGS;
        return GROUND;
    }

    private static int layerOf(int cls) {
        return cls == FLY ? 2 : cls == LEGS ? 1 : 0;
    }

    private void initBattle() {
        battle = cfg.battle;
        if(!battle) return;

        for(UnitType t : cfg.unitsA) if(canFight(t)) typesA.add(t);
        for(UnitType t : cfg.unitsB) if(canFight(t)) typesB.add(t);
        if(typesA.isEmpty()) typesA.add(UnitTypes.dagger);
        if(typesB.isEmpty()) typesB.add(UnitTypes.dagger);

        blocked = new boolean[CLASSES][];
        flow = new int[CLASSES][][];
        boolean[] used = new boolean[CLASSES];
        for(UnitType t : typesA) if(classOf(t) != FLY) used[classOf(t)] = true;
        for(UnitType t : typesB) if(classOf(t) != FLY) used[classOf(t)] = true;
        for(int c = 0; c < CLASSES; c++) if(used[c]) buildField(c);
            
        typesA.removeAll(t -> classOf(t) != FLY && !spawnable(classOf(t), 0));
        typesB.removeAll(t -> classOf(t) != FLY && !spawnable(classOf(t), 1));
        if(typesA.isEmpty()) typesA.add(UnitTypes.flare);
        if(typesB.isEmpty()) typesB.add(UnitTypes.flare);

        drawBullet = Bullet.create();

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

    private boolean passable(int cls, Tile t) {
        if(t == null) return false;
        Floor f = t.floor();
        switch(cls) {
            case NAVAL: return !t.solid() && f.isLiquid;
            
            case LEGS: return darkness(t) < 2 && !(f.solid && t.block() == Blocks.air);
            default: return !t.solid() && !f.isDeep();
        }
    }

    private boolean blockedAt(int cls, int x, int y) {
        if(x < 0 || y < 0 || x >= width || y >= height) return true;
        return blocked[cls][x + y * width];
    }

    private void buildField(int cls) {
        int n = width * height;
        boolean[] bl = new boolean[n];
        for(int x = 0; x < width; x++) for(int y = 0; y < height; y++) bl[x + y * width] = !passable(cls, world.tile(x, y));
        blocked[cls] = bl;
        
        boolean[] open = new boolean[n];
        int count = 0;
        for(int x = 0; x < width; x++) {
            for(int y = 0; y < height; y++) {
                boolean ok = !bl[x + y * width];
                if(ok && cls != LEGS) {
                    for(int d = 0; d < 4 && ok; d++) {
                        int nx = x + Geometry.d4x(d), ny = y + Geometry.d4y(d);
                        if(nx >= 0 && ny >= 0 && nx < width && ny < height && bl[nx + ny * width]) ok = false;
                    }
                }
                open[x + y * width] = ok;
                if(ok) count++;
            }
        }
        if(count < n / 10) {
            for(int i = 0; i < n; i++) open[i] = !bl[i];
        }

        flow[cls] = new int[2][];
        for(int side = 0; side < 2; side++) {
            int[] dist = new int[n];
            java.util.Arrays.fill(dist, -1);
            int[] queue = new int[n];
            int head = 0, tail = 0;
            
            for(int step = 0; step < Math.max(1, width / 3) && tail == 0; step++) {
                int gx = side == 0 ? width - 1 - step : step;
                for(int y = 0; y < height; y++) {
                    int i = gx + y * width;
                    if(open[i]) {
                        dist[i] = 0;
                        queue[tail++] = i;
                    }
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
            flow[cls][side] = dist;
        }
    }

    private boolean spawnable(int cls, int side) {
        if(flow[cls] == null) return false;
        for(int k = 1; k < 14; k++) {
            int x = side == 0 ? k : width - 1 - k;
            for(int y = 0; y < height; y++) if(flowAt(cls, side, x, y) > 1) return true;
        }
        return false;
    }

    private int flowAt(int cls, int side, int tx, int ty) {
        if(tx < 0 || ty < 0 || tx >= width || ty >= height) return -1;
        return flow[cls][side][tx + ty * width];
    }

    private boolean solidAt(int cls, float px, float py, float r) {
        return blockedAt(cls, World.toTile(px - r), World.toTile(py - r)) || blockedAt(cls, World.toTile(px + r), World.toTile(py - r))
        || blockedAt(cls, World.toTile(px - r), World.toTile(py + r)) || blockedAt(cls, World.toTile(px + r), World.toTile(py + r));
    }

    private void tryMove(Soldier s, float dx, float dy) {
        if(s.cls == FLY) {
            s.x += dx;
            s.y += dy;
            return;
        }
        float r = Math.min(s.hs * 0.4f, 5f);
        if(!solidAt(s.cls, s.x + dx, s.y, r)) s.x += dx;
        if(!solidAt(s.cls, s.x, s.y + dy, r)) s.y += dy;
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
            for(int i = 0; i < soldiers.size; i++) if(soldiers.get(i).side == side) alive++;
            if(alive < cfg.maxPerSide && !spawn(side)) spawnTimer[side] = 30f;
        }

        for(int i = 0; i < soldiers.size; i++) updateSoldier(soldiers.get(i), delta);
        separate(delta);

        float l = leftEdge() - 48f, r = rightEdge() + 48f;
        soldiers.removeAll(s -> s.dead || s.leave || s.age > 60f * 300f || s.x < l || s.x > r);

        for(int i = 0; i < shots.size; i++) updateShot(shots.get(i), delta);
        shots.removeAll(sh -> sh.life < 0f);

        for(int i = 0; i < effects.size; i++) effects.get(i).life += delta;
        effects.removeAll(f -> f.life >= f.lifetime);
    }

    private boolean spawn(int side) {
        Seq<UnitType> list = side == 0 ? typesA : typesB;
        UnitType type = list.random();
        int cls = classOf(type);
        float dir = side == 0 ? 1f : -1f;
        float hs = Math.max(4f, type.hitSize);

        float sx, sy;
        if(cls == FLY) {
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
                    if(flowAt(cls, side, cx, y) > 1 && ++seen > 0 && Mathf.random(seen - 1) == 0) cand = y;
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

        for(int i = 0; i < soldiers.size; i++) {
            Soldier o = soldiers.get(i);
            if(layerOf(o.cls) != layerOf(cls)) continue;
            if(Mathf.dst(o.x, o.y, sx, sy) < (o.hs + hs) * 0.5f + 2f) return false;
        }

        Soldier s = new Soldier();
        s.type = type;
        s.cls = cls;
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

        if(type.sample instanceof Legsc) initLegs(s);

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
        for(int i = 0; i < soldiers.size; i++) {
            Soldier o = soldiers.get(i);
            if(o.dead || o.side == s.side) continue;
            if(b != null && !(o.cls == FLY ? b.collidesAir : b.collidesGround)) continue;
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
        s.flash = Math.max(0f, s.flash - delta / 9f);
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

        boolean moving = engage == null;
        if(moving) moving = move(s, delta);
        s.moving = moving;

        if(faceT != null) {
            s.rot = Angles.moveToward(s.rot, Angles.angle(s.x, s.y, faceT.x, faceT.y), rs * delta);
        }else if(engage != null) {
            s.rot = Angles.moveToward(s.rot, Angles.angle(s.x, s.y, engage.x, engage.y), rs * delta);
        }else{
            s.rot = Angles.moveToward(s.rot, s.baseRot, rs * delta);
        }

        if(s.legs != null) updateLegs(s);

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
        float speed = Math.min(t.speed, s.cls == FLY ? 1.2f : 3f) * cfg.speedScale * delta;
        if(speed <= 0f) return false;

        float vx = s.dir, vy = 0f;
        if(s.cls != FLY) {
            int tx = World.toTile(s.x), ty = World.toTile(s.y);
            int c = flowAt(s.cls, s.side, tx, ty);
            if(c >= 0 && c <= 1) {
                s.leave = true;
                return false;
            }
            if(c > 1 || c < 0) {
                if(c < 0) c = Integer.MAX_VALUE;
                int minC = c;
                for(int i = 0; i < 8; i++) {
                    int nc = flowAt(s.cls, s.side, tx + Geometry.d8[i].x, ty + Geometry.d8[i].y);
                    if(nc >= 0 && nc < minC && diagonalOpen(s.cls, s.side, tx, ty, i)) minC = nc;
                }
                float bestDot = -2f;
                for(int i = 0; i < 8; i++) {
                    int dx = Geometry.d8[i].x, dy = Geometry.d8[i].y;
                    int nc = flowAt(s.cls, s.side, tx + dx, ty + dy);
                    if(nc != minC || !diagonalOpen(s.cls, s.side, tx, ty, i)) continue;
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
        s.moveAng = ang;
        s.baseRot = Angles.moveToward(s.baseRot, ang, 10f * delta);
        return Math.abs(s.x + s.y - before) > 0.0001f;
    }

    private boolean diagonalOpen(int cls, int side, int tx, int ty, int i) {
        int dx = Geometry.d8[i].x, dy = Geometry.d8[i].y;
        if(dx == 0 || dy == 0) return true;
        return flowAt(cls, side, tx + dx, ty) >= 0 && flowAt(cls, side, tx, ty + dy) >= 0;
    }

    private void separate(float delta) {
        for(int i = 0; i < soldiers.size; i++) {
            Soldier a = soldiers.get(i);
            if(a.dead) continue;
            for(int j = i + 1; j < soldiers.size; j++) {
                Soldier b = soldiers.get(j);
                if(b.dead || layerOf(a.cls) != layerOf(b.cls)) continue;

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

    private static float legAngle(Soldier s, int i) {
        int n = s.legs.length;
        return s.baseRot + 360f / n * i + 360f / n / 2f;
    }

    private static Vec2 legHip(Soldier s, int i, Vec2 out) {
        return out.trns(legAngle(s, i), s.type.legBaseOffset).add(s.x, s.y);
    }
    
    private void initLegs(Soldier s) {
        UnitType t = s.type;
        int n = Math.max(1, t.legCount);
        s.legs = new Leg[n];
        for(int i = 0; i < n; i++) {
            Leg l = new Leg();
            float a = legAngle(s, i);
            legHip(s, i, Tmp.v5);
            l.joint.trns(a, t.legLength / 2f).add(Tmp.v5);
            l.base.trns(a, t.legLength).add(Tmp.v5);
            s.legs[i] = l;
        }
    }

    private void updateLegs(Soldier s) {
        UnitType t = s.type;
        Leg[] legs = s.legs;
        int n = legs.length;
        float len = t.legLength;
        boolean moving = s.moving;

        int div = Math.max(n / Math.max(1, t.legGroupSize), 2);
        float moveSpace = len / 1.6f / (div / 2f) * t.legMoveSpace;
        float trns = moveSpace * 0.85f * t.legForwardScl;
        Vec2 moveOffset = moving ? Tmp.v4.trns(s.moveAng, trns) : Tmp.v4.setZero();

        for(int i = 0; i < n; i++) {
            Leg l = legs[i];
            float dstRot = legAngle(s, i);
            Vec2 hip = legHip(s, i, Tmp.v5);

            l.joint.sub(hip).clampLength(t.legMinLength * len / 2f, t.legMaxLength * len / 2f).add(hip);
            l.base.sub(hip).clampLength(len * t.legMinLength, len * t.legMaxLength).add(hip);

            float stageF = (s.walk + i * t.legPairOffset) / moveSpace;
            int group = (int)stageF % div;
            boolean move = i % div == group;
            boolean side = i < n / 2;

            l.moving = move;
            l.stage = moving ? stageF % 1f : Mathf.lerpDelta(l.stage, 0f, 0.1f);
            l.group = group;

            Vec2 dest = Tmp.v1.trns(dstRot, len).add(hip).add(moveOffset);
            if(move) {
                float f = stageF % 1f;
                l.base.lerpDelta(dest, f);
                l.joint.lerpDelta(dest, f / 2f);
            }

            Vec2 jointDest = Tmp.v2;
            InverseKinematics.solve(len / 2f, len / 2f, Tmp.v6.set(l.base).sub(hip), side, jointDest);
            jointDest.add(hip);
            l.joint.lerpDelta(jointDest, t.legSpeed / 4f);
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
    
    private void placeMuzzle(Shot sh) {
        Soldier s = sh.owner;
        Weapon w = s.type.weapons.get(sh.weapon);
        float wr = s.rot - 90f + (w.rotate ? s.mrot[sh.weapon] : w.baseRotation);
        float mx = s.x + Angles.trnsx(s.rot - 90f, w.x, w.y), my = s.y + Angles.trnsy(s.rot - 90f, w.x, w.y);
        sh.x = mx + Angles.trnsx(wr, sh.sxo, sh.syo);
        sh.y = my + Angles.trnsy(wr, sh.sxo, sh.syo);
        sh.beamAng = wr + 90f + sh.aOff;
    }

    private static float beamLength(BulletType b) {
        if(b instanceof LaserBulletType lb) return lb.length;
        if(b instanceof ShrapnelBulletType sb) return sb.length;
        if(b instanceof ContinuousBulletType cb) return cb.length;
        return 0f;
    }

    private void launch(Shot sh) {
        Soldier s = sh.owner;
        Weapon w = s.type.weapons.get(sh.weapon);
        BulletType b = w.bullet;

        sh.type = b;
        sh.side = s.side;
        sh.color = s.team.color;
        sh.delay = 0f;
        sh.sxo = w.shootX + sh.xo + Mathf.range(w.xRand);
        sh.syo = w.shootY + sh.yo + Mathf.range(w.yRand);
        sh.aOff = sh.ao + Mathf.range(w.inaccuracy + b.inaccuracy);
        placeMuzzle(sh);
        float ang = sh.beamAng;

        float lifeScl = 1f;
        if(b.scaleLife && b.range > 0f) {
            lifeScl = Mathf.clamp(Mathf.dst(sh.x, sh.y, sh.aimX, sh.aimY) / b.range, 0.1f, 1f);
        }
        float speed = b.speed * (1f + Mathf.range(w.velocityRnd));
        float blen = beamLength(b);

        if(blen > 0f || speed <= 0.001f) {
            sh.beam = true;
            sh.beamLen = blen > 0f ? blen : Math.max(b.range, 24f);
            sh.maxLife = sh.life = Mathf.clamp(b.lifetime > 0f ? b.lifetime : 16f, 8f, 150f);
            sh.follow = b instanceof ContinuousBulletType;
            sh.vx = sh.vy = 0f;
            beamDamage(sh, true);
        }else{
            sh.vx = Angles.trnsx(ang, speed);
            sh.vy = Angles.trnsy(ang, speed);
            sh.maxLife = sh.life = Math.max(1f, b.lifetime * lifeScl);
            sh.beam = false;
            if(b.trailLength > 0 && b.trailWidth > 0f) sh.trail = new Trail(b.trailLength);
        }
        
        Color hc = b.hitColor != null ? b.hitColor : sh.color;
        fx(b.shootEffect, sh.x, sh.y, ang, hc);
        fx(b.smokeEffect, sh.x, sh.y, ang, hc);
        fx(w.ejectEffect, sh.x, sh.y, ang, Color.white);

        if(!shots.contains(sh)) shots.add(sh);
    }

    private float damageOf(Soldier o, float dmg, BulletType b) {
        dmg *= cfg.damageScale;
        return b.pierceArmor ? dmg : Math.max(dmg - o.type.armor, dmg * 0.25f);
    }

    private void hurt(Soldier o, float dmg) {
        if(o.dead) return;
        o.hp -= dmg;
        o.flash = 1f;
        if(o.hp <= 0f) kill(o);
    }

    private boolean canHit(Shot sh, Soldier o) {
        return !o.dead && o.side != sh.side && (o.cls == FLY ? sh.type.collidesAir : sh.type.collidesGround);
    }

    private void beamDamage(Shot sh, boolean effects) {
        float ex = sh.x + Angles.trnsx(sh.beamAng, sh.beamLen), ey = sh.y + Angles.trnsy(sh.beamAng, sh.beamLen);
        float width = sh.type instanceof LaserBulletType lb ? lb.width : 6f;
        for(int i = 0; i < soldiers.size; i++) {
            Soldier o = soldiers.get(i);
            if(!canHit(sh, o)) continue;
            float px = o.x - sh.x, py = o.y - sh.y;
            float dx = ex - sh.x, dy = ey - sh.y;
            float t = Mathf.clamp((px * dx + py * dy) / Math.max(1f, dx * dx + dy * dy), 0f, 1f);
            float d = Mathf.dst(o.x, o.y, sh.x + dx * t, sh.y + dy * t);
            if(d > Math.max(width * 0.5f, 3f) + o.hs / 2f) continue;
            impact(sh, o, o.x, o.y, effects);
        }
        if(effects) fx(sh.type.hitEffect, ex, ey, sh.beamAng, sh.type.hitColor != null ? sh.type.hitColor : sh.color);
    }

    private void impact(Shot sh, Soldier o, float x, float y, boolean effect) {
        BulletType b = sh.type;
        if(b.damage > 0f) hurt(o, damageOf(o, b.damage, b));
        if(b.knockback > 0f && !o.dead) {
            float ang = sh.beam ? sh.beamAng : Mathf.angle(sh.vx, sh.vy);
            float k = Math.min(b.knockback * 0.5f, 4f) * 8f / Math.max(8f, o.hs);
            tryMove(o, Angles.trnsx(ang, k), Angles.trnsy(ang, k));
        }
        if(effect) fx(b.hitEffect, x, y, sh.beam ? sh.beamAng : Mathf.angle(sh.vx, sh.vy), b.hitColor != null ? b.hitColor : sh.color);
    }

    private void splash(Shot sh, float x, float y) {
        BulletType b = sh.type;
        if(b.splashDamage <= 0f || b.splashDamageRadius <= 0f) return;
        for(int i = 0; i < soldiers.size; i++) {
            Soldier o = soldiers.get(i);
            if(!canHit(sh, o)) continue;
            float d = Mathf.dst(x, y, o.x, o.y) - o.hs / 2f;
            if(d > b.splashDamageRadius) continue;
            float falloff = Mathf.lerp(1f - Mathf.clamp(d / b.splashDamageRadius), 1f, 0.4f);
            hurt(o, damageOf(o, b.splashDamage * falloff, b));
        }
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

        BulletType b = sh.type;

        if(sh.beam) {
            sh.life -= delta;
            if(sh.follow && !sh.owner.dead) {
                placeMuzzle(sh);
                sh.dmgTimer -= delta;
                if(sh.dmgTimer <= 0f) {
                    sh.dmgTimer += b instanceof ContinuousBulletType cb ? Math.max(1f, cb.damageInterval) : 5f;
                    beamDamage(sh, false);
                }
            }
            return;
        }

        if(b.homingPower > 0.0001f) {
            Soldier target = null;
            float best = b.homingRange > 0f ? b.homingRange : 60f;
            for(int i = 0; i < soldiers.size; i++) {
                Soldier o = soldiers.get(i);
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
        if(sh.trail != null) sh.trail.update(sh.x, sh.y);
        
        float ang = Mathf.angle(sh.vx, sh.vy);
        Color tc = b.trailColor != null ? b.trailColor : sh.color;
        if(b.trailChance > 0f && Mathf.chanceDelta(b.trailChance)) fx(b.trailEffect, sh.x, sh.y, b.trailParam, tc);
        if(b.trailInterval > 0f) {
            sh.dmgTimer -= delta;
            if(sh.dmgTimer <= 0f) {
                sh.dmgTimer += b.trailInterval;
                fx(b.trailEffect, sh.x, sh.y, b.trailParam, tc);
            }
        }

        if(b.collides) {
            for(int i = 0; i < soldiers.size; i++) {
                Soldier o = soldiers.get(i);
                if(!canHit(sh, o) || sh.hit.contains(o)) continue;
                if(Mathf.dst(sh.x, sh.y, o.x, o.y) > o.hs / 2f + Math.max(b.hitSize, 2f) / 2f) continue;

                sh.hit.add(o);
                impact(sh, o, sh.x, sh.y, true);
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
            Color hc = b.hitColor != null ? b.hitColor : sh.color;
            fx(b.despawnEffect, sh.x, sh.y, ang, hc);
            if(b.splashDamage > 0f) fx(b.hitEffect, sh.x, sh.y, ang, hc);
            sh.life = -1f;
        }
    }

    private void kill(Soldier s) {
        s.dead = true;
        
        float intensity = Math.max(0.6f, (s.type.hitSize + s.type.legLength / 1.7f) / 2f / 8f);
        fx(s.type.deathExplosionEffect, s.x, s.y, intensity, s.team.color);
    }

    private void fx(Effect e, float x, float y, float rot, Color color) {
        fx(e, x, y, rot, color, 0);
    }

    private void fx(Effect e, float x, float y, float rot, Color color, int depth) {
        if(e == null || e == Fx.none || badEffects.contains(e) || depth > 4) return;

        if(e instanceof MultiEffect m) {
            for(Effect c : m.effects) fx(c, x, y, rot, color, depth + 1);
            return;
        }
        
        if(fxReady.add(e)) {
            try {
                e.init();
            }catch(Throwable t) {
                badEffects.add(e);
                return;
            }
        }
        if(e.lifetime <= 0f) return;

        if(effects.size >= MAX_EFFECTS) effects.remove(0);
        Fxi f = new Fxi();
        f.effect = e;
        f.x = x;
        f.y = y;
        f.rot = rot;
        f.life = 0f;
        f.lifetime = e.lifetime;
        f.color = color != null ? color : Color.white;
        f.id = fxCounter++;
        effects.add(f);
    }

    private void drawEffects() {
        for(int i = 0; i < effects.size; i++) {
            Fxi f = effects.get(i);
            try {
                f.effect.render(f.id, f.color, f.life, f.lifetime, f.rot, f.x, f.y, f.data);
            }catch(Throwable t) {
                badEffects.add(f.effect);
                f.life = f.lifetime;
                Draw.shader();
                MenuConfig.debug("[Crystallize] menu effect skipped: @", t);
            }
            Draw.reset();
        }
    }

    private void drawBattle() {
        soldiers.sort(s -> (s.cls == FLY ? 10000f : 0f) - s.y);
        for(int i = 0; i < soldiers.size; i++) drawSoldier(soldiers.get(i));

        for(int i = 0; i < shots.size; i++) {
            Shot sh = shots.get(i);
            if(sh.type != null) drawShot(sh);
        }

        drawEffects();
        Lines.stroke(1f);
        Draw.reset();
    }
    
    private boolean drawReal(Shot sh) {
        BulletType b = sh.type;
        if(drawBullet == null || badBullets.contains(b)) return false;
        try {
            Bullet bl = drawBullet;
            bl.type = b;
            bl.team = sh.owner.team;
            bl.set(sh.x, sh.y);
            float ang = sh.beam ? sh.beamAng : Mathf.angle(sh.vx, sh.vy);
            bl.vel.trns(ang, Math.max(Mathf.len(sh.vx, sh.vy), 0.001f));
            bl.lifetime = sh.maxLife;
            bl.time = Mathf.clamp(sh.maxLife - sh.life, 0f, sh.maxLife);
            b.draw(bl);
            Draw.reset();
            return true;
        }catch(Throwable t) {
            badBullets.add(b);
            Draw.shader();
            Draw.reset();
            MenuConfig.debug("[Crystallize] bullet draw fallback for @: @", b, t);
            return false;
        }
    }

    private void drawShot(Shot sh) {
        BulletType b = sh.type;

        if(sh.trail != null) {
            sh.trail.draw(b.trailColor != null ? b.trailColor : sh.color, b.trailWidth);
            Draw.reset();
        }

        if(!drawReal(sh)) drawFallback(sh);
        Draw.reset();
    }

    private void drawFallback(Shot sh) {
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
        u.elevation = s.cls == FLY ? 1f : 0f;
        u.heal();
        u.set(s.x, s.y);
        u.hitTime = s.flash;

        if(u instanceof Mechc m) {
            m.baseRotation(s.baseRot);
            m.walkTime(s.walk);
        }
        if(u instanceof Tankc k) {
            k.treadTime(s.walk);
        }
        if(u instanceof Legsc lg) {
            lg.baseRotation(s.baseRot);
            if(s.legs != null) lg.legs(s.legs);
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
        darkBuf.dispose();
    }
}