package crystallize.graphics;

import arc.Core;
import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.Mathf;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.pooling.Pools;
import arc.util.serialization.Jval;
import mindustry.Vars;
import mindustry.ctype.Content;
import mindustry.ctype.ContentType;
import mindustry.gen.Sounds;
import mindustry.gen.WeatherState;
import mindustry.mod.ClassMap;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;
import mindustry.type.Weather;
import mindustry.type.weather.ParticleWeather;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Weather cho menu. Cả định nghĩa lẫn cấu hình đều nằm trong menu.hjson:
 * <ul>
 *   <li>"weathers" (gốc file): tạo / chỉnh sửa weather, chỉ dùng trong menu, không đụng tới weather gốc của game.</li>
 *   <li>"background.weather" (trong mỗi setup): đặt weather vào nền, kèm intensity, gió...</li>
 * </ul>
 */
public class CrystMenuWeather {
    /** Tên content của weather tạo trong menu = PREFIX + key. */
    private static final String PREFIX = MenuConfig.MOD_NAME + "-menu-";

    /** Weather tạo trong menu.hjson, key = tên ghi trong "weathers". */
    private static final ObjectMap<String, Weather> defined = new ObjectMap<>();

    private static final String[] SPEC_KEYS = {"type", "intensity", "opacity", "fade", "windX", "windY", "sound"};

    /** Một weather đặt trong "background.weather". Mặc định là không có gì: intensity = 0. */
    public static class Spec {
        public Weather weather;
        /** 0-1, số lượng hạt / độ dày. 0 = không vẽ gì. */
        public float intensity = 0f;
        /** 0-1, độ đậm cuối cùng. */
        public float opacity = 1f;
        /** Số giây để hiện dần từ 0 tới opacity. 0 = hiện ngay. */
        public float fade = 0f;
        /** Hướng gió, chỉ có tác dụng với weather dùng useWindVector. */
        public float windX = 0f, windY = 0f;
        /** true: phát âm thanh của weather (nếu weather có sound). */
        public boolean sound = false;
    }

    /* ------------------------------------------------------------------ */
    /*  Đọc menu.hjson                                                    */
    /* ------------------------------------------------------------------ */

    /** Đọc khối "weathers" ở gốc menu.hjson, tạo các weather được định nghĩa. */
    public static void loadDefinitions(Jval obj) {
        if(obj == null) return;
        if(!obj.isObject()) {
            Log.warn("[Crystallize] menu.hjson: 'weathers' must be an object, skipped.");
            return;
        }

        for(var entry : obj.asObject()) {
            String key = entry.key;
            try {
                Weather w = define(key, entry.value);
                if(w != null) defined.put(key, w);
            } catch(Throwable t) {
                Log.err("[Crystallize] menu.hjson: weather '" + key + "' error.", t);
            }
        }
    }

    private static Weather define(String key, Jval j) throws Exception {
        if(j == null || !j.isObject()) {
            Log.warn("[Crystallize] menu.hjson: weather '@' must be an object, skipped.", key);
            return null;
        }

        Jval baseVal = j.get("base");
        if(baseVal == null || !baseVal.isString()) {
            Log.warn("[Crystallize] menu.hjson: weather '@' has no 'base' (a weather name or class like ParticleWeather / RainWeather), skipped.", key);
            return null;
        }
        String baseName = baseVal.asString();

        Weather w = create(key, baseName);
        if(w == null) return null;

        for(var field : j.asObject()) {
            if(field.key.equals("base")) continue;
            if(!setField(w, field.key, field.value)) {
                Log.warn("[Crystallize] menu.hjson: weather '@': cannot set '@' (unknown field or unsupported value).", key, field.key);
            }
        }

        try {
            w.load();
            if(w instanceof ParticleWeather p && p.drawNoise && Core.assets != null) {
                Core.assets.finishLoadingAsset("sprites/" + p.noisePath + ".png");
            }
        } catch(Throwable t) {
            Log.warn("[Crystallize] menu.hjson: weather '@': load failed (@).", key, t.toString());
        }
        return w;
    }

