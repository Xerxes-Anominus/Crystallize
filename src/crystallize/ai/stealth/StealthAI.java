package crystallize.ai.stealth;

import static mindustry.Vars.*;

import arc.math.geom.Vec2;
import arc.struct.IntSeq;
import arc.util.Time;
import crystallize.type.unit.XenoUnitType;
import mindustry.ai.Pathfinder;
import mindustry.entities.units.AIController;
import mindustry.entities.units.WeaponMount;
import mindustry.gen.Teamc;
import mindustry.gen.WaterMovec;
import mindustry.world.Tile;
import mindustry.world.blocks.storage.CoreBlock.CoreBuild;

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
    
    private int radarCount;
    private float[] radarX, radarY, radarRange2, radarWeight;
    private int clearance, startX, startY;
    private CoreBuild goalCore;
    
    private static final int[] DX = {1, 0, -1, 0, 1, -1, -1, 1};
    private static final int[] DY = {0, 1, 0, -1, 1, 1, -1, -1};
    private static final float DIAGONAL_COST = 1.4142f;
    private static final NodeHeap heap = new NodeHeap();

    private static float[] gCost = new float[0];
    private static int[] cameFrom = new int[0], stamp = new int[0], closed = new int[0];
    
    private static int curStamp = 0;
    private static float lastPathTime = -1f;
    
    protected boolean hidden() {
        return unit.type instanceof XenoUnitType t && t.isCloaked(unit);
    }

    @Override
    public Teamc findTarget(float x, float y, float range, boolean air, boolean ground) {
        if(hidden()) {
            CoreBuild core = unit.closestEnemyCore();
            if(core != null && ground && core.within(x, y, range + core.hitSize() / 2f)) return core;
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
        if(hidden()) {
            if(target != null && !(target instanceof CoreBuild)) target = null;

            for(WeaponMount m : unit.mounts) {
                if(m.target != null && !(m.target instanceof CoreBuild)) m.target = null;
            }
        }

        super.updateTargeting();
    }

    @Override
    public void updateMovement() {
        CoreBuild core = unit.closestEnemyCore();

        if(core == null) return;

        if(unit.within(core, unit.range() / 1.3f + core.block.size * tilesize / 2f)) {
            target = core;

            for(WeaponMount mount : unit.mounts) {
                if(mount.weapon.controllable && mount.weapon.bullet.collidesGround) {
                    mount.target = core;
                }
            }
        }

        if(!unit.within(core, unit.type.range * stopRangeScale)) {
            followSafePath(core);
        }

        faceTarget();
    }
    
    private static boolean takePathSlot() {
        if(lastPathTime == Time.time) return false;
        lastPathTime = Time.time;

        return true;
    }

    protected void followSafePath(CoreBuild core) {
        RadarTracker.scan();
        repathTimer += Time.delta;

        boolean needPath = repathTimer >= repathInterval
            || seenVersion != RadarTracker.version()
            || pathCore != core
            || (!failed && (path == null || pathIdx >= path.size));

        if(needPath && takePathSlot()) {
            repathTimer = 0f;
            seenVersion = RadarTracker.version();
            pathCore = core;
            failed = !computePath(core);
        }

        if(path == null || pathIdx >= path.size) {
            pathfind(Pathfinder.fieldCore);
            return;
        }

        int w = world.width();
        float wx = 0f, wy = 0f;
        
        while(pathIdx < path.size) {
            int p = path.get(pathIdx);
            wx = (p % w) * tilesize;
            wy = (p / w) * tilesize;

            if(unit.within(wx, wy, tilesize * 0.8f)) pathIdx++;
            else break;
        }

        if(pathIdx >= path.size) return;
        
        if(!unit.within(wx, wy, tilesize * 6f)) repathTimer = repathInterval;
        vec.set(wx - unit.x, wy - unit.y).setLength(unit.speed());
        unit.movePref(vec);
    }
    
    protected boolean passable(int x, int y) {
        Tile t = world.tile(x, y);

        if(t == null) return false;
        if(goalCore != null && t.build == goalCore) return true;
        if(unit.isFlying()) return true;
        if(unit.type.allowLegStep) return !t.legSolid();
        if(unit instanceof WaterMovec) return t.floor().isLiquid && !t.solid();
        if(t.build != null && t.team() == unit.team && t.block().teamPassable) return true;

        return !t.solid() && !t.floor().isDeep();
    }
    
    protected boolean walkable(int x, int y) {
        if(!passable(x, y)) return false;
        
        if(clearance <= 0 || Math.abs(x - startX) <= 1 && Math.abs(y - startY) <= 1) return true;

        for(int i = -clearance; i <= clearance; i++) {
            for(int j = -clearance; j <= clearance; j++) {
                if((i != 0 || j != 0) && !passable(x + i, y + j)) return false;
            }
        }

        return true;
    }
    
    protected float dangerAt(int x, int y) {
        float wx = x * tilesize, wy = y * tilesize, worst = 0f;

        for(int i = 0; i < radarCount; i++) {
            float dx = wx - radarX[i], dy = wy - radarY[i];
            if(dx * dx + dy * dy < radarRange2[i] && radarWeight[i] > worst) worst = radarWeight[i];
        }

        return worst * dangerPenalty;
    }
    
    protected boolean computePath(CoreBuild core) {
        Tile start = unit.tileOn();

        if(start == null || core == null) return false;
        int w = world.width(), h = world.height();
        ensureBuffers(w * h);
        loadRadars();

        goalCore = core;
        clearance = Math.max(0, (int)Math.floor(unit.hitSize / tilesize / 2f));
        startX = start.x;
        startY = start.y;

        int found = search(core, w, h);

        if(found < 0) return false;
        path = buildPath(found);
        pathIdx = Math.min(1, path.size - 1);

        return true;
    }

    private static void ensureBuffers(int n) {
        if(gCost.length >= n) return;

        gCost = new float[n];
        cameFrom = new int[n];
        stamp = new int[n];
        closed = new int[n];
    }
    
    private void loadRadars() {
        float margin = unit.hitSize / 2f + dangerMargin * tilesize;
        int count = 0;

        for(RadarTracker.Radar r : RadarTracker.all()) {
            if(r.team != unit.team) count++;
        }

        radarX = new float[count];
        radarY = new float[count];
        radarRange2 = new float[count];
        radarWeight = new float[count];
        radarCount = 0;

        for(RadarTracker.Radar r : RadarTracker.all()) {
            if(r.team == unit.team) continue;
            float range = r.radius + margin;

            radarX[radarCount] = r.x;
            radarY[radarCount] = r.y;
            radarRange2[radarCount] = range * range;
            radarWeight[radarCount] = r.active ? 1f : inactiveDangerScale;
            radarCount++;
        }
    }
    
    private int search(CoreBuild core, int w, int h) {
        int goalX = core.tile.x, goalY = core.tile.y;
        float coreHalf = core.block.size / 2f;

        curStamp++;
        heap.clear();
        int s = startX + startY * w;
        stamp[s] = curStamp;
        gCost[s] = 0f;
        cameFrom[s] = -1;
        heap.push(s, 0f);

        int expanded = 0;

        while(!heap.isEmpty() && expanded < maxExpand) {
            int cur = heap.pop();
            if(closed[cur] == curStamp) continue;
            closed[cur] = curStamp;
            expanded++;

            int cx = cur % w, cy = cur / w;
            Tile ct = world.tile(cx, cy);
            if(ct != null && ct.build == core) return cur;

            for(int d = 0; d < 8; d++) {
                int nx = cx + DX[d], ny = cy + DY[d];
                if(nx < 0 || ny < 0 || nx >= w || ny >= h) continue;

                int ni = nx + ny * w;
                if(closed[ni] == curStamp) continue;
                if(!walkable(nx, ny)) continue;

                boolean diagonal = d >= 4;
                if(diagonal && !(passable(cx + DX[d], cy) && passable(cx, cy + DY[d]))) continue;

                float step = (diagonal ? DIAGONAL_COST : 1f) * (1f + dangerAt(nx, ny));
                float cost = gCost[cur] + step;

                if(stamp[ni] != curStamp || cost < gCost[ni]) {
                    stamp[ni] = curStamp;
                    gCost[ni] = cost;
                    cameFrom[ni] = cur;
                    
                    float ddx = Math.abs(nx - goalX), ddy = Math.abs(ny - goalY);
                    float estimate = (ddx + ddy) - 0.5858f * Math.min(ddx, ddy) - coreHalf;
                    heap.push(ni, cost + Math.max(0f, estimate));
                }
            }
        }

        return -1;
    }
    
    private static IntSeq buildPath(int end) {
        IntSeq out = new IntSeq();

        for(int c = end; c != -1; c = cameFrom[c]) out.add(c);
        out.reverse();

        return out;
    }
}