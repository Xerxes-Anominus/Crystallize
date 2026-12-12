package crystallize.world.xeno.grow;

import arc.util.Nullable;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import crystallize.util.CrystLog;
import crystallize.world.xeno.XenoBlock;
import crystallize.world.xeno.defense.XenoMender;
import crystallize.world.xeno.defense.XenoProjector;
import crystallize.world.xeno.defense.XenoTurret;
import crystallize.world.xeno.evolve.XenoEvolution;
import crystallize.world.xeno.fluid.XenoFluid;
import mindustry.type.Liquid;
import crystallize.world.xeno.fluid.XenoFluidFloor;
import crystallize.world.xeno.fluid.XenoFluidSystem;
import mindustry.Vars;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.ForceProjector;
import mindustry.world.blocks.defense.MendProjector;
import mindustry.world.blocks.defense.turrets.Turret;

public class XenoRoot extends XenoBlock {
    private static final Seq<Building> removeTmp = new Seq<>();

    public Seq<GrowEntry> growList = new Seq<>();
    public float
        minGrowTime = 5f * 60f,
        maxGrowTime = 15f * 60f;
    public int growDistance = 3;
    
    /** Declared as {@link Liquid} because the hjson parser only resolves content fields by their base class. */
    @Nullable
    public Liquid fluid;
    
    public XenoFluid fluid() {
        return fluid instanceof XenoFluid f ? f : null;
    }

    public float evolveChance = 0.4f;
    
    public float defendBoost = 1f;
    public float defendSpeed = 1f;
    public float defendRadius = 20f;

    public XenoRoot(String name) {
        super(name);
        isDuct = true;
        underBullets = true;
        solid = false;
    }

    @Override
    public void init() {
        super.init();
        
        growList.removeAll(e -> {
            boolean core = isCore(e.block);
            if(core) CrystLog.warn("XenoRoot '@': growList entry '@' is a core, and xeno blocks may not place cores. Removed.", name, e.block.name);

            return core;
        });
    }
    
    public static boolean isDefense(Block b) {
        return b instanceof XenoTurret || b instanceof XenoMender || b instanceof XenoProjector
            || b instanceof Turret || b instanceof MendProjector || b instanceof ForceProjector;
    }

    public void addGrow(Block block, float chance) {
        growList.add(new GrowEntry(block, chance));
    }
    
    public static class GrowEntry {
        public Block block;
        public float chance;

        public GrowEntry() {}

        public GrowEntry(Block block, float chance) {
            this.block = block;
            this.chance = chance;
        }
    }

    public class XenoRootBuild extends XenoBuild {
        public float growTime = Mathf.random(minGrowTime, maxGrowTime);
        public float growTimer;

        @Override
        public void updateTile() {
            super.updateTile();
            
            if(!XenoEvolution.authority()) return;
            if(growList.isEmpty() && XenoEvolution.learned(XenoRoot.this).isEmpty()) return;
            growTimer += Time.delta * (defendSpeed > 1f && defending() ? defendSpeed : 1f);

            if(growTimer < growTime) return;
            growTimer = 0f;
            growTime = Mathf.random(minGrowTime, maxGrowTime);
            tryGrow();
        }
        
        private boolean allowed(Block b) {
            if(!(b instanceof XenoPump p)) return true;
            if(!XenoFluidFloor.near(tile)) return false;

            return p.maxPerCore <= 0 || !(owner instanceof XenoCore.XenoCoreBuild c) || c.countOf(p) < p.maxPerCore;
        }
        
        private boolean defending() {
            return owner instanceof XenoCore.XenoCoreBuild c && c.alertNear(x, y, defendRadius);
        }
        
        private float weight(GrowEntry e, boolean defend) {
            if(e.block == null || e.chance <= 0f || !allowed(e.block)) return 0f;

            return defend && isDefense(e.block) ? e.chance * defendBoost : e.chance;
        }
        
