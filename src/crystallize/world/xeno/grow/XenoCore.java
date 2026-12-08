package crystallize.world.xeno.grow;
import java.util.ArrayList;
import java.util.List;
import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import crystallize.world.xeno.XenoBlock;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.content.UnitTypes;
import mindustry.entities.Effect;
import mindustry.entities.TargetPriority;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BlockGroup;
public class XenoCore extends XenoBlock {
    private static final int[][] DIRS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    public XenoCore(String name) {
        super(name);
        flags = EnumSet.of(BlockFlag.core);
        group = BlockGroup.none;
        priority = TargetPriority.core;
    }
    public UnitType miteType = UnitTypes.alpha;
    public float miteTime = 30f * 60f;
    public float miteRadius = 30f;
    public int mites = 4;
    public boolean miteOnDeath = true;
    public float miteFreezeTime = 60f;
    public Block rootType = Blocks.conveyor;
    public float growPower = 0.1f;
    public float maxGrow = 10f;
    public float growChance = 0.6f;
    public int growTries = 6;
    public float growCostBase = 1f;
    public float growCostPerTile = 0.1f;
    public float growCost(float cx, float cy, float wx, float wy) {
        float tiles = Mathf.dst(cx, cy, wx, wy) / Vars.tilesize;
        return Math.min(maxGrow, growCostBase + growCostPerTile * tiles);
    }
    public StatusEffect infectStatus = StatusEffects.none;
    public float infectTime = 10f * 60f;
    public float infectRadius = 80f;
    public float infectChance = 0f;
    public boolean transmittable = false;
    public Effect infectEffect = Fx.none;
    public class XenoCoreBuild extends XenoBuild {
        private float miteTimer;
        private float growPoint;
        public List<Building> dependList = new ArrayList<>();
        private int[] pending;
        private boolean needInit = true;
        public void spawnMite() {
            if(miteType == null || miteTime <= 0f) return;
            miteTimer += Time.delta;
            if(miteTimer < miteTime) return;
            miteTimer -= miteTime;
            miteType.spawn(team, x, y);
        }
        public void spawnMiteOnDeath() {
            if(!miteOnDeath) return;
            if(miteType == null) return;
            if(mites < 1) return;
            for(int i = 0; i < mites; i++) {
                float
                rad = Mathf.random(miteRadius),
                rot = Mathf.random(360f),
                spawnX = x + rad * Mathf.cosDeg(rot),
                spawnY = y + rad * Mathf.sinDeg(rot);
                Unit mite = miteType.spawn(team, spawnX, spawnY);
                if(mite != null && miteFreezeTime > 0f) mite.apply(StatusEffects.unmoving, miteFreezeTime);
            }
        }
        public void growPoint() {
            growPoint = Math.min(growPoint + growPower, maxGrow);
        }
        private boolean growable(float growX, float growY) {
            Tile t = Vars.world.tileWorld(growX, growY);
            if(t == null) return false;
            if(t.build != null) return false;
            if(t.solid()) return false;
            if(t.floor().isDeep()) return false;
            if(t.floor().isLiquid) return false;
            return true;
        }
        public void growing() {
            int n = dependList.size();
            if(n == 0) return;
            float minCost = Math.min(growCostBase, maxGrow);
            for(int k = 0; k < growTries && growPoint >= minCost; k++) {
                Building b = dependList.get(Mathf.random(n - 1));
                if(b == null || !b.isValid()) continue;
                if(!Mathf.chance(growChance)) continue;
                float off = 8f * (b.block.size + 1) / 2f;
                int[] order = {0, 1, 2, 3};
                for(int i = 3; i > 0; i--) {
                    int r = Mathf.random(i);
                    int tmp = order[i];
                    order[i] = order[r];
                    order[r] = tmp;
                }
                for(int j = 0; j < 4; j++) {
                    int[] d = DIRS[order[j]];
                    float
                    gx = b.x + off * d[0],
                    gy = b.y + off * d[1];
                    if(!growable(gx, gy)) continue;
                    float cost = growCost(x, y, gx, gy);
                    if(growPoint < cost) continue;
                    Tile t = Vars.world.tileWorld(gx, gy);
                    t.setBlock(rootType, team);
                    if(t.build == null) continue;
                    dependList.add(t.build);
                    growPoint -= cost;
                    if(t.build instanceof XenoBuild gb) {
                        gb.owner = owner;
                    }
                    break;                              
                }
            }
        }
        public void grow() {
            if(rootType == null) return;
            dependList.removeIf(b -> b != this && !b.isValid());
            if(dependList.isEmpty()) return;
            growPoint();
            growing();
        }
        private void initList() {
            if(!needInit) return;
            needInit = false;
            if(owner == null) owner = this;
            if(!dependList.contains(this)) dependList.add(0, this);
            if(pending != null) {
                for(int p : pending) {
                    Tile t = Vars.world.tile(p);
                    if(t == null || t.build == null) continue;
                    if(dependList.contains(t.build)) continue;
                    dependList.add(t.build);
                    if(t.build instanceof XenoBuild b) b.owner = this;
                }
                pending = null;
            }
        }
        public void infect() {
            if(infectEffect == null) return;
            if(infectTime < 0f) return;
            if(infectRadius < 0f) return;
            if(!dead) return;
            if(infectChance < 0f) return;
            if(!Mathf.chance(infectChance)) return;
            Groups.unit.intersect(x - infectRadius, y - infectRadius, 2f * infectRadius, 2f * infectRadius).each(unit -> {
                if(unit.team != team && Mathf.dst(unit.x, unit.y, x, y) < infectRadius) {
                    unit.apply(infectStatus, infectTime);
                    infectEffect.at(x, y);
                }
            });
        }
        public void removeOwner() {
            if(dependList.isEmpty()) return;
            for(int i = dependList.size() - 1; i >= 0; i--) {
                if(dependList.get(i) instanceof XenoBuild build) {
                    build.owner = null;
                }
            }
        }
        @Override
        public void created() {
            super.created();
            if(owner == null) owner = this;
            if(!dependList.contains(this)) dependList.add(0, this);
        }
        @Override
        public void killed() {
            super.killed();
            removeOwner();
            spawnMiteOnDeath();
            infect();
        }
        @Override
        public void updateTile() {
            initList();
            super.updateTile();
            spawnMite();
            grow();
        }
        @Override
        public void write(Writes w) {
            super.write(w);
            w.f(miteTimer);
            w.f(growPoint);
            int count = 0;
            for(Building b : dependList) {
                if(b != this && b.isValid()) count++;
            }
            w.i(count);
            for(Building b : dependList) {
                if(b != this && b.isValid()) w.i(b.tile.pos());
            }
        }
        @Override
        public void read(Reads r, byte re) {
            super.read(r, re);
            miteTimer = r.f();
            growPoint = r.f();
            int s = r.i();
            pending = new int[s];
            for(int i = 0; i < s; i++) pending[i] = r.i();
            dependList.clear();
            needInit = true;
        }
    }
}
