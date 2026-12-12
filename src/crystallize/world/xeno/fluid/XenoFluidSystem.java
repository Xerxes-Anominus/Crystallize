package crystallize.world.xeno.fluid;

import arc.Core;
import arc.Events;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import crystallize.type.unit.XenoCrystalType;
import crystallize.world.xeno.evolve.XenoEvolution;
import crystallize.world.xeno.grow.XenoRoot;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.ctype.MappableContent;
import mindustry.entities.Puddles;
import mindustry.entities.Units;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.UnitDestroyEvent;
import mindustry.game.Team;
import mindustry.game.Teams.TeamData;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Legsc;
import mindustry.gen.Puddle;
import mindustry.gen.Unit;
import mindustry.world.Block;
import mindustry.world.Tile;

public final class XenoFluidSystem {
    private static final float BUILD_STEP = 30f, UNIT_STEP = 10f;

    private static final Seq<Building> victims = new Seq<>();
    private static final Seq<XenoFluid> fluids = new Seq<>();
    private static boolean hooked;
    private static float buildTimer, unitTimer;

    private XenoFluidSystem() {}
    
    static void hook() {
        if(hooked) return;
        hooked = true;

        Events.run(Trigger.update, XenoFluidSystem::update);
        Events.on(UnitDestroyEvent.class, e -> onUnitDestroyed(e.unit));
    }
    
    public static XenoFluid specAt(Tile t) {
        if(t == null) return null;

        if(t.floor() instanceof XenoFluidFloor f && f.fluid() != null) return f.fluid();
        Puddle p = Puddles.get(t);

        if(p != null && p.liquid instanceof XenoFluid f && p.amount >= f.minPuddle) return f;

        return null;
    }
    
    public static XenoFluid containing(Building b) {
        if(b.liquids == null) return null;

        return b.liquids.current() instanceof XenoFluid f && b.liquids.currentAmount() > 0.01f ? f : null;
    }
    
    public static XenoFluid touching(Building b) {
        int size = b.block.size;
        int x0 = b.tile.x + b.block.sizeOffset, y0 = b.tile.y + b.block.sizeOffset;
        int x1 = x0 + size - 1, y1 = y0 + size - 1;
        int far = maxReach();
        XenoFluid best = containing(b);

        for(int x = x0 - far; x <= x1 + far; x++) {
            for(int y = y0 - far; y <= y1 + far; y++) {
                Tile t = Vars.world.tile(x, y);
                XenoFluid s = specAt(t);

                if(s == null) continue;
                
                int dist = Math.max(Math.max(x0 - x, x - x1), Math.max(y0 - y, y - y1));

                if(dist > s.reach) continue;
                if(best == null || s.damagePercent > best.damagePercent) best = s;
            }
        }

        return best;
    }
    
    public static XenoRoot rootTouching(Building b, Team wave) {
        int size = b.block.size;
        int x0 = b.tile.x + b.block.sizeOffset, y0 = b.tile.y + b.block.sizeOffset;
        XenoRoot best = null;

        for(int i = 0; i < size; i++) {
            best = edge(wave, x0 + i, y0 - 1, best);
            best = edge(wave, x0 + i, y0 + size, best);
            best = edge(wave, x0 - 1, y0 + i, best);
            best = edge(wave, x0 + size, y0 + i, best);
        }

        return best;
    }

    private static XenoRoot edge(Team wave, int x, int y, XenoRoot best) {
        Tile t = Vars.world.tile(x, y);
        Building o = t == null ? null : t.build;

        if(o == null || !o.isValid() || o.team != wave) return best;
        if(!(o.block instanceof XenoRoot r) || r.fluid == null) return best;

        return best == null || r.fluid.damagePercent > best.fluid.damagePercent ? r : best;
    }
    
    public static final class Source {
        private final XenoFluid fluid;
        private final MappableContent species;

        public Source(XenoFluid fluid, MappableContent species) {
            this.fluid = fluid;
            this.species = species;
        }

        public XenoFluid fluid() { return fluid; }
        public MappableContent species() { return species; }
    }
    
    public static Source source(Building b, Team wave) {
        XenoFluid s = touching(b);
        XenoRoot root = wave == null ? null : rootTouching(b, wave);
        XenoFluid rs = root == null ? null : root.fluid;

        if(rs != null && (s == null || rs.damagePercent > s.damagePercent)) return new Source(rs, root);

        return s == null ? null : new Source(s, s);
    }
    
    public static XenoFluid under(Unit u) {
        if(u == null || u.dead || !u.isGrounded()) return null;
        XenoFluid f = specAt(u.tileOn());

        if(f == null) return null;
        if(u.type.flying && !f.affectFlying) return null;
        if(u.type.hovering && !(u instanceof Legsc) && !f.affectHovering) return null;

        return f;
    }
    
