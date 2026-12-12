package crystallize.util;

import arc.files.Fi;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Reflect;
import arc.util.serialization.Jval;
import arc.util.serialization.Jval.Jformat;
import mindustry.Vars;
import mindustry.ctype.Content;
import mindustry.ctype.ContentType;
import mindustry.mod.ClassMap;
import mindustry.mod.ContentParser;
import mindustry.mod.Mods;
import mindustry.mod.Mods.LoadedMod;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.world.Block;

import java.lang.reflect.Constructor;

public final class CrystContentParser extends ContentParser {
    private static final Seq<Class<?>> registered = new Seq<>();

    private CrystContentParser() {}
    
    public static boolean install() {
        try {
            ContentParser old = Reflect.get(Mods.class, Vars.mods, "parser");
            if(old instanceof CrystContentParser) return true;

            CrystContentParser parser = new CrystContentParser();
            parser.copyListeners(old);
            Reflect.set(Mods.class, Vars.mods, "parser", parser);

            return true;

        } catch(Throwable t) {
            CrystLog.err("Unable to install the content parser, falling back to preloading.", t);
            return false;
        }
    }
    
    public static void register(Class<?>... classes) {
        for(Class<?> c : classes) {
            if(Content.class.isAssignableFrom(c) && !registered.contains(c, true)) registered.add(c);
        }
    }

    private void copyListeners(ContentParser old) {
        if(old == null) return;

        Seq<Object> listeners = Reflect.get(ContentParser.class, old, "listeners");
        Seq<Object> mine = Reflect.get(ContentParser.class, this, "listeners");

        if(listeners != null && mine != null) mine.addAll(listeners);
    }

    @Override
    public void checkInit() {
        super.checkInit();

        ObjectMap<Class<?>, ContentType> types = Reflect.get(ContentParser.class, this, "contentTypes");

        for(Class<?> c : registered) {
            ContentType type = contentTypeOf(c);
            if(type != null) types.put(c, type);
        }
    }

    @Override
    public Content parse(LoadedMod mod, String name, String json, Fi file, ContentType type) throws Exception {
        if(CrystContent.MOD_NAME.equals(mod.name) && (type == ContentType.status || type == ContentType.liquid)) {
            json = withCustomClass(mod, name, json, file, type);
        }

        return super.parse(mod, name, json, file, type);
    }

    private static String withCustomClass(LoadedMod mod, String name, String json, Fi file, ContentType type) {
        try {
            Jval root = Jval.read(json);
            if(!root.isObject()) return json;

            String typeName = Hjson.str(root, "type");
            if(typeName == null || typeName.isBlank()) return json;

            Class<?> base = type == ContentType.status ? StatusEffect.class : Liquid.class;
            Class<?> cls = resolve(typeName.trim());

            if(cls == null || !base.isAssignableFrom(cls)) {
                CrystLog.warn("@: '@' is not a valid @ type.", file.name(), typeName, base.getSimpleName());
                return json;
            }

            if(cls != base) create(mod, name, file, type, cls);

            root.remove("type");

            return root.toString(Jformat.plain);

        } catch(Throwable t) {
            CrystLog.err("Cannot prepare " + file.name() + ".", t);
            return json;
        }
    }

    private static void create(LoadedMod mod, String name, Fi file, ContentType type, Class<?> cls) throws Exception {
        String fullName = mod.name + "-" + name;
        if(Vars.content.getByName(type, fullName) != null || Vars.content.getByName(type, name) != null) return;

        Constructor<?> cons = cls.getDeclaredConstructor(String.class);
        cons.setAccessible(true);

        Content created = (Content)cons.newInstance(fullName);
        created.minfo.mod = mod;
        created.minfo.sourceFile = file;
    }

    private static Class<?> resolve(String name) {
        Class<?> cls = ClassMap.classes.get(Character.toUpperCase(name.charAt(0)) + name.substring(1));
        if(cls != null) return cls;

        try {
            return Class.forName(name, true, Vars.mods.mainLoader());
        } catch(Throwable ignored) {
            return null;
        }
    }

    private static ContentType contentTypeOf(Class<?> c) {
        if(Block.class.isAssignableFrom(c)) return ContentType.block;
        if(UnitType.class.isAssignableFrom(c)) return ContentType.unit;
        if(Liquid.class.isAssignableFrom(c)) return ContentType.liquid;
        if(StatusEffect.class.isAssignableFrom(c)) return ContentType.status;
        if(Item.class.isAssignableFrom(c)) return ContentType.item;

        return null;
    }
}