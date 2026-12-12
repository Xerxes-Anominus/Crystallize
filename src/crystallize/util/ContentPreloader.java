package crystallize.util;

import arc.files.Fi;
import arc.util.serialization.Jval;
import mindustry.Vars;
import mindustry.ctype.Content;
import mindustry.ctype.ContentType;
import mindustry.mod.ClassMap;
import mindustry.mod.Mods.LoadedMod;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;

import java.lang.reflect.Constructor;

public final class ContentPreloader {
    private ContentPreloader() {}

    public static void preload(LoadedMod mod) {
        if(mod == null) return;

        preload(mod, ContentType.status, StatusEffect.class);
        preload(mod, ContentType.liquid, Liquid.class);
    }

    private static void preload(LoadedMod mod, ContentType type, Class<? extends Content> base) {
        Fi contentRoot = mod.root.child("content");
        if(!contentRoot.exists()) return;

        String lower = type.name().toLowerCase();
        String oldName = lower.endsWith("s") ? lower : lower + "s";

        for(String folderName : new String[] {type.folderName, oldName}) {
            Fi folder = contentRoot.child(folderName);
            if(!folder.exists()) continue;

            for(Fi file : folder.findAll(f -> f.extEquals("hjson") || f.extEquals("json"))) {
                create(mod, file, base);
            }
        }
    }

    private static void create(LoadedMod mod, Fi file, Class<? extends Content> base) {
        Jval root = Hjson.readObject(file, file.name());
        String typeName = Hjson.str(root, "type");
        if(typeName == null || typeName.isBlank()) return;

        Class<?> cls = resolve(typeName.trim());
        if(cls == null) {
            CrystLog.warn("@: type '@' not found.", file.name(), typeName);
            return;
        }

        if(cls == base || !base.isAssignableFrom(cls)) {
            if(cls != base) CrystLog.warn("@: '@' is not a @.", file.name(), typeName, base.getSimpleName());
            return;
        }

        String name = mod.name + "-" + file.nameWithoutExtension();
        if(Vars.content.getByName(base == Liquid.class ? ContentType.liquid : ContentType.status, name) != null) return;

        try {
            Constructor<?> cons = cls.getDeclaredConstructor(String.class);
            cons.setAccessible(true);

            Content created = (Content)cons.newInstance(name);
            created.minfo.mod = mod;
            created.minfo.sourceFile = file;

        } catch(Throwable t) {
            CrystLog.err("Cannot create " + cls.getSimpleName() + " '" + name + "' (" + file.name() + ").", t);
        }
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
}