    public static float damageScale(Unit u) {
        if(!(u instanceof Legsc)) return 1f;
        XenoFluid f = specAt(u.tileOn());

        return f == null ? 1f : f.legsDamageMultiplier;
    }
    
    private static XenoFluid anyFluid() {
        for(XenoFluid f : fluids) {
            if(f.crystal != null) return f;
        }

        return null;
    }

    private static int maxReach() {
        int r = 0;

        for(XenoFluid s : fluids) r = Math.max(r, s.reach);

        return Math.max(0, Math.min(r, 8));
    }

    static void register(XenoFluid s) {
        if(!fluids.contains(s, true)) fluids.add(s);
    }

    private static void update() {
        if(fluids.isEmpty() || Vars.net.client() || !Vars.state.isGame() || Vars.state.isPaused() || Vars.state.isEditor()) return;
        Team wave = Vars.state.rules.waveTeam;

        if(wave == null) return;

        buildTimer += Time.delta;
        unitTimer += Time.delta;

        if(buildTimer >= BUILD_STEP) {
            scanBuildings(wave, buildTimer);
            buildTimer = 0f;
        }

        if(unitTimer >= UNIT_STEP) {
            scanUnits(wave);
            unitTimer = 0f;
        }
    }

    private static void scanBuildings(Team wave, float dt) {
        victims.clear();

        for(TeamData td : Vars.state.teams.present) {
            if(td.team == wave) continue;

            for(Building b : td.buildings) {
                if(b != null && b.isValid()) victims.add(b);
            }
        }
        
        for(Building b : victims) {
            if(!b.isValid()) continue;
            Source src = source(b, wave);

            if(src == null) continue;
            XenoFluid s = src.fluid();

            if(b.team == Team.derelict && !s.affectDerelict) continue;

            float amount = b.maxHealth * s.damagePercent / 100f * dt / 60f;
            
            Block block = b.block;
            b.damage(amount * Vars.state.rules.blockHealth(b.team) + b.block.armor);
            
            if(!b.isValid()) {
                XenoEvolution.learn(src.species(), block);
                continue;
            }

            if(s.crystal != null && b.isValid()) growOnBuilding(b, s, wave, dt);
        }

        victims.clear();
    }

    private static void growOnBuilding(Building b, XenoFluid s, Team wave, float dt) {
        if(!Mathf.chance(dt / Math.max(1f, s.crystalInterval * 60f))) return;
        float half = b.block.size * Vars.tilesize / 2f;
        int[] count = {0};

        Units.nearby(wave, b.x - half, b.y - half, half * 2f, half * 2f, u -> {
            if(u.type == s.crystal && Math.abs(u.x - b.x) <= half && Math.abs(u.y - b.y) <= half) count[0]++;
        });

        if(count[0] >= Math.max(1, s.crystalsPerSize) * b.block.size) return;
        float px = b.x + Mathf.range(half - 2f);
        float py = b.y + Mathf.range(half - 2f);
        Unit c = s.crystal.spawn(wave, px, py);

        if(c != null) XenoCrystalType.attach(c, -1);
    }

    private static void scanUnits(Team wave) {
        Groups.unit.each(u -> {
            if(u.team == wave || u.dead) return;
            XenoFluid s = under(u);

            if(s == null || s.crystal == null) return;
            if(u.team == Team.derelict && !s.affectDerelict) return;
            if(XenoCrystalType.hasCrystal(u)) return;
            
            if(!Mathf.chance(UNIT_STEP / Math.max(1f, s.crystalInterval * 60f))) return;
            Unit c = s.crystal.spawn(wave, u.x, u.y);

            if(c != null) XenoCrystalType.attach(c, u.id);
        });
    }
    
    private static void onUnitDestroyed(Unit u) {
        if(u != null && u.type instanceof XenoCrystalType) {
            XenoCrystalType.forget(u);
            return;
        }

        if(Vars.net.client() || u == null) return;
        Team wave = Vars.state.rules.waveTeam;
        
        if(wave == null || u.team == wave || u.type.flying || !XenoCrystalType.crystallized(u)) return;
        XenoFluid s = under(u);

        XenoEvolution.learnUnit(s != null ? s : anyFluid(), u.type);
        
        if(s != null && !s.convertUnits) return;
        XenoCrystalType.forgetHost(u);

        var type = u.type;
        float x = u.x, y = u.y, rot = u.rotation;

        Core.app.post(() -> {
            Unit n = type.spawn(wave, x, y);

            if(n != null) {
                n.rotation = rot;
                Fx.spawn.at(x, y);
            }
        });
    }
}