    /** Tạo weather mới từ weather có sẵn (sao chép toàn bộ trường) hoặc từ tên class. */
    private static Weather create(String key, String baseName) throws Exception {
        String name = PREFIX + key;

        Content existing = Vars.content.getByName(ContentType.weather, name);
        if(existing instanceof Weather w) return w;

        Content baseContent = MenuConfig.find(ContentType.weather, baseName);
        if(baseContent instanceof Weather base) {
            Weather copy = instantiate(base.getClass(), name);
            for(Class<?> c = base.getClass(); c != null && Weather.class.isAssignableFrom(c); c = c.getSuperclass()) {
                for(Field f : c.getDeclaredFields()) {
                    int m = f.getModifiers();
                    if(Modifier.isStatic(m) || Modifier.isFinal(m) || f.isSynthetic()) continue;
                    f.setAccessible(true);
                    Object v = f.get(base);
                    if(v instanceof Object[] arr) v = arr.clone();
                    f.set(copy, v);
                }
                if(c == Weather.class) break;
            }
            return copy;
        }

        Class<?> cls = ClassMap.classes.get(baseName);
        if(cls != null && Weather.class.isAssignableFrom(cls)) return instantiate(cls, name);

        Log.warn("[Crystallize] menu.hjson: weather '@': base '@' is neither a weather nor a Weather class, skipped.", key, baseName);
        return null;
    }

    private static Weather instantiate(Class<?> cls, String name) throws Exception {
        for(Class<?> c = cls; c != null && Weather.class.isAssignableFrom(c); c = c.getSuperclass()) {
            try {
                Constructor<?> ctor = c.getDeclaredConstructor(String.class);
                ctor.setAccessible(true);
                return (Weather)ctor.newInstance(name);
            } catch(NoSuchMethodException ignored) {
            }
        }
        throw new IllegalArgumentException("no (String) constructor in " + cls.getName());
    }

