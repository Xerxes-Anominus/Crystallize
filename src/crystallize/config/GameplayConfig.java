package crystallize.config;

import arc.Events;
import arc.graphics.Color;
import arc.math.Mathf;
import arc.util.serialization.Jval;
import crystallize.content.CrystPlanets;
import crystallize.util.CrystContent;
import crystallize.util.CrystLog;
import crystallize.util.Hjson;
import crystallize.world.xeno.env.XenoSpike;
import mindustry.Vars;
import mindustry.ctype.ContentType;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.type.Weather;
import mindustry.type.Weather.WeatherEntry;
import mindustry.world.Block;

public final class GameplayConfig {
    public static final String PATH = "game/gameplay.hjson";

    private static final float TICKS = 60f;

    private static Jval root;
    private static boolean printLog;

    private GameplayConfig() {}

    public static void init() {
        root = Hjson.readObject(PATH, "default gameplay");
        printLog = root != null && Hjson.bool(root, "printLog", false);

        applyWaveTeam();
        applySpikes();
        Events.on(WorldLoadEvent.class, e -> applyWeather());
    }
    
    private static void applyWaveTeam() {
        Jval config = root == null ? null : root.get("team");
        if(!Hjson.isObject(config) || !Hjson.bool(config, "enabled", true)) return;

        String displayName = Hjson.str(config, "name", "Xenolith");
        if(displayName == null || displayName.isBlank()) displayName = "Xenolith";

        Team.blue.name = displayName.trim();

        Color primary = color(config, "color", "ff4fa3");
        Color light = color(config, "light", "ff9acb");
        Color dark = color(config, "dark", "bd286f");
        Team.blue.setPalette(primary, light, dark);

        if(printLog) CrystLog.info("gameplay: wave team renamed to @ with color @", displayName, primary);
    }

    private static Color color(Jval config, String key, String fallback) {
        String value = Hjson.str(config, key, fallback);
        try {
            return Color.valueOf(value == null ? fallback : value.replace("#", ""));
        } catch(Throwable ignored) {
            CrystLog.warn("gameplay.hjson: team.@ has invalid color '@'; using @.", key, value, fallback);
            return Color.valueOf(fallback);
        }
    }

    public static boolean evolutionEnabled() {
        Jval e = root == null ? null : root.get("evolution");

        return !Hjson.isObject(e) || Hjson.bool(e, "enabled", true);
    }

    public static boolean printLog() {
        return printLog;
    }

    private static Jval generator() {
        return root == null ? null : root.get("generator");
    }

    private static Jval generatorXeno() {
        Jval generator = generator();

        return Hjson.isObject(generator) ? generator.get("xeno") : null;
    }

    public static boolean virelithGeneratorEnabled() {
        Jval generator = generator();

        return !Hjson.isObject(generator) || Hjson.bool(generator, "enabled", true);
    }

    public static float virelithTerrainScale() {
        Jval generator = generator();

        return Hjson.isObject(generator) ? Math.max(0.1f, Hjson.num(generator, "terrainScale", 3.2f)) : 3.2f;
    }

    public static float virelithWallDensity() {
        Jval generator = generator();

        return Hjson.isObject(generator) ? Mathf.clamp(Hjson.num(generator, "wallDensity", 0.28f)) : 0.28f;
    }

    public static float virelithOreDensity() {
        Jval generator = generator();

        return Hjson.isObject(generator) ? Mathf.clamp(Hjson.num(generator, "oreDensity", 0.18f)) : 0.18f;
    }

    public static boolean virelithXenoEnabled() {
        Jval xeno = generatorXeno();

        return !Hjson.isObject(xeno) || Hjson.bool(xeno, "enabled", true);
    }

    public static int virelithXenoMinCores() {
        Jval xeno = generatorXeno();

        return Hjson.isObject(xeno) ? Math.max(0, (int)Hjson.num(xeno, "minCores", 0)) : 0;
    }

    public static int virelithXenoMaxCores() {
        Jval xeno = generatorXeno();

        return Hjson.isObject(xeno) ? Math.max(0, (int)Hjson.num(xeno, "maxCores", 4)) : 4;
    }

    public static float virelithXenoMaxDistance() {
        Jval xeno = generatorXeno();

        return Hjson.isObject(xeno) ? Math.max(0.01f, Hjson.num(xeno, "maxDistance", 1.65f)) : 1.65f;
    }

    /** Khoảng cách tối thiểu (ô) giữa hai XenoCore do generator đặt; 0 = không giới hạn. */
    public static float virelithXenoMinSpacing() {
        Jval xeno = generatorXeno();

        return Hjson.isObject(xeno) ? Math.max(0f, Hjson.num(xeno, "minSpacing", 0f)) : 0f;
    }

    /** true = tự nhận diện mọi XenoCore / ore của Crystallize và các mod addon (xem VirelithGenRegistry). */
    public static boolean virelithAutoDiscover() {
        Jval generator = generator();

        return !Hjson.isObject(generator) || Hjson.bool(generator, "autoDiscover", true);
    }

