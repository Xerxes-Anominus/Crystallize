package crystallize.ai;

import arc.math.geom.Vec2;
import arc.struct.IntSeq;
import arc.struct.Seq;
import arc.util.Time;
import crystallize.type.unit.XenoUnitType;
import crystallize.world.block.defense.TileRadar;
import mindustry.ai.Pathfinder;
import mindustry.content.StatusEffects;
import mindustry.entities.units.AIController;
import mindustry.entities.units.WeaponMount;
import mindustry.game.Team;
import mindustry.gen.Groups;
import mindustry.gen.Teamc;
import mindustry.gen.WaterMovec;
import mindustry.world.Tile;
import mindustry.world.blocks.storage.CoreBlock.CoreBuild;

import java.util.Arrays;

import static mindustry.Vars.*;

public class StealthAI extends AIController {
    public float dangerPenalty = 60f;
    public float inactiveDangerScale = 0.6f;
    public float dangerMargin = 1.5f;
    public float repathInterval = 90f;
    public int maxExpand = 60000;
    public float stopRangeScale = 0.5f;
    
    protected IntSeq path;
    protected int pathIdx;
    protected float repathTimer = 9999f;
    protected int seenVersion = -1;
    protected boolean failed;
    protected CoreBuild pathCore;
    protected final Vec2 vec = new Vec2();
    
    static class Radar {
        Team team;
        float x, y, r;
        boolean active;
    }

    static final Seq<Radar> radars = new Seq<>();
    static float lastScan = -999f;
    static int scanSig = 0, lastSig = 0, radarVersion = 0;

    static void scanRadars() {
        if (Time.time >= lastScan && Time.time - lastScan < 30f) return;
        lastScan = Time.time;
        radars.clear();
        scanSig = 1;

        Groups.build.each(b -> {
            if (!(b instanceof TileRadar.TileRadarBuild) || !b.isValid()) return;
            TileRadar block = (TileRadar) b.block;
            
            if (block.markEffect == StatusEffects.none) return;

            Radar r = new Radar();
            r.team = b.team;
            r.x = b.x;
            r.y = b.y;
            r.r = block.radius;
            r.active = b.enabled && b.efficiency > 0f;
            radars.add(r);
            
            scanSig = 31 * scanSig + b.tile.pos();
            scanSig = 31 * scanSig + Float.floatToIntBits(block.radius);
        });

        if (scanSig != lastSig) {
            lastSig = scanSig;
            radarVersion++;
        }
    }
    
    static float lastPathTime = -1f;

    static boolean takePathSlot() {
        if (lastPathTime == Time.time) return false;
        lastPathTime = Time.time;
        return true;
    }
    
    static float[] gCost = new float[0];
    static int[] cameFrom = new int[0], stamp = new int[0], closed = new int[0];
    static int curStamp = 0;
    static int[] heapNode = new int[1024];
    static float[] heapKey = new float[1024];
    static int heapSize = 0;

    static final int[] DX = {1, 0, -1, 0, 1, -1, -1, 1};
    static final int[] DY = {0, 1, 0, -1, 1, 1, -1, -1};

    static void ensure(int n) {
        if (gCost.length >= n) return;
        gCost = new float[n];
        cameFrom = new int[n];
        stamp = new int[n];
        closed = new int[n];
    }

    static void push(int node, float key) {
        if (heapSize == heapNode.length) {
            heapNode = Arrays.copyOf(heapNode, heapSize * 2);
            heapKey = Arrays.copyOf(heapKey, heapSize * 2);
        }
        int i = heapSize++;
        while (i > 0) {
            int p = (i - 1) >> 1;
            if (heapKey[p] <= key) break;
            heapNode[i] = heapNode[p];
            heapKey[i] = heapKey[p];
            i = p;
        }
        heapNode[i] = node;
        heapKey[i] = key;
    }

    static int pop() {
        int top = heapNode[0];
        heapSize--;
        if (heapSize > 0) {
            int node = heapNode[heapSize];
            float key = heapKey[heapSize];
            int i = 0;
            while (true) {
                int c = 2 * i + 1;
                if (c >= heapSize) break;
                if (c + 1 < heapSize && heapKey[c + 1] < heapKey[c]) c++;
                if (heapKey[c] >= key) break;
                heapNode[i] = heapNode[c];
                heapKey[i] = heapKey[c];
                i = c;
            }
            heapNode[i] = node;
            heapKey[i] = key;
        }
        return top;
    }
    
    protected int nr, clear, sx, sy;
    protected float[] rx, ry, rr2, rw;
    protected CoreBuild goalCore;
    
    protected boolean hidden() {
        return unit.type instanceof XenoUnitType && ((XenoUnitType) unit.type).isCloaked(unit);
    }

    @Override
    public Teamc findTarget(float x, float y, float range, boolean air, boolean ground) {
        if (hidden()) {
            CoreBuild core = unit.closestEnemyCore();
            if (core != null && ground && core.within(x, y, range + core.hitSize() / 2f)) return core;
            return null;
        }
        return super.findTarget(x, y, range, air, ground);
    }

    @Override
    public boolean shouldShoot() {
        return !hidden() || target instanceof CoreBuild;
    }

    @Override
    public void updateTargeting() {
        if (hidden()) {
            if (target != null && !(target instanceof CoreBuild)) target = null;
            for (WeaponMount m : unit.mounts) {
                if (m.target != null && !(m.target instanceof CoreBuild)) m.target = null;
            }
        }
        super.updateTargeting();
    }
    