    private static Field findField(Class<?> cls, String name) {
        for(Class<?> c = cls; c != null && Weather.class.isAssignableFrom(c); c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                int m = f.getModifiers();
                if(Modifier.isStatic(m) || Modifier.isFinal(m) || f.isSynthetic()) return null;
                f.setAccessible(true);
                return f;
            } catch(NoSuchFieldException ignored) {
            }
            if(c == Weather.class) break;
        }
        return null;
    }

    private static boolean setField(Weather w, String name, Jval v) throws Exception {
        Field f = findField(w.getClass(), name);
        if(f == null || v == null) return false;
        Class<?> t = f.getType();

        if(t == float.class && v.isNumber()) {
            f.setFloat(w, v.asFloat());
        }else if(t == int.class && v.isNumber()) {
            f.setInt(w, v.asInt());
        }else if(t == boolean.class && v.isBoolean()) {
            f.setBoolean(w, v.asBool());
        }else if(t == String.class && v.isString()) {
            f.set(w, v.asString());
        }else if(t == Color.class && v.isString()) {
            Color old = (Color)f.get(w);
            Color neu = Color.valueOf(v.asString());
            f.set(w, neu);
            //trong game noiseColor và color là cùng một object, giữ quan hệ đó nếu chúng đang là một
            if(w instanceof ParticleWeather p && name.equals("color") && p.noiseColor == old) p.noiseColor = neu;
        }else if(t == Sound.class && v.isString()) {
            f.set(w, sound(v.asString()));
        }else if(t == Liquid.class && v.isString()) {
            Content c = MenuConfig.find(ContentType.liquid, v.asString());
            if(!(c instanceof Liquid)) return false;
            f.set(w, c);
        }else if(t == StatusEffect.class && v.isString()) {
            Content c = MenuConfig.find(ContentType.status, v.asString());
            if(!(c instanceof StatusEffect)) return false;
            f.set(w, c);
        }else {
            return false;
        }
        return true;
    }

    private static Sound sound(String name) {
        try {
            Object o = Sounds.class.getField(name).get(null);
            if(o instanceof Sound s) return s;
        } catch(Throwable ignored) {
        }
        return Vars.tree.loadSound(name);
    }

    /** Tìm weather theo tên: ưu tiên weather tạo trong menu.hjson, sau đó tới weather của game / mod. */
    public static Weather resolve(String name) {
        if(name == null) return null;
        Weather w = defined.get(name);
        if(w != null) return w;
        Content c = MenuConfig.find(ContentType.weather, name);
        return c instanceof Weather ww ? ww : null;
    }

    /** Đọc một phần tử của "background.weather". Trả về null nếu không dùng được. */
    public static Spec readSpec(Jval j) {
        if(j == null || !j.isObject()) return null;

        for(var entry : j.asObject()) {
            boolean known = false;
            for(String k : SPEC_KEYS) if(k.equals(entry.key)) { known = true; break; }
            if(!known) Log.warn("[Crystallize] menu.hjson: weather entry has unknown key '@' (valid: type, intensity, opacity, fade, windX, windY, sound).", entry.key);
        }

        Jval type = j.get("type");
        if(type == null || !type.isString()) {
            Log.warn("[Crystallize] menu.hjson: weather entry has no 'type', skipped.");
            return null;
        }
        Weather w = resolve(type.asString());
        if(w == null) {
            Log.warn("[Crystallize] menu.hjson: weather '@' not found, skipped.", type.asString());
            return null;
        }

        Spec s = new Spec();
        s.weather = w;
        s.intensity = Mathf.clamp(num(j, "intensity", s.intensity));
        s.opacity = Mathf.clamp(num(j, "opacity", s.opacity));
        s.fade = Math.max(0f, num(j, "fade", s.fade));
        s.windX = num(j, "windX", s.windX);
        s.windY = num(j, "windY", s.windY);
        Jval snd = j.get("sound");
        if(snd != null && snd.isBoolean()) s.sound = snd.asBool();
        return s;
    }

    private static float num(Jval j, String key, float def) {
        Jval v = j.get(key);
        return v != null && v.isNumber() ? v.asFloat() : def;
    }

    /* ------------------------------------------------------------------ */
    /*  Chạy trong menu                                                   */
    /* ------------------------------------------------------------------ */

    private static class Entry {
        final Spec spec;
        final WeatherState state;

        Entry(Spec spec) {
            this.spec = spec;
            //không add() vào Groups: menu tự cập nhật và vẽ, game không đụng tới
            state = spec.weather.type.get();
            state.weather = spec.weather;
            state.intensity = spec.intensity;
            state.life = Float.MAX_VALUE;
            state.opacity = spec.fade > 0f ? 0f : spec.opacity;
            state.windVector.set(spec.windX, spec.windY);
        }
    }

    private final Seq<Entry> entries = new Seq<>();

    public CrystMenuWeather(Seq<Spec> specs) {
        for(Spec s : specs) {
            try {
                entries.add(new Entry(s));
            } catch(Throwable t) {
                Log.err("[Crystallize] cannot create menu weather " + s.weather.name + ".", t);
            }
        }
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public void update() {
        for(Entry e : entries) {
            if(e.spec.fade > 0f) {
                e.state.opacity = Mathf.approachDelta(e.state.opacity, e.spec.opacity, 1f / (e.spec.fade * 60f));
            }
            if(e.spec.sound) {
                try {
                    e.spec.weather.updateEffect(e.state);
                } catch(Throwable ignored) {
                }
            }
        }
    }

    /** Phần vẽ dưới vật thể (splash của mưa...). Gọi khi đang dùng camera của menu. */
    public void drawUnder() {
        for(Entry e : entries) draw(e, false);
    }

    /** Phần vẽ phủ lên trên (mưa, tuyết, bão cát, sương...). Gọi khi đang dùng camera của menu. */
    public void drawOver() {
        for(Entry e : entries) draw(e, true);
    }

    private void draw(Entry e, boolean over) {
        if(e.state.intensity <= 0f || e.state.opacity <= 0.0001f) return;

        Draw.color();
        Draw.alpha(e.state.opacity * e.spec.weather.opacityMultiplier);
        try {
            if(over) e.spec.weather.drawOver(e.state);
            else e.spec.weather.drawUnder(e.state);
        } catch(Throwable t) {
            Log.err("[Crystallize] menu weather " + e.spec.weather.name + " draw error, disabled.", t);
            e.state.intensity = 0f;
        }
        Draw.reset();
    }

    public void dispose() {
        for(Entry e : entries) Pools.free(e.state);
        entries.clear();
    }
}
