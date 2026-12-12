package crystallize.world.xeno.evolve;

import arc.Core;
import arc.Events;
import arc.scene.ui.Dialog;
import arc.struct.ObjectSet;
import arc.struct.Seq;
import arc.util.Reflect;
import crystallize.util.CrystLog;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.Rules;
import mindustry.graphics.Pal;
import mindustry.ui.dialogs.CustomRulesDialog;

final class EvolveRulesUI {
    private static final String OVERRIDE = "rules.crystallize-evolve-override";
    private static final String ALLOW = "rules.crystallize-evolve-campaign-pool";

    private EvolveRulesUI() {}

    static void install() {
        if(Vars.headless) return;

        Events.on(ClientLoadEvent.class, e -> {
            try {
                Seq<CustomRulesDialog> dialogs = new Seq<>();
                find(Vars.ui, 0, new ObjectSet<>(), dialogs);

                if(dialogs.isEmpty()) CrystLog.warn("No rules dialog found, the evolution rule has no checkbox.");

                for(CustomRulesDialog d : dialogs) d.additionalSetup.add(() -> build(d));

            } catch(Throwable t) {
                CrystLog.err("Unable to add the evolution rule to the rules dialogs.", t);
            }
        });
    }
    
    private static void find(Object owner, int depth, ObjectSet<Object> seen, Seq<CustomRulesDialog> out) throws Exception {
        for(Class<?> c = owner.getClass(); c != null && c != Dialog.class && c != Object.class; c = c.getSuperclass()) {
            for(Field f : c.getDeclaredFields()) {
                if(Modifier.isStatic(f.getModifiers()) || !Dialog.class.isAssignableFrom(f.getType())) continue;
                f.setAccessible(true);
                Object value = f.get(owner);

                if(value == null || !seen.add(value)) continue;

                if(value instanceof CustomRulesDialog d) out.add(d);
                else if(depth < 3) find(value, depth + 1, seen, out);
            }
        }
    }

    private static boolean matches(CustomRulesDialog d, String key) {
        return d.ruleSearch == null || Core.bundle.get(key).toLowerCase().contains(d.ruleSearch);
    }

    private static void build(CustomRulesDialog d) {
        boolean override = matches(d, OVERRIDE), allow = matches(d, ALLOW);

        if(!override && !allow) return;
        Rules rules = Reflect.get(CustomRulesDialog.class, d, "rules");

        d.current.add("@rules.title.crystallize").color(Pal.accent).left().padTop(12f).row();
        
        if(override) {
            var cell = d.current.check("@" + OVERRIDE, on -> {
                if(!on) rules.tags.remove(XenoEvolution.RULE_CAMPAIGN_POOL);
                else if(!rules.tags.containsKey(XenoEvolution.RULE_CAMPAIGN_POOL)) {
                    rules.tags.put(XenoEvolution.RULE_CAMPAIGN_POOL, String.valueOf(XenoEvolution.campaignPoolAllowed(rules)));
                }
            }).checked(rules.tags.containsKey(XenoEvolution.RULE_CAMPAIGN_POOL));

            cell.get().left();
            d.current.row();
        }

        if(allow) {
            var cell = d.current.check("@" + ALLOW, value -> {
                if(rules.tags.containsKey(XenoEvolution.RULE_CAMPAIGN_POOL)) {
                    rules.tags.put(XenoEvolution.RULE_CAMPAIGN_POOL, String.valueOf(value));
                }
            }).update(box -> {
                box.setChecked(XenoEvolution.campaignPoolAllowed(rules));
                box.setDisabled(!rules.tags.containsKey(XenoEvolution.RULE_CAMPAIGN_POOL));
            });

            cell.get().left();
            d.current.row();
        }
    }
}