    @Override
    public void updateMovement() {
        CoreBuild core = unit.closestEnemyCore();
        if (core == null) return;

        if (unit.within(core, unit.range() / 1.3f + core.block.size * tilesize / 2f)) {
            target = core;
            for (WeaponMount mount : unit.mounts) {
                if (mount.weapon.controllable && mount.weapon.bullet.collidesGround) {
                    mount.target = core;
                }
            }
        }

        if (!unit.within(core, unit.type.range * stopRangeScale)) {
            followSafePath(core);
        }

        faceTarget();
    }

    protected void followSafePath(CoreBuild core) {
        scanRadars();
        repathTimer += Time.delta;

        boolean need = repathTimer >= repathInterval
            || seenVersion != radarVersion
            || pathCore != core
            || (!failed && (path == null || pathIdx >= path.size));

        if (need && takePathSlot()) {
            repathTimer = 0f;
            seenVersion = radarVersion;
            pathCore = core;
            failed = !computePath(core);
        }

        if (path == null || pathIdx >= path.size) {
            pathfind(Pathfinder.fieldCore);
            return;
        }

        int w = world.width();
        float wx = 0f, wy = 0f;
        while (pathIdx < path.size) {
            int p = path.get(pathIdx);
            wx = (p % w) * tilesize;
            wy = (p / w) * tilesize;
            if (unit.within(wx, wy, tilesize * 0.8f)) pathIdx++;
            else break;
        }
        if (pathIdx >= path.size) return;
        
        if (!unit.within(wx, wy, tilesize * 6f)) repathTimer = repathInterval;

        vec.set(wx - unit.x, wy - unit.y).setLength(unit.speed());
        unit.movePref(vec);
    }
    
    protected boolean passable(int x, int y) {
        Tile t = world.tile(x, y);
        if (t == null) return false;
        if (goalCore != null && t.build == goalCore) return true;
        if (unit.isFlying()) return true;
        if (unit.type.allowLegStep) return !t.legSolid();
        if (unit instanceof WaterMovec) return t.floor().isLiquid && !t.solid();
        if (t.build != null && t.team() == unit.team && t.block().teamPassable) return true;
        return !t.solid() && !t.floor().isDeep();
    }
    
    protected boolean walkable(int x, int y) {
        if (!passable(x, y)) return false;
        if (clear <= 0 || Math.abs(x - sx) <= 1 && Math.abs(y - sy) <= 1) return true;
        for (int i = -clear; i <= clear; i++) {
            for (int j = -clear; j <= clear; j++) {
                if ((i != 0 || j != 0) && !passable(x + i, y + j)) return false;
            }
        }
        return true;
    }
    
    protected float dangerAt(int x, int y) {
        float wx = x * tilesize, wy = y * tilesize, best = 0f;
        for (int i = 0; i < nr; i++) {
            float dx = wx - rx[i], dy = wy - ry[i];
            if (dx * dx + dy * dy < rr2[i] && rw[i] > best) best = rw[i];
        }
        return best * dangerPenalty;
    }

    protected boolean computePath(CoreBuild core) {
        Tile start = unit.tileOn();
        if (start == null || core == null) return false;

        int w = world.width(), h = world.height();
        ensure(w * h);
        
        float margin = unit.hitSize / 2f + dangerMargin * tilesize;
        int count = 0;
        for (Radar r : radars) if (r.team != unit.team) count++;
        rx = new float[count];
        ry = new float[count];
        rr2 = new float[count];
        rw = new float[count];
        nr = 0;
        for (Radar r : radars) {
            if (r.team == unit.team) continue;
            rx[nr] = r.x;
            ry[nr] = r.y;
            float rr = r.r + margin;
            rr2[nr] = rr * rr;
            rw[nr] = r.active ? 1f : inactiveDangerScale;
            nr++;
        }

        goalCore = core;
        clear = Math.max(0, (int) Math.floor(unit.hitSize / tilesize / 2f));
        sx = start.x;
        sy = start.y;
        int gx = core.tile.x, gy = core.tile.y;
        float coreHalf = core.block.size / 2f;

        curStamp++;
        heapSize = 0;

        int s = sx + sy * w;
        stamp[s] = curStamp;
        gCost[s] = 0f;
        cameFrom[s] = -1;
        push(s, 0f);

        int expanded = 0, found = -1;

        while (heapSize > 0 && expanded < maxExpand) {
            int cur = pop();
            if (closed[cur] == curStamp) continue;
            closed[cur] = curStamp;
            expanded++;

            int cx = cur % w, cy = cur / w;
            Tile ct = world.tile(cx, cy);
            if (ct != null && ct.build == core) {
                found = cur;
                break;
            }

            for (int d = 0; d < 8; d++) {
                int nx = cx + DX[d], ny = cy + DY[d];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                int ni = nx + ny * w;
                if (closed[ni] == curStamp) continue;
                if (!walkable(nx, ny)) continue;
                if (d >= 4 && !(passable(cx + DX[d], cy) && passable(cx, cy + DY[d]))) continue;

                float step = (d >= 4 ? 1.4142f : 1f) * (1f + dangerAt(nx, ny));
                float ng = gCost[cur] + step;
                if (stamp[ni] != curStamp || ng < gCost[ni]) {
                    stamp[ni] = curStamp;
                    gCost[ni] = ng;
                    cameFrom[ni] = cur;

                    float ddx = Math.abs(nx - gx), ddy = Math.abs(ny - gy);
                    float hh = (ddx + ddy) - 0.5858f * Math.min(ddx, ddy) - coreHalf;
                    push(ni, ng + Math.max(0f, hh));
                }
            }
        }

        if (found < 0) return false;

        IntSeq out = new IntSeq();
        for (int c = found; c != -1; c = cameFrom[c]) out.add(c);
        out.reverse();

        path = out;
        pathIdx = Math.min(1, out.size - 1);
        return true;
    }
}