package crystallize.world.xeno.evolve;

import arc.Core;
import arc.Events;
import arc.struct.ObjectMap;
import arc.struct.OrderedSet;
import arc.struct.Seq;
import crystallize.config.GameplayConfig;
import crystallize.util.CrystLog;
import crystallize.world.xeno.fluid.XenoFluid;
import crystallize.world.xeno.grow.XenoRoot;
import mindustry.Vars;
import mindustry.ctype.ContentType;
import mindustry.ctype.MappableContent;
import mindustry.game.EventType.GameOverEvent;
import mindustry.game.EventType.SectorCaptureEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Rules;
import mindustry.gen.Building;
import mindustry.type.UnitType;
import mindustry.world.Block;

public final class XenoEvolution {
    private static final String TAG_BLOCKS = "crystallize.evolve.b.", TAG_UNITS = "crystallize.evolve.u.";
    
    private static final ObjectMap<MappableContent, OrderedSet<Block>> blocks = new ObjectMap<>();
    
    private static final ObjectMap<MappableContent, OrderedSet<UnitType>> units = new ObjectMap<>();
    
    private static final ObjectMap<MappableContent, Seq<Block>> blockCache = new ObjectMap<>();
    private static final ObjectMap<MappableContent, Seq<UnitType>> unitCache = new ObjectMap<>();

    private static final String GLOBAL_BLOCKS = "crystallize-evolve-blocks", GLOBAL_UNITS = "crystallize-evolve-units";
    
    public static final String RULE_CAMPAIGN_POOL = "crystallize.evolve.campaignPool";
    
    public static final String SETTING_CAMPAIGN_POOL = "crystallize-evolve-campaign-pool";
    
    public enum Mode {
        OFF,
        CAMPAIGN,
        SESSION
    }
    
    private static final OrderedSet<Block> globalBlocks = new OrderedSet<>();
    private static final OrderedSet<UnitType> globalUnits = new OrderedSet<>();

    private static Mode mode = Mode.OFF;

    private static final Seq<Block> NO_BLOCKS = new Seq<>(0);
    private static final Seq<UnitType> NO_UNITS = new Seq<>(0);

    private static boolean hooked;

    private XenoEvolution() {}
    
    public static void init() {
        if(hooked) return;
        hooked = true;

        EvolveFactory.createAll();
        EvolveTracker.hook();
        loadGlobal();
        addSettings();
        EvolveRulesUI.install();
        Events.on(WorldLoadEvent.class, e -> load());
        Events.run(Trigger.update, XenoEvolution::refresh);
        Events.on(GameOverEvent.class, e -> finish(Vars.state.rules.waveTeam == null || e.winner != Vars.state.rules.waveTeam));
        Events.on(SectorCaptureEvent.class, e -> finish(true));
    }

    private static void addSettings() {
        if(Vars.headless || Vars.ui == null || Vars.ui.settings == null) return;
        Vars.ui.settings.game.checkPref(SETTING_CAMPAIGN_POOL, false);
    }
    
    public static Mode mode() {
        return mode;
    }
    
    public static boolean active() {
        return mode != Mode.OFF;
    }
    
    public static boolean authority() {
        return !Vars.net.client();
    }

    private static Mode detectMode() {
        if(Vars.net.client()) return Mode.OFF;
        if(!GameplayConfig.evolutionEnabled() || Vars.state == null || Vars.state.rules == null || Vars.state.isEditor()) return Mode.OFF;
        if(Vars.state.isCampaign()) return Mode.CAMPAIGN;

        return campaignPoolAllowed(Vars.state.rules) ? Mode.SESSION : Mode.OFF;
    }
    
    static boolean campaignPoolAllowed(Rules rules) {
        String rule = rules.tags.get(RULE_CAMPAIGN_POOL);

        return rule != null ? Boolean.parseBoolean(rule) : Core.settings.getBool(SETTING_CAMPAIGN_POOL, false);
    }

    private static void refresh() {
        if(Vars.state != null && Vars.state.isGame() && detectMode() != mode) load();
    }
    
    public static boolean isClone(Block b) {
        return b != null && EvolveFactory.originOf.containsKey(b);
    }

    public static boolean isClone(UnitType t) {
        return t != null && EvolveFactory.unitOriginOf.containsKey(t);
    }
    
    public static UnitType infectedCopy(UnitType t) {
        if(t == null || t.flying) return null;
        if(isClone(t)) return t;

        UnitType still = EvolveFactory.staticCloneOf.get(t);

        return still != null ? still : EvolveFactory.unitCloneOf.get(t);
    }
    
    public static boolean isEvolved(Building b) {
        return b != null && isClone(b.block);
    }
    
    public static boolean canLearn(Block victim) {
        return victim != null && EvolveFactory.cloneOf.containsKey(victim);
    }
    
    public static boolean canLearn(UnitType victim) {
        return victim != null && EvolveFactory.unitCloneOf.containsKey(victim);
    }
    
    public static Seq<Block> learned(MappableContent species) {
        if(mode == Mode.OFF || !authority()) return NO_BLOCKS;
        Seq<Block> s = blockCache.get(species);

        if(s == null) {
            s = new Seq<>();
            OrderedSet<Block> all = new OrderedSet<>();
            OrderedSet<Block> own = blocks.get(species);

            if(own != null) all.addAll(own);
            
            if(species instanceof XenoRoot r && r.fluid() != null) {
                OrderedSet<Block> shared = blocks.get(r.fluid());
                if(shared != null) all.addAll(shared);
            }

            all.addAll(globalBlocks);

            for(Block o : all) {
                Block c = EvolveFactory.cloneOf.get(o);
                if(c != null) s.add(c);
            }

            blockCache.put(species, s);
        }

        return s;
    }
    
