package crystallize.world.xeno.evolve;

import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Reflect;
import crystallize.ai.StaticAI;
import crystallize.util.CrystContent;
import crystallize.world.xeno.grow.XenoCore;
import crystallize.type.unit.XenoCrystalType;
import crystallize.type.unit.XenoUnitType;
import crystallize.util.CrystLog;
import crystallize.world.xeno.XenoBlock;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import mindustry.Vars;
import mindustry.ctype.Content;
import mindustry.core.ContentLoader;
import mindustry.ctype.ContentType;
import mindustry.ctype.MappableContent;
import mindustry.mod.Mods.LoadedMod;
import mindustry.type.Category;
import mindustry.type.UnitType;
import mindustry.world.Block;
import mindustry.world.blocks.campaign.LaunchPad;
import mindustry.world.blocks.defense.Wall;
import mindustry.world.blocks.defense.turrets.Turret;
import mindustry.world.blocks.storage.StorageBlock;
import mindustry.world.blocks.storage.Unloader;
import mindustry.world.consumers.Consume;
import mindustry.world.meta.BuildVisibility;

final class EvolveFactory {
    static final String PREFIX = "crystallize-xeno-";

    static final ObjectMap<Block, Block> cloneOf = new ObjectMap<>(), originOf = new ObjectMap<>();
    static final ObjectMap<UnitType, UnitType> unitCloneOf = new ObjectMap<>(), unitOriginOf = new ObjectMap<>();
    
    static final ObjectMap<UnitType, UnitType> staticCloneOf = new ObjectMap<>();

    static final String PREFIX_STATIC = "crystallize-xeno-static-";
    
    private static final String[] SKIP = {"id", "minfo", "removed", "localizedName", "buildVisibility"};

    private static boolean created;

    private EvolveFactory() {}
    
    static boolean ready() {
        return created;
    }

    static void createAll() {
        if(created) return;
        created = true;

        LoadedMod self = Vars.mods.getMod(CrystContent.MOD_NAME);
        int blocks = 0, units = 0;

        for(Block o : new Seq<>(Vars.content.blocks())) {
            if(!canCopy(o)) continue;

            int[] snap = snapshot();

            try {
                Block c = (Block) make(o);
                c.localizedName = o.localizedName + " (Xeno)";
                c.buildVisibility = BuildVisibility.hidden;
                if(c instanceof XenoCore core) core.generate = false;
                
                c.nonOptionalConsumers = new Consume[0];
                c.optionalConsumers = new Consume[0];
                c.updateConsumers = new Consume[0];
                if(self != null) c.minfo.mod = self;

                cloneOf.put(o, c);
                originOf.put(c, o);
                blocks++;

            } catch(Throwable t) {
                rollback(snap);
                CrystLog.warn("Cannot make a xeno copy of the block '@': @", o.name, t.getCause() != null ? t.getCause() : t);
            }
        }

        for(UnitType o : new Seq<>(Vars.content.units())) {
            if(!canCopy(o)) continue;

            int[] snap = snapshot();

            try {
                UnitType c = (UnitType) make(o);
                c.localizedName = o.localizedName + " (Xeno)";
                if(self != null) c.minfo.mod = self;

                unitCloneOf.put(o, c);
                unitOriginOf.put(c, o);
                units++;

            } catch(Throwable t) {
                rollback(snap);
                CrystLog.warn("Cannot make a xeno copy of the unit '@': @", o.name, t.getCause() != null ? t.getCause() : t);
            }
        }
        
        for(UnitType o : new Seq<>(unitCloneOf.keys().toSeq())) {
            if(!hoversStill(o)) continue;

            int[] snap = snapshot();

            try {
                UnitType c = (UnitType) make(o, PREFIX_STATIC);
                c.localizedName = o.localizedName + " (Xeno)";
                if(self != null) c.minfo.mod = self;
                immobilize(c);

                staticCloneOf.put(o, c);
                
                unitOriginOf.put(c, o);

            } catch(Throwable t) {
                rollback(snap);
                CrystLog.warn("Cannot make the hovering xeno copy of the unit '@': @", o.name, t.getCause() != null ? t.getCause() : t);
            }
        }

        CrystLog.info("Evolution: @ block and @ unit copies ready.", blocks, units);
    }
    
    static boolean hoversStill(UnitType t) {
        if(t == null || t.flying || !t.hovering || t.constructor == null) return false;

        try {
            return !(t.constructor.get() instanceof mindustry.gen.Legsc);

        } catch(Throwable e) {
            return false;
        }
    }
    
    private static void immobilize(UnitType t) {
        t.hovering = true;
        t.canBoost = false;
        t.lowAltitude = false;
        t.circleTarget = false;
        t.speed = 0f;
        t.engineSize = 0f;
        
        t.aiController = StaticAI::new;
        t.controller = u -> new StaticAI();
    }
    
