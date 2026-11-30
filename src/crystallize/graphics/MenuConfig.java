package crystallize.graphics;

import arc.files.Fi;
import arc.graphics.Color;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.serialization.Jval;
import mindustry.Vars;
import mindustry.ctype.Content;
import mindustry.ctype.ContentType;
import mindustry.world.Block;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.OverlayFloor;

public class MenuConfig {
    public static final String MOD_NAME = "crystallize";
    public static final String PATH = "menu/menu.hjson";

    /** Bật/tắt log trạng thái (info/debug). Đọc từ "printLog" ở gốc menu.hjson. Warn/error luôn được in. */
    public static boolean printLog = false;

    public static void info(String text, Object... args) {
        if(printLog) Log.info(text, args);
    }

    public static void debug(String text, Object... args) {
        if(printLog) Log.debug(text, args);
    }
    
    public String name = "";
    public float weight = 0f;

    public float darkness = 0f;
    
    public final Seq<Block[]> primary = new Seq<>();
    public final Seq<Block[]> secondary = new Seq<>();
    public final Seq<Block> ores = new Seq<>();
    public float wallDarkness = 0f;
    public final Seq<Pool> pools = new Seq<>();
    public final Seq<Decor> decor = new Seq<>();
    public final Seq<CrystMenuWeather.Spec> weather = new Seq<>();
    
    public static class Pool {
        public Block floor, shore;
        public float threshold = 1f, shoreWidth = 0f, scale = 0f;
        public boolean carve = false;
    }
    
    public static class Decor {
        public Block block;
        public float chance = 0f;
        public float cluster = 0f;
        public float scale = 0f;
        public boolean liquid = false;
        public final Seq<Block> floors = new Seq<>();
    }
    
    /** Có ít nhất một cặp floor + wall thì mới render background. */
    public boolean hasTerrain() {
        return !primary.isEmpty() || !secondary.isEmpty();
    }

    public float logoScale = 0.36f;
    public float logoSpeed = 0.15f;
    public float logoSpan = 1f;
    public float logoAngle = 0f;
    public final Seq<Color> logoColors = new Seq<>();
    
    public static Seq<MenuConfig> loadAll() {
        Jval root = null;
        try {
            Fi file = Vars.tree.get(PATH);
            if(file.exists()) root = Jval.read(file.readString());
            else Log.warn("[Crystallize] not found @, normal config used.", PATH);
        } catch(Throwable t) {
            Log.err("[Crystallize] read error " + PATH + ", normal config used.", t);
        }

        printLog = false;
        if(root != null && root.isObject()) printLog = bool(root, "printLog", false);

        if(root != null && root.isObject()) {
            try { CrystMenuWeather.loadDefinitions(root.get("weathers")); } catch(Throwable t) { Log.err("[Crystallize] menu.hjson: weathers error.", t); }
        }

        MenuConfig logo = new MenuConfig();
        Seq<Jval> setupJson = new Seq<>();
        if(root != null && root.isObject()) {
            try { logo.readLogo(root.get("logo")); } catch(Throwable t) { Log.err("[Crystallize] menu.hjson: logo error.", t); }

            Jval list = root.get("setups");
            if(list != null && list.isArray()) {
                for(Jval v : list.asArray()) if(v.isObject()) setupJson.add(v);
            }
            if(setupJson.isEmpty()) setupJson.add(root);
        }
        if(setupJson.isEmpty()) setupJson.add(Jval.newObject());

        Seq<MenuConfig> out = new Seq<>();
        for(Jval j : setupJson) {
            MenuConfig c = new MenuConfig();
            c.name = j.has("name") && j.get("name").isString() ? j.get("name").asString() : "";
            c.weight = Math.max(0f, num(j, "weight", 0f));
            try { c.readBackground(j.get("background")); } catch(Throwable t) { Log.err("[Crystallize] menu.hjson: background error in " + c.name, t); }
            //weather có thể ghi ngay trong setup hoặc trong "background"
            try { c.readWeather(j.get("weather")); } catch(Throwable t) { Log.err("[Crystallize] menu.hjson: weather error in " + c.name, t); }
            c.logoScale = logo.logoScale;
            c.logoSpeed = logo.logoSpeed;
            c.logoSpan = logo.logoSpan;
            c.logoAngle = logo.logoAngle;
            c.logoColors.set(logo.logoColors);
            c.applyFallbacks();
            out.add(c);
        }
        return out;
    }
    