    public static Seq<UnitType> learnedUnits(MappableContent fluid) {
        if(mode == Mode.OFF || !authority()) return NO_UNITS;
        Seq<UnitType> s = unitCache.get(fluid);

        if(s == null) {
            s = new Seq<>();
            OrderedSet<UnitType> all = new OrderedSet<>();
            OrderedSet<UnitType> own = units.get(fluid);

            if(own != null) all.addAll(own);
            all.addAll(globalUnits);

            for(UnitType o : all) {
                UnitType c = EvolveFactory.unitCloneOf.get(o);
                if(c != null) s.add(c);
            }

            unitCache.put(fluid, s);
        }

        return s;
    }
    
    public static void learn(MappableContent species, Block victim) {
        if(mode == Mode.OFF || species == null || !authority() || !canLearn(victim) || globalBlocks.contains(victim)) return;
        OrderedSet<Block> set = blocks.get(species, OrderedSet::new);

        if(!set.add(victim)) return;
        invalidate();
        save(TAG_BLOCKS + species.name, names(set));
        CrystLog.info("@ learned '@'.", species, victim.name);
    }
    
    public static void learnUnit(XenoFluid fluid, UnitType victim) {
        if(mode == Mode.OFF || fluid == null || !authority() || !canLearn(victim) || globalUnits.contains(victim)) return;
        OrderedSet<UnitType> set = units.get(fluid, OrderedSet::new);

        if(!set.add(victim)) return;
        invalidate();
        save(TAG_UNITS + fluid.name, names(set));
        CrystLog.info("@ learned the unit '@'.", fluid, victim.name);
    }
    
    public static void adopt(Building b, Building owner) {
        if(!authority()) return;
        EvolveTracker.adopt(b, owner);
    }
    
    public static void setOwner(Building b, Building owner) {
        if(!authority()) return;
        EvolveTracker.setOwner(b, owner);
    }

    private static String names(OrderedSet<? extends MappableContent> set) {
        StringBuilder sb = new StringBuilder();

        for(MappableContent c : set) {
            if(sb.length() > 0) sb.append(',');
            sb.append(c.name);
        }

        return sb.toString();
    }

    private static void save(String key, String value) {
        if(Vars.state != null && Vars.state.rules != null) Vars.state.rules.tags.put(key, value);
    }

    private static void invalidate() {
        blockCache.clear();
        unitCache.clear();
    }

    private static void loadGlobal() {
        globalBlocks.clear();
        globalUnits.clear();
        readNames(Core.settings.getString(GLOBAL_BLOCKS, ""), globalBlocks, null);
        readNames(Core.settings.getString(GLOBAL_UNITS, ""), null, globalUnits);
        invalidate();
    }

    private static void readNames(String csv, OrderedSet<Block> bs, OrderedSet<UnitType> us) {
        if(csv == null || csv.isEmpty()) return;

        for(String n : csv.split(",")) {
            if(bs != null && Vars.content.getByName(ContentType.block, n) instanceof Block b && canLearn(b)) bs.add(b);
            else if(us != null && Vars.content.getByName(ContentType.unit, n) instanceof UnitType u && canLearn(u)) us.add(u);
        }
    }
    
    private static void finish(boolean keep) {
        if(!authority()) return;

        boolean save = keep && mode == Mode.CAMPAIGN;

        if(save) {
            for(var set : blocks.values()) globalBlocks.addAll(set);
            for(var set : units.values()) globalUnits.addAll(set);

            Core.settings.put(GLOBAL_BLOCKS, names(globalBlocks));
            Core.settings.put(GLOBAL_UNITS, names(globalUnits));
            Core.settings.forceSave();
        }

        blocks.clear();
        units.clear();
        invalidate();

        if(Vars.state != null && Vars.state.rules != null) {
            Seq<String> drop = new Seq<>();

            for(var e : Vars.state.rules.tags) {
                if(e.key.startsWith(TAG_BLOCKS) || e.key.startsWith(TAG_UNITS)) drop.add(e.key);
            }

            for(String k : drop) Vars.state.rules.tags.remove(k);
        }

        if(mode != Mode.OFF) {
            CrystLog.info("Evolution: game over, what was learned was @.",
                save ? "added to the campaign pool" : mode == Mode.SESSION ? "dropped (custom map)" : "lost");
        }
    }
    
    private static void load() {
        blocks.clear();
        units.clear();
        mode = detectMode();
        invalidate();

        if(mode == Mode.OFF) return;

        for(var e : Vars.state.rules.tags) {
            boolean b = e.key.startsWith(TAG_BLOCKS);

            if(!b && !e.key.startsWith(TAG_UNITS)) continue;
            MappableContent species = Vars.content.byName(e.key.substring((b ? TAG_BLOCKS : TAG_UNITS).length()));

            if(species == null || e.value == null) continue;

            for(String n : e.value.split(",")) {
                if(b && Vars.content.getByName(ContentType.block, n) instanceof Block blk && canLearn(blk)) blocks.get(species, OrderedSet::new).add(blk);
                else if(!b && Vars.content.getByName(ContentType.unit, n) instanceof UnitType u && canLearn(u)) units.get(species, OrderedSet::new).add(u);
            }

        }

        invalidate();
    }
}