    private static int[] snapshot() {
        ContentType[] all = ContentType.all;
        int[] n = new int[all.length];

        for(int i = 0; i < all.length; i++) n[i] = Vars.content.getBy(all[i]).size;

        return n;
    }
    
    private static void rollback(int[] n) {
        ContentType[] all = ContentType.all;
        ObjectMap<String, MappableContent>[] names = null;
        ObjectMap<String, MappableContent> nameMap = null;

        try {
            names = Reflect.get(ContentLoader.class, Vars.content, "contentNameMap");
            nameMap = Reflect.get(ContentLoader.class, Vars.content, "nameMap");

        } catch(Throwable t) {
            CrystLog.warn("Cannot unregister the names of a failed copy: @", t);
        }

        for(int i = 0; i < all.length; i++) {
            Seq<Content> list = Vars.content.getBy(all[i]);

            while(list.size > n[i]) {
                Content c = list.pop();

                if(!(c instanceof MappableContent m)) continue;
                if(names != null && names[i] != null && names[i].get(m.name) == m) names[i].remove(m.name);
                if(nameMap != null && nameMap.get(m.name) == m) nameMap.remove(m.name);
            }
        }
    }
    
    static boolean modAllowed(Content c) {
        LoadedMod m = c.minfo.mod;

        return m == null || CrystContent.MOD_NAME.equals(m.name);
    }

    private static boolean canCopy(Block b) {
        if(b == null || b instanceof XenoBlock || originOf.containsKey(b) || b.buildType == null) return false;
        if(!modAllowed(b) || b.isFloor() || b.isOverlay() || !b.update && !(b instanceof Wall)) return false;
        if(b instanceof Turret || b instanceof Wall) return true;
        if(b.category != Category.effect) return false;

        return !(b instanceof StorageBlock) && !(b instanceof Unloader) && !(b instanceof LaunchPad);
    }

    private static boolean canCopy(UnitType t) {
        if(t == null || unitOriginOf.containsKey(t) || !modAllowed(t)) return false;
        if(t instanceof XenoUnitType || t instanceof XenoCrystalType) return false;

        return t.isEnemy && !t.internal && t.constructor != null;
    }
    
    private static Object make(Content from) throws Exception {
        return make(from, PREFIX);
    }

    private static Object make(Content from, String prefix) throws Exception {
        Class<?> type = from.getClass();
        int[] snap = snapshot();

        try {
            return make(from, prefix, type);

        } catch(Throwable t) {
            if(!type.isAnonymousClass() || !duplicateName(t)) throw t;

            // Vanilla defines content as `new Unit("x"){{ ... }}`: building that subclass re-runs its initializer, which
            // creates the nested content (e.g. "anthicus-missile") a second time. Build the plain base class instead.
            rollback(snap);

            Class<?> base = type;
            while(base.isAnonymousClass()) base = base.getSuperclass();

            return make(from, prefix, base);
        }
    }

    private static boolean duplicateName(Throwable t) {
        for(; t != null; t = t.getCause()) {
            if(t.getMessage() != null && t.getMessage().contains("same name")) return true;
        }

        return false;
    }

    private static Object make(Content from, String prefix, Class<?> type) throws Exception {
        Constructor<?> cons = null;

        for(Constructor<?> c : type.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();

            if(p.length == 0 || p[0] != String.class) continue;
            if(cons == null || p.length < cons.getParameterCount()) cons = c;
        }

        if(cons == null) throw new NoSuchMethodException(type.getName() + "(String, ...)");
        cons.setAccessible(true);

        Class<?>[] types = cons.getParameterTypes();
        Object[] args = new Object[types.length];
        args[0] = prefix + ((MappableContent) from).name;

        for(int i = 1; i < types.length; i++) {
            args[i] = types[i].isPrimitive() ? java.lang.reflect.Array.get(java.lang.reflect.Array.newInstance(types[i], 1), 0) : null;
        }

        Object to = cons.newInstance(args);

        for(Class<?> k = from.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
            for(Field f : k.getDeclaredFields()) {
                int m = f.getModifiers();

                if(Modifier.isStatic(m) || (Modifier.isFinal(m) && !f.isSynthetic()) || skipped(k, f.getName())) continue;

                try {
                    f.setAccessible(true);
                    f.set(to, f.get(from));

                } catch(Throwable ignored) {}
            }
        }

        return to;
    }

    private static boolean skipped(Class<?> owner, String name) {
        if(owner != Content.class && owner != mindustry.ctype.UnlockableContent.class && owner != Block.class && owner != UnitType.class) return false;

        for(String s : SKIP) {
            if(s.equals(name)) return true;
        }

        return false;
    }
}