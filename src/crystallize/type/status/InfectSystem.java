package crystallize.type.status;

import arc.Events;
import arc.graphics.Color;
import arc.math.Mathf;
import arc.struct.IntSet;
import arc.struct.Seq;
import crystallize.world.xeno.evolve.XenoEvolution;
import mindustry.Vars;
import mindustry.entities.Effect;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.Call;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.gen.Unit;
import mindustry.type.UnitType;

public final class InfectSystem {
    private static final float DONE = 8f;
    
    private static final class Job {
        final Unit unit;
        final InfectEffect effect;

        Job(Unit unit, InfectEffect effect) {
            this.unit = unit;
            this.effect = effect;
        }

        Unit unit() { return unit; }
        InfectEffect effect() { return effect; }
    }

    private static final Seq<Job> cures = new Seq<>(), done = new Seq<>();
    
    private static final IntSet converting = new IntSet();
    private static boolean hooked;

    private InfectSystem() {}
    
    static void hook() {
        if(hooked) return;
        hooked = true;

        Events.run(Trigger.update, InfectSystem::update);
        Events.on(WorldLoadEvent.class, e -> converting.clear());
    }

    static boolean converting(Unit u) {
        return converting.contains(u.id);
    }
    
    static void play(Effect fx, float x, float y, float rotation) {
        if(fx == null) return;

        if(Vars.net.active()) Call.effect(fx, x, y, rotation, Color.white);
        else fx.at(x, y, rotation);
    }

    private static void update() {
        if(Vars.net.client() || !Vars.state.isGame() || Vars.state.isPaused()) return;

        cures.clear();
        done.clear();

        Groups.unit.each(u -> {
            if(u.dead) return;

            InfectEffect ie = InfectEffect.of(u);
            if(ie == null) return;

            if(ie.cured(u)) cures.add(new Job(u, ie));
            else if(u.getDuration(ie) <= DONE) done.add(new Job(u, ie));
        });
        
        for(Job j : cures) {
            if(j.unit.isAdded()) j.unit.unapply(j.effect);
        }

        for(Job j : done) {
            if(j.unit.isAdded() && !j.unit.dead) convert(j.unit, j.effect);
        }

        cures.clear();
        done.clear();
    }

    private static void convert(Unit u, InfectEffect fx) {
        Team to = fx.targetTeam();

        if(u.team == to) {
            u.unapply(fx);
            return;
        }

        converting.add(u.id);

        try {
            UnitType from = u.type;
            boolean air = from.flying;
            
            UnitType into = XenoEvolution.infectedCopy(from);

            if(into == null && !air) into = from;
            float x = u.x, y = u.y, rot = u.rotation;
            float share = fx.keepHealth ? Mathf.clamp(u.health / Math.max(1f, u.maxHealth), 0.05f, 1f) : 1f;
            
            Player p = u.getPlayer();
            if(p != null) p.clearUnit();

            play(fx.transformEffect, x, y, from.hitSize);

            if(air) {
                
                u.kill();
                if(u.isAdded()) u.destroy();
                if(u.isAdded()) u.remove();

            } else {
                u.remove();
            }

            if(into == null) return;
            UnitType type = into;

            Unit n = type.spawn(to, x, y);

            if(n == null) return;
            n.rotation = rot;
            n.health = n.maxHealth * share;

        } finally {
            converting.remove(u.id);
        }
    }
}