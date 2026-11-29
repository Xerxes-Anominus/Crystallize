package crystallize.graphics;

import arc.files.Fi;
import arc.graphics.Color;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.serialization.Jval;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.UnitTypes;
import mindustry.ctype.Content;
import mindustry.ctype.ContentType;
import mindustry.game.Team;
import mindustry.type.UnitType;
import mindustry.world.Block;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.OverlayFloor;

public class MenuConfig {
    public static final String MOD_NAME = "crystallize";
    public static final String PATH = "menu/menu.hjson";
    
    public float darkness = 0.3f;
    
    public final Seq<Block[]> primary = new Seq<>();
    public final Seq<Block[]> secondary = new Seq<>();
    public final Seq<Block> ores = new Seq<>();
    
    public boolean battle = true;
    public int lanes = 2;
    public float laneWidth = 5f;
    public Floor roadFloor = null;
    public float spawnInterval = 3f;
    public int maxPerSide = 4;
    public float hpScale = 1f, damageScale = 1f, speedScale = 1f;
    public float maxRange = 110f;
    public Team teamA = Team.sharded, teamB = Team.crux;
    public final Seq<UnitType> unitsA = new Seq<>();
    public final Seq<UnitType> unitsB = new Seq<>();
    
    public float logoScale = 0.36f;
    public float logoSpeed = 0.15f;
    public float logoSpan = 1f;
    public final Seq<Color> logoColors = new Seq<>();

    public static MenuConfig load() {
        MenuConfig c = new MenuConfig();
        Jval root = null;
        try {
            Fi file = Vars.tree.get(PATH);
            if(file.exists()) root = Jval.read(file.readString());
            else Log.warn("[Crystallize] not found @, normal config used.", PATH);
        } catch(Throwable t) {
            Log.err("[Crystallize] read error " + PATH + ", normal config used.", t);
        }

        if(root != null && root.isObject()) {
            try { c.readBackground(root.get("background")); } catch(Throwable t) { Log.err("[Crystallize] menu.hjson: background error.", t); }
            try { c.readBattle(root.get("battle")); } catch(Throwable t) { Log.err("[Crystallize] menu.hjson: battle error.", t); }
            try { c.readLogo(root.get("logo")); } catch(Throwable t) { Log.err("[Crystallize] menu.hjson: logo error.", t); }
        }
        c.applyFallbacks();
        return c;
    }
    

    private void readBackground(Jval j) {
        if(j == null || !j.isObject()) return;
        darkness = num(j, "darkness", darkness);
        readPairs(j.get("primary"), primary);
        readPairs(j.get("secondary"), secondary);
        if(j.get("ores") != null && j.get("ores").isArray()) {
            for(Jval v : j.get("ores").asArray()) {
                Block b = find(ContentType.block, v.asString());
                if(b instanceof OverlayFloor) ores.add(b);
                else warnMissing("ore", v.asString());
            }
        }
    }

    private void readBattle(Jval j) {
        if(j == null || !j.isObject()) return;
        battle = bool(j, "enabled", battle);
        lanes = (int)num(j, "lanes", lanes);
        laneWidth = num(j, "laneWidth", laneWidth);
        spawnInterval = num(j, "spawnInterval", spawnInterval);
        maxPerSide = (int)num(j, "maxPerSide", maxPerSide);
        hpScale = num(j, "hpScale", hpScale);
        damageScale = num(j, "damageScale", damageScale);
        speedScale = num(j, "speedScale", speedScale);
        maxRange = num(j, "maxRange", maxRange);

        Jval road = j.get("road");
        if(road != null && road.isString()) {
            Block b = find(ContentType.block, road.asString());
            if(b instanceof Floor f) roadFloor = f;
            else warnMissing("road", road.asString());
        }

        Jval a = j.get("teamA"), b = j.get("teamB");
        if(a != null && a.isObject()) { teamA = team(a.get("team"), teamA); readUnits(a.get("units"), unitsA); }
        if(b != null && b.isObject()) { teamB = team(b.get("team"), teamB); readUnits(b.get("units"), unitsB); }
    }

    private void readLogo(Jval j) {
        if(j == null || !j.isObject()) return;
        logoScale = num(j, "scale", logoScale);
        logoSpeed = num(j, "speed", logoSpeed);
        logoSpan = num(j, "span", logoSpan);
        if(j.get("colors") != null && j.get("colors").isArray()) {
            for(Jval v : j.get("colors").asArray()) {
                try { logoColors.add(Color.valueOf(v.asString())); }
                catch(Throwable t) { Log.warn("[Crystallize] menu.hjson: wrong logo color: @", v.toString()); }
            }
        }
    }
    
    private void readPairs(Jval arr, Seq<Block[]> out) {
        if(arr == null || !arr.isArray()) return;
        for(Jval pair : arr.asArray()) {
            if(!pair.isArray() || pair.asArray().size < 2) continue;
            Block f = find(ContentType.block, pair.asArray().get(0).asString());
            Block w = find(ContentType.block, pair.asArray().get(1).asString());
            if(f instanceof Floor && w != null) out.add(new Block[]{f, w});
            else warnMissing("floor/wall", pair.toString());
        }
    }

    private void readUnits(Jval arr, Seq<UnitType> out) {
        if(arr == null || !arr.isArray()) return;
        for(Jval v : arr.asArray()) {
            Content u = find(ContentType.unit, v.asString());
            if(u instanceof UnitType t) out.add(t);
            else warnMissing("unit", v.asString());
        }
    }

    private static void warnMissing(String kind, String name) {
        Log.warn("[Crystallize] menu.hjson: not found @ '@', skipped.", kind, name);
    }

    private static float num(Jval j, String key, float def) {
        Jval v = j.get(key);
        return v != null && v.isNumber() ? v.asFloat() : def;
    }

    private static boolean bool(Jval j, String key, boolean def) {
        Jval v = j.get(key);
        return v != null && v.isBoolean() ? v.asBool() : def;
    }

    private static Team team(Jval v, Team def) {
        if(v == null || !v.isString()) return def;
        String n = v.asString();
        for(Team t : Team.all) if(t != null && t.name.equals(n)) return t;
        return def;
    }

    @SuppressWarnings("unchecked")
    public static <T extends Content> T find(ContentType type, String name) {
        if(name == null) return null;
        Content c = Vars.content.getByName(type, name);
        if(c == null) c = Vars.content.getByName(type, MOD_NAME + "-" + name);
        return (T)c;
    }

    private void applyFallbacks() {
        if(primary.isEmpty()) {
            primary.add(new Block[]{Blocks.sand, Blocks.sandWall}, new Block[]{Blocks.shale, Blocks.shaleWall}, new Block[]{Blocks.dacite, Blocks.daciteWall});
        }
        if(secondary.isEmpty()) {
            secondary.add(new Block[]{Blocks.basalt, Blocks.duneWall}, new Block[]{Blocks.stone, Blocks.stoneWall});
        }
        if(ores.isEmpty()) ores.add(Blocks.oreCopper, Blocks.oreLead);
        if(unitsA.isEmpty()) unitsA.add(UnitTypes.dagger, UnitTypes.mace);
        if(unitsB.isEmpty()) unitsB.add(UnitTypes.dagger, UnitTypes.mace);
        if(logoColors.size < 2) {
            logoColors.clear();
            for(String h : new String[]{"9B59D0", "FF69B4", "5BC8FF"}) logoColors.add(Color.valueOf(h));
        }
        lanes = Math.max(1, Math.min(lanes, 4));
        maxPerSide = Math.max(1, Math.min(maxPerSide, 12));
        laneWidth = Math.max(3f, laneWidth);
    }
}