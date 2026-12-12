package crystallize.world.xeno.grow;

import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import crystallize.util.CrystLog;
import crystallize.world.xeno.XenoBlock;
import crystallize.world.xeno.evolve.XenoEvolution;
import crystallize.world.xeno.fluid.XenoFluidFloor;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Fx;
import mindustry.content.StatusEffects;
import mindustry.content.UnitTypes;
import mindustry.entities.Effect;
import mindustry.entities.TargetPriority;
import mindustry.game.Team;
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
    public UnitType miteType = UnitTypes.alpha;
    public float miteTime = 30f * 60f;
    public float miteRadius = 30f;
    public int mites = 4;
    public boolean miteOnDeath = true;
    public float miteFreezeTime = 60f;
    
    public Block rootType = Blocks.conveyor;
    
    public float growPower = 0.1f;
    public float maxGrow = 10f;
    public float growCostBase = 1f;
    public float growCostPerTile = 0.1f;
    
    public StatusEffect infectStatus = StatusEffects.none;
    public float infectTime = 10f * 60f;
    public float infectRadius = 80f;
    public float infectChance = 0f;
    public boolean transmittable = false;
    public Effect infectEffect = Fx.none;
    
    public Block upgrade;
    public boolean canUpgrade = true;
    public float upgradeCost = 3000f;
    public float upgradePower = 0f;
    public float upgradeRetrySeconds = 1f;
    
    public boolean growOnFluidEdge = true;
    
    public boolean smartGrow = false;
    public float smartInterval = 30f;
    public int smartSamples = 48;
    public float fluidSeekRadius = 40f;
    public float exploreChance = 0.15f;
    
    public float enemyScanRadius = 60f;
    public float avoidRadius = 12f;
    
    public float reserveMax = 100f;
    public float burstAt = 1f;
    public int burstPasses = 8;
    
    public float alertSeconds = 20f;

    /**
     * Tự đăng ký với VirelithPlanetGenerator: mọi XenoCore (của bất kỳ mod nào) có generate = true
     * sẽ được generator tự nhận diện, KHÔNG cần sửa code Java hay gameplay.hjson.
     * Khoảng cách là tiến trình 0-1 tính từ startSector (0 = sát nơi người chơi, 1 = xa nhất).
     */
    public boolean generate = true;
    /** Trọng số chọn ngẫu nhiên khi nhiều loại core cùng hợp lệ; 0 = không sinh. */
    public float genWeight = 1f;
    public float genMinDistance = 0f;
    public float genMaxDistance = 1f;

    public XenoCore(String name) {
        super(name);
        flags = EnumSet.of(BlockFlag.core);
        group = BlockGroup.none;
        priority = TargetPriority.core;
    }

    @Override
    public void init() {
        super.init();

        if(rootType != null && rootType.size != 1) {
            CrystLog.warn("XenoCore '@': rootType '@' has size @, roots must be 1x1. Ignored.", name, rootType.name, rootType.size);
            rootType = null;
        }

        if(isCore(rootType)) {
            CrystLog.warn("XenoCore '@': rootType '@' is a core, and xeno blocks may not place cores. Ignored.", name, rootType.name);
            rootType = null;
        }

        if(upgrade != null && (!(upgrade instanceof XenoCore) || upgrade.size < size)) {
            CrystLog.warn("XenoCore '@': upgrade '@' must be a XenoCore that is not smaller, ignored.", name, upgrade.name);
            upgrade = null;
        }
    }
    
    static void sideTiles(Building b, Seq<Tile> out) {
        out.clear();
        int s = b.block.size;
        int x0 = b.tile.x + b.block.sizeOffset, y0 = b.tile.y + b.block.sizeOffset;

        for(int k = (s - 1) / 2; k <= s / 2; k++) {
            out.add(Vars.world.tile(x0 - 1, y0 + k));
            out.add(Vars.world.tile(x0 + s, y0 + k));
            out.add(Vars.world.tile(x0 + k, y0 - 1));
            out.add(Vars.world.tile(x0 + k, y0 + s));
        }
    }
    
    public float growCost(float cx, float cy, float wx, float wy) {
        float tiles = Mathf.dst(cx, cy, wx, wy) / Vars.tilesize;

        return Math.min(maxGrow, growCostBase + growCostPerTile * tiles);
    }

    public class XenoCoreBuild extends XenoBuild {
        public Seq<Building> dependList = new Seq<>();

        private float miteTimer;
        private float growPoint;
        private float upgradePoints;
        private float upgradeRetry;
        
        private float reserve;
        
        private float smartTimer, goalTimer;
        private Building enemy;
        private Tile lake;
        private boolean lakeReached;
        private final Seq<Cand> cands = new Seq<>();
        private final Seq<Tile> sides = new Seq<>();
        
        private float alertTimer, alertX, alertY;
        
        private int[] pending;
        private boolean needInit = true;

        public void spawnMite() {
            if(miteType == null || miteTime <= 0f) return;
            miteTimer += Time.delta;

            if(miteTimer < miteTime) return;
            miteTimer -= miteTime;
            
            if(Vars.net.client()) return;
            miteType.spawn(team, x, y);
        }

        public void spawnMiteOnDeath() {
            if(!miteOnDeath || miteType == null || mites < 1 || Vars.net.client()) return;

            for(int i = 0; i < mites; i++) {
                float rad = Mathf.random(miteRadius);
                float rot = Mathf.random(360f);
                Unit mite = miteType.spawn(team, x + rad * Mathf.cosDeg(rot), y + rad * Mathf.sinDeg(rot));

                if(mite != null && miteFreezeTime > 0f) mite.apply(StatusEffects.unmoving, miteFreezeTime);
            }
        }

        public void grow() {
            if(rootType == null) return;
            dependList.removeAll(b -> b != this && !b.isValid());

            if(dependList.isEmpty()) return;
            gain(growPower);

            if(smartGrow) smartGrowing();
            else growing();
        }
        
        private void gain(float amount) {
            float sum = growPoint + amount;
            growPoint = Math.min(sum, maxGrow);

            if(smartGrow && reserveMax > 0f) reserve = Math.min(reserve + sum - growPoint, reserveMax);
        }
        
        public void growing() {
            int n = dependList.size;
            float minCost = Math.min(growCostBase, maxGrow);

            for(int i = 0; i < n; i++) {
                Building b = dependList.get(i);
                if(!b.isValid()) continue;

                sideTiles(b, sides);

                for(int j = 0; j < sides.size; j++) {
                    if(growPoint < minCost) return;

                    Tile t = sides.get(j);
                    if(t == null || !growable(t)) continue;

                    float cost = growCost(x, y, t.worldx(), t.worldy());
                    if(growPoint < cost) continue;

                    if(!plant(t)) continue;
                    growPoint -= cost;
                }
            }
        }
        
        private boolean plant(Tile t) {
            if(t == null) return false;

            t.setNet(rootType, team, 0);
            if(t.build == null) return false;

            dependList.add(t.build);
            if(t.build instanceof XenoBuild gb) gb.owner = owner;

            return true;
        }
        
        private static final class Cand {
            final Tile tile;
            final float dist;

            Cand(Tile tile, float dist) {
                this.tile = tile;
                this.dist = dist;
            }
        }

        private void smartGrowing() {
            if(Vars.net.client()) return;
            smartTimer += Time.delta;

            if(smartTimer < smartInterval) return;
            smartTimer = 0f;

            refreshGoals();
            boolean burst = burstReady();
            boolean seek = !burst && lake != null && !lakeReached;
            boolean hasGoal = burst || seek;
            float goalX = burst ? enemy.x : seek ? lake.worldx() : 0f;
            float goalY = burst ? enemy.y : seek ? lake.worldy() : 0f;

            float pool = growPoint + (burst ? reserve : 0f);
            float minCost = Math.min(growCostBase, maxGrow);

            for(int pass = 0; pass < (burst ? Math.max(1, burstPasses) : 1) && pool >= minCost; pass++) {
                gather(burst, hasGoal, goalX, goalY);
                if(cands.isEmpty()) break;

                if(hasGoal) cands.sort(c -> c.dist);
                else cands.shuffle();

                boolean planted = false;

                for(Cand c : cands) {
                    if(pool < minCost) break;
                    float cost = growCost(x, y, c.tile.worldx(), c.tile.worldy());

                    if(pool < cost || !growable(c.tile) || !plant(c.tile)) continue;
                    pool -= cost;
                    planted = true;
                }

                if(!planted) break;
            }

            if(burst) {
                growPoint = Math.min(pool, maxGrow);
                reserve = Math.min(pool - growPoint, reserveMax);

            } else {
                growPoint = pool;
            }
        }
        
        private void refreshGoals() {
            enemy = enemyScanRadius > 0f ? Vars.indexer.findEnemyTile(team, x, y, enemyScanRadius * Vars.tilesize, b -> true) : null;
            goalTimer -= smartInterval;

            if(goalTimer > 0f) return;
            goalTimer = 600f;
            lake = fluidSeekRadius > 0f ? nearestLake() : null;
            lakeReached = lake != null && colonyNear(lake, 3f);
        }
        
        private Tile nearestLake() {
            int r = (int)fluidSeekRadius;
            Tile best = null;
            int bestDst = Integer.MAX_VALUE;

            for(int dx = -r; dx <= r; dx++) {
                for(int dy = -r; dy <= r; dy++) {
                    int d = dx * dx + dy * dy;
                    if(d > r * r || d >= bestDst) continue;

                    Tile t = Vars.world.tile(tile.x + dx, tile.y + dy);
                    if(!XenoFluidFloor.edge(t)) continue;

                    best = t;
                    bestDst = d;
                }
            }

            return best;
        }
        
        private boolean colonyNear(Tile t, float tiles) {
            float range = tiles * Vars.tilesize;

            for(Building b : dependList) {
                if(b.isValid() && Mathf.dst(b.x, b.y, t.worldx(), t.worldy()) <= range + b.block.size * Vars.tilesize / 2f) return true;
            }

            return false;
        }
        
        private boolean burstReady() {
            return reserveMax > 0f && enemy != null && enemy.isValid() && reserve >= reserveMax * burstAt;
        }
        
        private boolean enemyNear(float wx, float wy) {
            if(enemy == null || avoidRadius <= 0f) return false;

            return Vars.indexer.findEnemyTile(team, wx, wy, avoidRadius * Vars.tilesize, b -> true) != null;
        }
        
        private void gather(boolean burst, boolean hasGoal, float goalX, float goalY) {
            cands.clear();
            int n = dependList.size;
            boolean all = burst || n <= smartSamples;
            int samples = all ? n : smartSamples;

            for(int i = 0; i < samples; i++) {
                Building b = dependList.get(all ? i : Mathf.random(n - 1));
                if(b == null || !b.isValid()) continue;

                float from = hasGoal ? Mathf.dst(b.x, b.y, goalX, goalY) : 0f;
                sideTiles(b, sides);

                for(int j = 0; j < sides.size; j++) {
                    Tile t = sides.get(j);
                    if(t == null || !growable(t)) continue;

                    float cx = t.worldx(), cy = t.worldy();
                    float d = hasGoal ? Mathf.dst(cx, cy, goalX, goalY) : 0f;
                    
                    if(hasGoal && d >= from && (burst || !Mathf.chance(exploreChance))) continue;
                    if(!burst && enemyNear(cx, cy)) continue;

                    cands.add(new Cand(t, d));
                }
            }
        }

        @Override
        public void colonyAttacked(Building hit) {
            alertTimer = alertSeconds * 60f;
            alertX = hit.x;
            alertY = hit.y;
        }
        
        public boolean alertNear(float wx, float wy, float tiles) {
            return alertTimer > 0f && Mathf.dst(wx, wy, alertX, alertY) <= tiles * Vars.tilesize;
        }

        private boolean growable(Tile t) {
            if(t == null || t.build != null || t.solid()) return false;
            
            if(XenoFluidFloor.is(t)) return growOnFluidEdge && XenoFluidFloor.edge(t);

            return !t.floor().isDeep() && !t.floor().isLiquid;
        }
        
        public boolean upgradeable() {
            return canUpgrade && upgrade != null;
        }
        
        public void addGrow(float amount) {
            gain(amount);
        }
        
        public void addUpgrade(float amount) {
            if(!upgradeable()) return;
            upgradePoints = Math.min(upgradePoints + amount, upgradeCost);
        }
        
        public int countOf(Block b) {
            int n = 0;

            for(Building d : dependList) {
                if(d.block == b && d.isValid()) n++;
            }

            return n;
        }
        
        public boolean reserved(int lowX, int lowY, int s) {
            if(!upgradeable()) return false;
            int x0 = tile.x + upgrade.sizeOffset, y0 = tile.y + upgrade.sizeOffset;

            return lowX < x0 + upgrade.size && lowX + s > x0 && lowY < y0 + upgrade.size && lowY + s > y0;
        }
        
        private boolean roomFor(Block next) {
            for(int dx = 0; dx < next.size; dx++) {
                for(int dy = 0; dy < next.size; dy++) {
                    Tile t = Vars.world.tile(tile.x + next.sizeOffset + dx, tile.y + next.sizeOffset + dy);

                    if(t == null || t.floor().isDeep()) return false;
                    Building b = t.build;

                    if(b == this) continue;

                    if(b == null) {
                        if(t.block() != Blocks.air && !t.block().alwaysReplace) return false;

                    } else if(!(b instanceof XenoRoot.XenoRootBuild) || !dependList.contains(b, true)) {
                        return false;
                    }
                }
            }

            return true;
        }

        private void upgrading() {
            if(!upgradeable() || Vars.net.client() || upgradePoints < upgradeCost) return;
            upgradeRetry -= Time.delta;

            if(upgradeRetry > 0f) return;
            upgradeRetry = upgradeRetrySeconds * 60f;

            if(!roomFor(upgrade)) return;
            
            for(int dx = 0; dx < upgrade.size; dx++) {
                for(int dy = 0; dy < upgrade.size; dy++) {
                    Tile t = Vars.world.tile(tile.x + upgrade.sizeOffset + dx, tile.y + upgrade.sizeOffset + dy);

                    if(t != null && t.build instanceof XenoRoot.XenoRootBuild rb) {
                        dependList.remove(rb, true);
                        rb.tile.removeNet();
                    }
                }
            }

            upgradeTo(upgrade);
        }
        
        private void upgradeTo(Block next) {
            if(!isValid() || Vars.net.client()) return;
            Seq<Building> colony = new Seq<>(dependList);
            float points = growPoint, mites = miteTimer, left = upgradePoints - upgradeCost;
            Tile t = tile;
            Team tm = team;

            t.removeNet();
            t.setNet(next, tm, 0);

            if(!(t.build instanceof XenoCoreBuild core)) {
                CrystLog.warn("XenoCore '@' could not turn into '@'.", name, next.name);
                return;
            }

            core.growPoint = Math.min(points, ((XenoCore)next).maxGrow);
            core.miteTimer = mites;
            core.upgradePoints = Math.max(0f, left);

            for(Building b : colony) {
                if(b == this || b == null || !b.isValid() || b == core) continue;

                core.dependList.addUnique(b);
                if(b instanceof XenoBuild x) x.owner = core;
                else XenoEvolution.setOwner(b, core);
            }
        }
        
        private void initList() {
            if(!needInit) return;
            needInit = false;

            if(owner == null) owner = this;
            if(!dependList.contains(this)) dependList.insert(0, this);
            if(pending == null) return;

            for(int p : pending) {
                Tile t = Vars.world.tile(p);
                if(t == null || t.build == null) continue;
                if(dependList.contains(t.build)) continue;

                dependList.add(t.build);
                if(t.build instanceof XenoBuild b) b.owner = this;
                else XenoEvolution.setOwner(t.build, this);
            }

            pending = null;
        }
        
        public void infect() {
            if(infectEffect == null || infectTime < 0f || infectRadius < 0f) return;
            if(!dead || infectChance < 0f || !Mathf.chance(infectChance)) return;

            Groups.unit.intersect(x - infectRadius, y - infectRadius, 2f * infectRadius, 2f * infectRadius).each(unit -> {
                if(unit.team != team && Mathf.dst(unit.x, unit.y, x, y) < infectRadius) {
                    unit.apply(infectStatus, infectTime);
                    infectEffect.at(x, y);
                }
            });
        }
        
        public void removeOwner() {
            for(int i = dependList.size - 1; i >= 0; i--) {
                if(dependList.get(i) instanceof XenoBuild build) build.owner = null;
            }
        }

        @Override
        public void created() {
            super.created();

            if(owner == null) owner = this;
            if(!dependList.contains(this)) dependList.insert(0, this);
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
            if(alertTimer > 0f) alertTimer -= Time.delta;
            spawnMite();
            grow();
            addUpgrade(upgradePower * Time.delta);
            upgrading();
        }

        @Override
        public byte version() {
            return 4;
        }

        @Override
        public void write(Writes w) {
            super.write(w);
            w.f(miteTimer);
            w.f(growPoint);
            w.f(upgradePoints);
            w.f(reserve);
            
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
            if(re >= 1 && re < 3) r.f();
            if(re >= 2) upgradePoints = r.f();
            if(re >= 4) reserve = r.f();
            int s = r.i();
            pending = new int[s];

            for(int i = 0; i < s; i++) pending[i] = r.i();
            dependList.clear();
            needInit = true;
        }
    }
}