package crystallize.maps;

import arc.struct.Seq;
import arc.util.serialization.Jval;
import crystallize.config.GameplayConfig;
import crystallize.util.CrystContent;
import crystallize.util.CrystLog;
import crystallize.util.Hjson;
import crystallize.world.xeno.grow.XenoCore;
import mindustry.Vars;
import mindustry.ctype.ContentType;
import mindustry.mod.Mods.LoadedMod;
import mindustry.world.Block;
import mindustry.world.blocks.environment.Floor;

public final class VirelithGenRegistry {
    public static final String ADDON_FILE = "game/virelith-generator.hjson";

    public static class OreEntry {
        public Floor ore;
        public float chance;
        public boolean wall;
        public float minDistance = 0f, maxDistance = 1f;
        
        public int offX, offY;
        public float scale;
    }

    public static class CoreEntry {
        public XenoCore core;
        public float weight = 1f;
        public float minDistance = 0f, maxDistance = 1f;
    }

    public final Seq<OreEntry> ores = new Seq<>();
    public final Seq<CoreEntry> cores = new Seq<>();

    private VirelithGenRegistry() {}

    public static VirelithGenRegistry build(float defaultOreChance) {
        VirelithGenRegistry r = new VirelithGenRegistry();

        if(GameplayConfig.virelithAutoDiscover()) r.discover(defaultOreChance);

        for(LoadedMod mod : Vars.mods.orderedMods()) {
            if(!mod.enabled()) continue;

            Jval file = Hjson.readObject(mod.root.child("game").child("virelith-generator.hjson"), mod.name + "/" + ADDON_FILE);
            if(file == null) continue;

            r.apply(file.get("ores"), file.get("cores"), mod.name, defaultOreChance);
        }

        r.apply(GameplayConfig.virelithOreTypes(), GameplayConfig.virelithXenoCoreTypes(), CrystContent.MOD_NAME, defaultOreChance);

        r.ores.sort(o -> o.ore.id);
        r.cores.sort(c -> c.core.id);
        return r;
    }

    private void discover(float defaultOreChance) {
        Seq<Block> blocks = Vars.content.blocks().copy();
        blocks.sort(b -> b.id);

        for(Block b : blocks) {
            if(b instanceof XenoCore core) {
                if(core.generate && core.genWeight > 0f) putCore(core, core.genWeight, core.genMinDistance, core.genMaxDistance);
            } else if(b instanceof Floor floor && floor.isOverlay() && floor.itemDrop != null && isCrystallizeFamily(floor)) {
                putOre(floor, defaultOreChance, floor.wallOre, 0f, 1f);
            }
        }
    }

    private void apply(Jval oreList, Jval coreList, String sourceMod, float defaultOreChance) {
        if(Hjson.isArray(oreList)) {
            for(Jval entry : oreList.asArray()) applyOre(entry, sourceMod, defaultOreChance);
        }

        if(Hjson.isArray(coreList)) {
            for(Jval entry : coreList.asArray()) applyCore(entry, sourceMod);
        }
    }

    private void applyOre(Jval entry, String sourceMod, float defaultOreChance) {
        String type = typeOf(entry);
        Block block = CrystContent.find(ContentType.block, type, sourceMod);

        if(!(block instanceof Floor floor) || floor.itemDrop == null) {
            CrystLog.warn("Virelith generator: '@' is not an ore floor (needs OverlayFloor + itemDrop), skipped.", type);
            return;
        }

        if(!Hjson.bool(entry, "enabled", true)) {
            ores.removeAll(o -> o.ore == floor);
            return;
        }

        OreEntry old = findOre(floor);
        putOre(floor,
            Hjson.num(entry, "chance", old != null ? old.chance : defaultOreChance),
            Hjson.bool(entry, "wall", old != null ? old.wall : floor.wallOre),
            Hjson.num(entry, "minDistance", old != null ? old.minDistance : 0f),
            Hjson.num(entry, "maxDistance", old != null ? old.maxDistance : 1f));
    }

    private void applyCore(Jval entry, String sourceMod) {
        String type = typeOf(entry);
        Block block = CrystContent.find(ContentType.block, type, sourceMod);

        if(!(block instanceof XenoCore core)) {
            CrystLog.warn("Virelith generator: '@' is not a XenoCore, skipped.", type);
            return;
        }

        if(!Hjson.bool(entry, "enabled", true)) {
            cores.removeAll(c -> c.core == core);
            return;
        }

        CoreEntry old = findCore(core);
        putCore(core,
            Hjson.num(entry, "weight", old != null ? old.weight : core.genWeight),
            Hjson.num(entry, "minDistance", old != null ? old.minDistance : core.genMinDistance),
            Hjson.num(entry, "maxDistance", old != null ? old.maxDistance : core.genMaxDistance));
    }
    
    private static String typeOf(Jval entry) {
        if(entry != null && entry.isString()) return entry.asString();
        return Hjson.str(entry, "type");
    }

    private void putOre(Floor floor, float chance, boolean wall, float min, float max) {
        OreEntry e = findOre(floor);

        if(e == null) {
            e = new OreEntry();
            e.ore = floor;
            int h = floor.name.hashCode();
            e.offX = 173 + (h & 0x3ff);
            e.offY = -91 - ((h >>> 10) & 0x3ff);
            e.scale = 30f + ((h >>> 20) & 15);
            ores.add(e);
        }

        e.chance = Math.max(0f, Math.min(1f, chance));
        e.wall = wall;
        e.minDistance = min;
        e.maxDistance = max;
    }

    private void putCore(XenoCore core, float weight, float min, float max) {
        CoreEntry e = findCore(core);

        if(e == null) {
            e = new CoreEntry();
            e.core = core;
            cores.add(e);
        }

        e.weight = Math.max(0f, weight);
        e.minDistance = min;
        e.maxDistance = max;
    }

    private OreEntry findOre(Floor floor) {
        return ores.find(o -> o.ore == floor);
    }

    private CoreEntry findCore(XenoCore core) {
        return cores.find(c -> c.core == core);
    }
    
    private static boolean isCrystallizeFamily(Block b) {
        LoadedMod mod = b.minfo.mod;

        return mod != null && dependsOn(mod, 0);
    }

    private static boolean dependsOn(LoadedMod mod, int depth) {
        if(CrystContent.MOD_NAME.equals(mod.name)) return true;
        if(depth > 8) return false;

        for(LoadedMod dep : mod.dependencies) {
            if(dep != null && dependsOn(dep, depth + 1)) return true;
        }

        return mod.meta.dependencies.contains(CrystContent.MOD_NAME);
    }
}