    public static MenuConfig pick(Seq<MenuConfig> all) {
        float total = 0f;
        for(MenuConfig c : all) total += c.weight;
        if(total <= 0f) return all.random();
        float r = Mathf.random(total);
        for(MenuConfig c : all) {
            r -= c.weight;
            if(r <= 0f) return c;
        }
        return all.peek();
    }

    private void readBackground(Jval j) {
        if(j == null || !j.isObject()) return;
        darkness = num(j, "darkness", darkness);
        wallDarkness = num(j, "wallDarkness", wallDarkness);
        readPools(j.get("pools"));
        readDecor(j.get("decor"));
        readWeather(j.get("weather"));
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

    private void readPools(Jval arr) {
        if(arr == null || !arr.isArray()) return;
        for(Jval v : arr.asArray()) {
            if(!v.isObject()) continue;
            Block f = find(ContentType.block, str(v, "floor"));
            if(!(f instanceof Floor)) {
                warnMissing("pool floor", String.valueOf(str(v, "floor")));
                continue;
            }
            Pool p = new Pool();
            p.floor = f;
            Block sh = find(ContentType.block, str(v, "shore"));
            if(sh instanceof Floor) p.shore = sh;
            p.threshold = num(v, "threshold", p.threshold);
            p.shoreWidth = num(v, "shoreWidth", p.shoreWidth);
            p.scale = Math.max(2f, num(v, "scale", p.scale));
            p.carve = bool(v, "carve", p.carve);
            pools.add(p);
        }
    }

    private void readWeather(Jval arr) {
        if(arr == null || !arr.isArray()) return;
        for(Jval v : arr.asArray()) {
            CrystMenuWeather.Spec spec = CrystMenuWeather.readSpec(v);
            if(spec != null) weather.add(spec);
        }
    }

    private void readDecor(Jval arr) {
        if(arr == null || !arr.isArray()) return;
        for(Jval v : arr.asArray()) {
            if(!v.isObject()) continue;
            Block b = find(ContentType.block, str(v, "block"));
            if(b == null || b.size != 1) {
                warnMissing("decor block (1x1)", String.valueOf(str(v, "block")));
                continue;
            }
            Decor d = new Decor();
            d.block = b;
            d.chance = num(v, "chance", d.chance);
            d.cluster = num(v, "cluster", d.cluster);
            d.scale = Math.max(2f, num(v, "scale", d.scale));
            d.liquid = bool(v, "liquid", d.liquid);
            Jval fl = v.get("floors");
            if(fl != null && fl.isArray()) {
                for(Jval f : fl.asArray()) {
                    Block fb = find(ContentType.block, f.asString());
                    if(fb instanceof Floor) d.floors.add(fb);
                    else warnMissing("decor floor", f.asString());
                }
            }
            decor.add(d);
        }
    }

    private static String str(Jval j, String key) {
        Jval v = j.get(key);
        return v != null && v.isString() ? v.asString() : null;
    }

    private void readLogo(Jval j) {
        if(j == null || !j.isObject()) return;
        logoScale = num(j, "scale", logoScale);
        logoSpeed = num(j, "speed", logoSpeed);
        logoSpan = num(j, "span", logoSpan);
        logoAngle = num(j, "angle", logoAngle);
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

    @SuppressWarnings("unchecked")
    public static <T extends Content> T find(ContentType type, String name) {
        if(name == null) return null;
        Content c = Vars.content.getByName(type, name);
        if(c == null) c = Vars.content.getByName(type, MOD_NAME + "-" + name);
        return (T)c;
    }

    private void applyFallbacks() {
        wallDarkness = Math.max(0f, Math.min(wallDarkness, 1f));
        if(logoColors.size < 2) {
            logoColors.clear();
            for(String h : new String[]{"9B59D0", "FF69B4", "5BC8FF"}) logoColors.add(Color.valueOf(h));
        }
    }
}
