package crystallize.graphics.menu;

import arc.graphics.Color;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.serialization.Jval;
import crystallize.util.CrystContent;
import crystallize.util.CrystLog;
import crystallize.util.Hjson;
import mindustry.ctype.ContentType;
import mindustry.world.Block;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.OverlayFloor;

public class MenuConfig {

    public static final String PATH = "menu/menu.hjson";

    private static final String[] DEFAULT_LOGO_COLORS = {"9B59D0", "FF69B4", "5BC8FF"};

    public static boolean printLog = false;
    
    public String name = "";
    public float weight = 0f;
    
    public float darkness = 0f;
    public float wallDarkness = 0f;
    public final Seq<Block[]> primary = new Seq<>();
    public final Seq<Block[]> secondary = new Seq<>();
    public final Seq<Block> ores = new Seq<>();
    public final Seq<Pool> pools = new Seq<>();
    public final Seq<Decor> decor = new Seq<>();
    
    public final Seq<CrystMenuWeather.Spec> weather = new Seq<>();
    
    public float logoScale = 0.36f;
    public float logoSpeed = 0.15f;
    public float logoSpan = 1f;
    public float logoAngle = 0f;
    public final Seq<Color> logoColors = new Seq<>();
    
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

    public boolean hasTerrain() {
        return !primary.isEmpty() || !secondary.isEmpty();
    }

    public static void info(String text, Object... args) {
        if(printLog) CrystLog.info(text, args);
    }

    public static void debug(String text, Object... args) {
        if(printLog) CrystLog.debug(text, args);
    }

    public static Seq<MenuConfig> loadAll() {
        Jval root = Hjson.readObject(PATH, "normal config");
        printLog = root != null && Hjson.bool(root, "printLog", false);

        MenuConfig logo = new MenuConfig();

        if(root != null) {
            try {
                CrystMenuWeather.loadDefinitions(root.get("weathers"));
            } catch(Throwable t) {
                CrystLog.err("menu.hjson: weathers error.", t);
            }

            try {
                logo.readLogo(root.get("logo"));
            } catch(Throwable t) {
                CrystLog.err("menu.hjson: logo error.", t);
            }
        }

        Seq<MenuConfig> out = new Seq<>();

        for(Jval section : setupSections(root)) {
            out.add(createSetup(section, logo));
        }

        return out;
    }
    
    private static Seq<Jval> setupSections(Jval root) {
        Seq<Jval> sections = new Seq<>();

        if(root != null) {
            Jval list = root.get("setups");

            if(Hjson.isArray(list)) {
                for(Jval v : list.asArray()) {
                    if(v.isObject()) sections.add(v);
                }
            }

            if(sections.isEmpty()) sections.add(root);
        }

        if(sections.isEmpty()) sections.add(Jval.newObject());

        return sections;
    }

