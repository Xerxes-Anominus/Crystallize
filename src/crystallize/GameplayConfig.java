package crystallize;

import arc.Events;
import arc.files.Fi;
import arc.util.Log;
import arc.util.serialization.Jval;
import crystallize.graphics.MenuConfig;
import crystallize.world.xeno.grow.XenoSpike;
import mindustry.Vars;
import mindustry.ctype.ContentType;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.type.Weather;
import mindustry.type.Weather.WeatherEntry;
import mindustry.world.Block;

public class GameplayConfig {
    public static final String PATH = "game/gameplay.hjson";
    private static final float TICKS = 60f;

    private static boolean printLog = false;
    private static Jval root;

    public static void init() {
        load();
        applySpikes();
        Events.on(WorldLoadEvent.class, e -> applyWeather());
    }

    private static void load() {
        root = null;
        try {
            Fi file = Vars.tree.get(PATH);
            if(file.exists()) root = Jval.read(file.readString());
            else Log.warn("[Crystallize] not found @, default gameplay used.", PATH);
        } catch(Throwable t) {
            Log.err("[Crystallize] read error " + PATH + ", default gameplay used.", t);
        }
        if(root != null && !root.isObject()) root = null;
        printLog = root != null && bool(root, "printLog", false);
    }

    private static void applySpikes() {
        if(root == null) return;
        Jval spikes = root.get("spikes");
        if(spikes == null || !spikes.isObject()) return;

        boolean enabled = bool(spikes, "enabled", true);
        Jval def = spikes.get("default");
        Jval types = spikes.get("types");

        try {
            for(Block b : Vars.content.blocks()) {
                if(!(b instanceof XenoSpike s)) continue;
                s.autoSpawn = enabled;
                if(!enabled) continue;
                readSpike(s, def);
            }

            if(types != null && types.isObject()) {
                for(var entry : types.asObject()) {
                    Block b = MenuConfig.find(ContentType.block, entry.key);
                    if(!(b instanceof XenoSpike s)) {
                        Log.warn("[Crystallize] gameplay.hjson: spikes.types: '@' is not a XenoSpike, skipped.", entry.key);
                        continue;
                    }
                    if(!enabled) continue;
                    readSpike(s, entry.value);
                }
            }
        } catch(Throwable t) {
            Log.err("[Crystallize] gameplay.hjson: spikes error.", t);
        }
    }

    private static void readSpike(XenoSpike s, Jval j) {
        if(j == null || !j.isObject()) return;

        s.autoSpawn = bool(j, "enabled", s.autoSpawn);
        s.spawnInterval = num(j, "interval", s.spawnInterval / TICKS) * TICKS;
        s.spawnPerInterval = (int)num(j, "perInterval", s.spawnPerInterval);
        s.spawnAttempts = (int)num(j, "attempts", s.spawnAttempts);
        s.maxSpikes = (int)num(j, "max", s.maxSpikes);
        s.avoidRadius = num(j, "avoidRadius", s.avoidRadius);

        if(printLog) {
            Log.info("[Crystallize] gameplay: @ auto=@ interval=@s per=@ attempts=@ max=@ avoid=@",
                s.name, s.autoSpawn, s.spawnInterval / TICKS, s.spawnPerInterval, s.spawnAttempts, s.maxSpikes, s.avoidRadius);
        }
    }

    private static void applyWeather() {
        if(root == null) return;
        if(Vars.net.client() || Vars.state.isEditor()) return;
        if(Vars.state.getPlanet() != CrystPlanets.virelith) return;

        Jval w = root.get("weather");
        if(w == null || !w.isObject() || !bool(w, "enabled", true)) return;

        try {
            if(bool(w, "replaceDefault", false)) Vars.state.rules.weather.clear();

            Jval list = w.get("entries");
            if(list == null || !list.isArray()) return;

            for(Jval j : list.asArray()) {
                if(!j.isObject()) continue;

                String type = j.has("type") && j.get("type").isString() ? j.get("type").asString() : null;
                Weather weather = MenuConfig.find(ContentType.weather, type);
                if(weather == null) {
                    Log.warn("[Crystallize] gameplay.hjson: weather not found '@', skipped.", type);
                    continue;
                }

                if(Vars.state.rules.weather.contains(x -> x.weather == weather)) continue;

                WeatherEntry e = new WeatherEntry(weather);
                e.always = bool(j, "always", false);
                e.intensity = num(j, "intensity", e.intensity);
                e.minFrequency = num(j, "minFrequency", e.minFrequency / TICKS) * TICKS;
                e.maxFrequency = num(j, "maxFrequency", e.maxFrequency / TICKS) * TICKS;
                e.minDuration = num(j, "minDuration", e.minDuration / TICKS) * TICKS;
                e.maxDuration = num(j, "maxDuration", e.maxDuration / TICKS) * TICKS;
                e.cooldown = arc.math.Mathf.random(e.minFrequency, e.maxFrequency);

                Vars.state.rules.weather.add(e);
                if(printLog) Log.info("[Crystallize] gameplay: weather @ always=@", weather.name, e.always);
            }
        } catch(Throwable t) {
            Log.err("[Crystallize] gameplay.hjson: weather error.", t);
        }
    }

    private static float num(Jval j, String key, float def) {
        Jval v = j.get(key);
        return v != null && v.isNumber() ? v.asFloat() : def;
    }

    private static boolean bool(Jval j, String key, boolean def) {
        Jval v = j.get(key);
        return v != null && v.isBoolean() ? v.asBool() : def;
    }
}