    public static Jval virelithXenoCoreTypes() {
        Jval xeno = generatorXeno();
        return Hjson.isObject(xeno) ? xeno.get("cores") : null;
    }

    public static Jval virelithOreTypes() {
        Jval generator = generator();
        return Hjson.isObject(generator) ? generator.get("ores") : null;
    }

    public static Jval virelithFluidConfig() {
        Jval generator = generator();
        return Hjson.isObject(generator) ? generator.get("fluid") : null;
    }

    public static Jval virelithWaveConfig() {
        Jval generator = generator();
        return Hjson.isObject(generator) ? generator.get("waves") : null;
    }

    private static void applySpikes() {
        if(root == null) return;
        Jval spikes = root.get("spikes");

        if(!Hjson.isObject(spikes)) return;
        boolean enabled = Hjson.bool(spikes, "enabled", true);
        Jval defaults = spikes.get("default");
        Jval types = spikes.get("types");

        try {
            for(Block b : Vars.content.blocks()) {
                if(!(b instanceof XenoSpike s)) continue;
                s.autoSpawn = enabled;
                if(enabled) readSpike(s, defaults);
            }

            if(Hjson.isObject(types)) applySpikeTypes(types, enabled);

        } catch(Throwable t) {
            CrystLog.err("gameplay.hjson: spikes error.", t);
        }
    }

    private static void applySpikeTypes(Jval types, boolean enabled) {
        for(var entry : types.asObject()) {
            Block b = CrystContent.find(ContentType.block, entry.key);

            if(!(b instanceof XenoSpike s)) {
                CrystLog.warn("gameplay.hjson: spikes.types: '@' is not a XenoSpike, skipped.", entry.key);
                continue;
            }

            if(enabled) readSpike(s, entry.value);
        }
    }

    private static void readSpike(XenoSpike s, Jval j) {
        if(!Hjson.isObject(j)) return;
        s.autoSpawn = Hjson.bool(j, "enabled", s.autoSpawn);
        s.spawnInterval = Hjson.num(j, "interval", s.spawnInterval / TICKS) * TICKS;
        s.spawnPerInterval = (int)Hjson.num(j, "perInterval", s.spawnPerInterval);
        s.spawnAttempts = (int)Hjson.num(j, "attempts", s.spawnAttempts);
        s.maxSpikes = (int)Hjson.num(j, "max", s.maxSpikes);
        s.avoidRadius = Hjson.num(j, "avoidRadius", s.avoidRadius);

        if(printLog) {
            CrystLog.info("gameplay: @ auto=@ interval=@s per=@ attempts=@ max=@ avoid=@",
                s.name, s.autoSpawn, s.spawnInterval / TICKS, s.spawnPerInterval, s.spawnAttempts, s.maxSpikes, s.avoidRadius);
        }
    }

    private static void applyWeather() {
        if(root == null || Vars.net.client() || Vars.state.isEditor()) return;

        if(Vars.state.getPlanet() != CrystPlanets.virelith) return;
        Jval w = root.get("weather");

        if(!Hjson.isObject(w) || !Hjson.bool(w, "enabled", true)) return;

        try {
            if(Hjson.bool(w, "replaceDefault", false)) Vars.state.rules.weather.clear();
            Jval list = w.get("entries");

            if(!Hjson.isArray(list)) return;

            for(Jval j : list.asArray()) {
                if(j.isObject()) addWeather(j);
            }

        } catch(Throwable t) {
            CrystLog.err("gameplay.hjson: weather error.", t);
        }
    }

    private static void addWeather(Jval j) {
        String type = Hjson.str(j, "type");
        Weather weather = CrystContent.find(ContentType.weather, type);

        if(weather == null) {
            CrystLog.warn("gameplay.hjson: weather not found '@', skipped.", type);
            return;
        }

        if(Vars.state.rules.weather.contains(x -> x.weather == weather)) return;
        WeatherEntry e = new WeatherEntry(weather);
        e.always = Hjson.bool(j, "always", false);
        e.intensity = Hjson.num(j, "intensity", e.intensity);
        e.minFrequency = Hjson.num(j, "minFrequency", e.minFrequency / TICKS) * TICKS;
        e.maxFrequency = Hjson.num(j, "maxFrequency", e.maxFrequency / TICKS) * TICKS;
        e.minDuration = Hjson.num(j, "minDuration", e.minDuration / TICKS) * TICKS;
        e.maxDuration = Hjson.num(j, "maxDuration", e.maxDuration / TICKS) * TICKS;
        e.cooldown = Mathf.random(e.minFrequency, e.maxFrequency);
        Vars.state.rules.weather.add(e);

        if(printLog) CrystLog.info("gameplay: weather @ always=@", weather.name, e.always);
    }
}