    private static MenuConfig createSetup(Jval j, MenuConfig logo) {
        MenuConfig c = new MenuConfig();
        String setupName = Hjson.str(j, "name");
        c.name = setupName != null ? setupName : "";
        c.weight = Math.max(0f, Hjson.num(j, "weight", 0f));

        try {
            c.readBackground(j.get("background"));
        } catch(Throwable t) {
            CrystLog.err("menu.hjson: background error in " + c.name, t);
        }

        try {
            c.readWeather(j.get("weather"));
        } catch(Throwable t) {
            CrystLog.err("menu.hjson: weather error in " + c.name, t);
        }

        c.logoScale = logo.logoScale;
        c.logoSpeed = logo.logoSpeed;
        c.logoSpan = logo.logoSpan;
        c.logoAngle = logo.logoAngle;
        c.logoColors.set(logo.logoColors);
        c.applyFallbacks();

        return c;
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

    private void applyFallbacks() {
        wallDarkness = Math.max(0f, Math.min(wallDarkness, 1f));

        if(logoColors.size < 2) {
            logoColors.clear();
            for(String h : DEFAULT_LOGO_COLORS) logoColors.add(Color.valueOf(h));
        }
    }

    private void readBackground(Jval j) {
        if(!Hjson.isObject(j)) return;
        darkness = Hjson.num(j, "darkness", darkness);
        wallDarkness = Hjson.num(j, "wallDarkness", wallDarkness);
        readPools(j.get("pools"));
        readDecor(j.get("decor"));
        readWeather(j.get("weather"));
        readPairs(j.get("primary"), primary);
        readPairs(j.get("secondary"), secondary);
        readOres(j.get("ores"));
    }

    private void readOres(Jval arr) {
        if(!Hjson.isArray(arr)) return;

        for(Jval v : arr.asArray()) {
            Block b = CrystContent.find(ContentType.block, v.asString());

            if(b instanceof OverlayFloor) ores.add(b);
            else warnMissing("ore", v.asString());
        }
    }

    private void readPools(Jval arr) {
        if(!Hjson.isArray(arr)) return;

        for(Jval v : arr.asArray()) {
            if(!v.isObject()) continue;
            Block f = CrystContent.find(ContentType.block, Hjson.str(v, "floor"));

            if(!(f instanceof Floor)) {
                warnMissing("pool floor", String.valueOf(Hjson.str(v, "floor")));
                continue;
            }

            Pool p = new Pool();
            p.floor = f;
            Block shore = CrystContent.find(ContentType.block, Hjson.str(v, "shore"));
            if(shore instanceof Floor) p.shore = shore;
            p.threshold = Hjson.num(v, "threshold", p.threshold);
            p.shoreWidth = Hjson.num(v, "shoreWidth", p.shoreWidth);
            p.scale = Math.max(2f, Hjson.num(v, "scale", p.scale));
            p.carve = Hjson.bool(v, "carve", p.carve);
            pools.add(p);
        }
    }

    private void readDecor(Jval arr) {
        if(!Hjson.isArray(arr)) return;

        for(Jval v : arr.asArray()) {
            if(!v.isObject()) continue;
            Block b = CrystContent.find(ContentType.block, Hjson.str(v, "block"));

            if(b == null || b.size != 1) {
                warnMissing("decor block (1x1)", String.valueOf(Hjson.str(v, "block")));
                continue;
            }

            Decor d = new Decor();
            d.block = b;
            d.chance = Hjson.num(v, "chance", d.chance);
            d.cluster = Hjson.num(v, "cluster", d.cluster);
            d.scale = Math.max(2f, Hjson.num(v, "scale", d.scale));
            d.liquid = Hjson.bool(v, "liquid", d.liquid);
            readDecorFloors(v.get("floors"), d);
            decor.add(d);
        }
    }

    private void readDecorFloors(Jval arr, Decor d) {
        if(!Hjson.isArray(arr)) return;

        for(Jval f : arr.asArray()) {
            Block fb = CrystContent.find(ContentType.block, f.asString());

            if(fb instanceof Floor) d.floors.add(fb);
            else warnMissing("decor floor", f.asString());
        }
    }

    private void readWeather(Jval arr) {
        if(!Hjson.isArray(arr)) return;

        for(Jval v : arr.asArray()) {
            CrystMenuWeather.Spec spec = CrystMenuWeather.readSpec(v);
            if(spec != null) weather.add(spec);
        }
    }
    
    private void readPairs(Jval arr, Seq<Block[]> out) {
        if(!Hjson.isArray(arr)) return;

        for(Jval pair : arr.asArray()) {
            if(!pair.isArray() || pair.asArray().size < 2) continue;
            Block f = CrystContent.find(ContentType.block, pair.asArray().get(0).asString());
            Block w = CrystContent.find(ContentType.block, pair.asArray().get(1).asString());

            if(f instanceof Floor && w != null) out.add(new Block[]{f, w});
            else warnMissing("floor/wall", pair.toString());
        }
    }

    private void readLogo(Jval j) {
        if(!Hjson.isObject(j)) return;
        logoScale = Hjson.num(j, "scale", logoScale);
        logoSpeed = Hjson.num(j, "speed", logoSpeed);
        logoSpan = Hjson.num(j, "span", logoSpan);
        logoAngle = Hjson.num(j, "angle", logoAngle);

        Jval list = j.get("colors");

        if(!Hjson.isArray(list)) return;

        for(Jval v : list.asArray()) {
            try {
                logoColors.add(Color.valueOf(v.asString()));
            } catch(Throwable t) {
                CrystLog.warn("menu.hjson: wrong logo color: @", v.toString());
            }
        }
    }

    private static void warnMissing(String kind, String name) {
        CrystLog.warn("menu.hjson: not found @ '@', skipped.", kind, name);
    }
}