        private Block pick() {
            boolean defend = defendBoost > 1f && defending();
            Seq<Block> learned = XenoEvolution.learned(XenoRoot.this);

            if(!learned.isEmpty() && (growList.isEmpty() || Mathf.chance(evolveChance))) {
                if(defend) {
                    Seq<Block> guards = learned.select(XenoRoot::isDefense);
                    if(!guards.isEmpty()) return guards.random();
                }

                return learned.random();
            }

            float total = 0f;

            for(GrowEntry e : growList) total += weight(e, defend);

            if(total <= 0f) return null;
            float r = Mathf.random(total);
            Block last = null;

            for(GrowEntry e : growList) {
                float w = weight(e, defend);
                if(w <= 0f) continue;

                last = e.block;
                if(r < w) return e.block;
                r -= w;
            }

            return last;
        }

        private boolean tryGrow() {
            if(owner == null || !owner.isValid()) return false;
            Block b = pick();

            if(b == null || isCore(b)) return false;
            int s = b.size;
            int total = s * s;
            int start = Mathf.random(total - 1);
            
            for(int i = 0; i < total; i++) {
                int idx = (start + i) % total;
                int lowX = tile.x - idx % s;
                int lowY = tile.y - idx / s;

                if(!covered(lowX, lowY, s)) continue;

                if(b instanceof XenoPump pump && pump.ignoreDistance) {
                    if(owner instanceof XenoCore.XenoCoreBuild c && c.reserved(lowX, lowY, s)) continue;

                } else if(!clear(lowX, lowY, s)) continue;

                Tile target = Vars.world.tile(lowX + (s - 1) / 2, lowY + (s - 1) / 2);
                if(target == null || !b.canPlaceOn(target, team, 0)) continue;

                replace(b, target, lowX, lowY, s);
                return true;
            }

            return false;
        }
        
        private boolean covered(int lowX, int lowY, int s) {
            for(int x = lowX; x < lowX + s; x++) {
                for(int y = lowY; y < lowY + s; y++) {
                    Tile t = Vars.world.tile(x, y);

                    if(t == null) return false;
                    if(!(t.build instanceof XenoRootBuild rb)) return false;
                    if(rb.owner != owner || rb.team != team) return false;
                }
            }

            return true;
        }
        
        private boolean clear(int lowX, int lowY, int s) {
            for(int dx = -growDistance; dx < s + growDistance; dx++) {
                for(int dy = -growDistance; dy < s + growDistance; dy++) {
                    Tile t = Vars.world.tile(dx + lowX, dy + lowY);

                    if(t == null || t.build == null) continue;
                    if(t.build instanceof XenoBuild && !(t.build instanceof XenoRootBuild)) return false;
                    if(XenoEvolution.isEvolved(t.build)) return false;
                }
            }

            return true;
        }
        
        private void replace(Block b, Tile target, int lowX, int lowY, int s) {
            XenoBuild own = owner;
            Team tm = team;
            removeTmp.clear();

            for(int x = lowX; x < lowX + s; x++) {
                for(int y = lowY; y < lowY + s; y++) {
                    Tile t = Vars.world.tile(x, y);
                    if(t != null && t.build != null) removeTmp.addUnique(t.build);
                }
            }
            
            for(Building rb : removeTmp) rb.tile.removeNet();
            removeTmp.clear();
            target.setNet(b, tm, 0);

            if(target.build == null) return;

            if(target.build instanceof XenoBuild gb) gb.owner = own;
            else if(XenoEvolution.isEvolved(target.build)) XenoEvolution.adopt(target.build, own);
            if(own instanceof XenoCore.XenoCoreBuild core) core.dependList.add(target.build);
        }

        @Override
        public void write(Writes w) {
            super.write(w);
            w.f(growTime);
            w.f(growTimer);
        }

        @Override
        public void read(Reads r, byte re) {
            super.read(r, re);
            growTime = r.f();
            growTimer = r.f();
        }
    }
}