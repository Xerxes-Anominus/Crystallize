package crystallize.util;

import arc.files.Fi;
import arc.util.serialization.Jval;
import mindustry.Vars;

public final class Hjson {
    private Hjson() {}
    
    public static Jval readObject(String path, String fallbackName) {
        try {
            Fi file = Vars.tree.get(path);

            if(!file.exists()) {
                CrystLog.warn("not found @, @ used.", path, fallbackName);
                return null;
            }

            Jval root = Jval.read(file.readString());

            return root.isObject() ? root : null;

        } catch(Throwable t) {
            CrystLog.err("read error " + path + ", " + fallbackName + " used.", t);
            return null;
        }
    }

    public static boolean isObject(Jval v) {
        return v != null && v.isObject();
    }

    public static boolean isArray(Jval v) {
        return v != null && v.isArray();
    }

    public static float num(Jval j, String key, float def) {
        Jval v = isObject(j) ? j.get(key) : null;

        return v != null && v.isNumber() ? v.asFloat() : def;
    }

    public static boolean bool(Jval j, String key, boolean def) {
        Jval v = isObject(j) ? j.get(key) : null;

        return v != null && v.isBoolean() ? v.asBool() : def;
    }
    
    public static String str(Jval j, String key) {
        return str(j, key, null);
    }

    public static String str(Jval j, String key, String def) {
        Jval v = isObject(j) ? j.get(key) : null;

        return v != null && v.isString() ? v.asString() : def;
    }

    /** Doc một file hjson bất kỳ (vd. file nằm trong root của một mod khác). Trả về null nếu không có / lỗi / không phải object. */
    public static Jval readObject(Fi file, String label) {
        try {
            if(file == null || !file.exists()) return null;

            Jval root = Jval.read(file.readString());

            return root.isObject() ? root : null;

        } catch(Throwable t) {
            CrystLog.err("read error " + label + ".", t);
            return null;
        }
    }
}