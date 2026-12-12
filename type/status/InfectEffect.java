package crystallize.type.status;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.struct.Seq;
import crystallize.graphics.InfectOverlay;
import crystallize.world.xeno.evolve.XenoEvolution;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.Effect;
import mindustry.game.Team;
import mindustry.gen.Unit;
import mindustry.graphics.Pal;
import mindustry.type.StatusEffect;

public class InfectEffect extends StatusEffect {
    private static final Effect CURE = new Effect(28f, 120f, e -> {
        float size = Math.max(e.rotation, 8f);
        Draw.color(Pal.heal, Color.white, e.fout() * 0.4f);
        Lines.stroke(e.fout() * 2f);
        Lines.circle(e.x, e.y, size * (0.4f + e.finpow() * 1.1f));

        for(int i = 0; i < 6; i++) {
            float a = i * 60f + e.id * 17f;
            Lines.lineAngle(e.x + arc.math.Angles.trnsx(a, size * 0.7f * e.finpow()),
                e.y + arc.math.Angles.trnsy(a, size * 0.7f * e.finpow()), a, e.fout() * size * 0.3f);
        }

        Draw.reset();
    });
    
    private static final Seq<InfectEffect> all = new Seq<>();
    
    public Team team;
    
    public Seq<StatusEffect> cures = new Seq<>();
    
    public Effect cureEffect = CURE;
    
    public Effect transformEffect = Fx.spawn;
    
    public boolean keepHealth = true;

    public InfectEffect(String name) {
        super(name);
        all.add(this);
        InfectSystem.hook();
    }
    
    public static InfectEffect of(Unit unit) {
        for(int i = 0; i < all.size; i++) {
            InfectEffect e = all.get(i);
            if(unit.hasEffect(e)) return e;
        }

        return null;
    }
    
    public Team targetTeam() {
        Team t = team != null ? team : Vars.state.rules.waveTeam;

        return t != null ? t : Team.crux;
    }
    
    public boolean cured(Unit unit) {
        for(int i = 0; i < cures.size; i++) {
            StatusEffect c = cures.get(i);

            if(c != null && c != this && unit.hasEffect(c)) return true;
        }

        return false;
    }
    
    @Override
    public void onRemoved(Unit unit) {
        super.onRemoved(unit);

        if(Vars.net.client() || InfectSystem.converting(unit) || cureEffect == null) return;
        InfectSystem.play(cureEffect, unit.x, unit.y, unit.hitSize);
    }
}