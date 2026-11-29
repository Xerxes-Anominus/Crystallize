package crystallize.graphics;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.Texture.TextureFilter;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.scene.Element;
import arc.scene.Group;
import arc.scene.event.Touchable;
import arc.scene.ui.layout.Scl;
import arc.util.Disposable;
import arc.util.Log;
import arc.util.Reflect;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;

public class CrystMenu {
    private static final String LOGO_BASE = "menu/logo_base.png";
    private static final String LOGO_MASK = "menu/logo_mask.png";
    private static final int SLICES = 96;

    private static MenuConfig cfg;
    private static Seq<MenuConfig> setups;

    public static void init() {
        if(Vars.headless) return;

        Events.on(ClientLoadEvent.class, e -> {
            setups = MenuConfig.loadAll();
            cfg = setups.first();
            findMenuGroupWhenReady(0);
        });
    }

    private static void findMenuGroupWhenReady(int attempt) {
        Group menu = findMenuGroup();

        if(menu == null) {
            if(attempt < 300) {
                Time.run(1f, () -> findMenuGroupWhenReady(attempt + 1));
            } else {
                Log.warn("[Crystallize] menu groups not found after waiting for the menu UI.");
            }
            return;
        }

        try {
            applyBackground(menu);
        } catch(Throwable t) {
            Log.err("[Crystallize] cannot change menu background.", t);
        }

        try {
            applyLogo(menu);
        } catch(Throwable t) {
            Log.err("[Crystallize] cannot change menu logo.", t);
        }
    }

    private static Group findMenuGroup() {
        if(Vars.ui == null || Vars.ui.menuGroup == null) return null;
        return findMenuGroup(Vars.ui.menuGroup);
    }

    private static Group findMenuGroup(Group parent) {
        for(Element child : parent.getChildren()) {
            if(!(child instanceof Group group)) continue;
            
            if(group.find("menu container") != null || group.find("buttons") != null) return group;

            Group found = findMenuGroup(group);
            if(found != null) return found;
        }
        
        if(parent == Vars.ui.menuGroup) {
            for(Element child : parent.getChildren()) {
                if(child instanceof Group g && g.getChildren().size >= 2) return g;
            }
        }

        return null;
    }
    

    private static void applyBackground(Group menu) {
        if(menu.getChildren().size < 2) return;
        Element vanilla = menu.getChildren().first();

        Element bg = new CrystMenuBackground(setups);
        bg.touchable = Touchable.disabled;
        bg.setFillParent(true);

        menu.removeChild(vanilla);
        menu.addChildAt(0, bg);
        
        try {
            Object old = Reflect.get(Vars.ui.menufrag, "renderer");
            if(old instanceof Disposable d) d.dispose();
        } catch(Throwable ignored) {
        }
    }

    private static void applyLogo(Group menu) {
        Texture baseTex = new Texture(Vars.tree.get(LOGO_BASE));
        Texture maskTex = new Texture(Vars.tree.get(LOGO_MASK));
        baseTex.setFilter(TextureFilter.linear);
        maskTex.setFilter(TextureFilter.linear);

        TextureRegion baseRegion = new TextureRegion(baseTex);
        TextureRegion[] slices = new TextureRegion[SLICES];
        for(int i = 0; i < SLICES; i++) {
            int x0 = i * maskTex.width / SLICES, x1 = (i + 1) * maskTex.width / SLICES;
            slices[i] = new TextureRegion(maskTex, x0, 0, x1 - x0, maskTex.height);
        }
        
        Pixmap blank = new Pixmap(1, 1);
        blank.fill(0);
        Texture blankTex = new Texture(blank);
        blank.dispose();
        AtlasRegion hidden = Core.atlas.addRegion("logo", blankTex, 0, 0, 1, 1);
        hidden.width = baseTex.width;
        hidden.height = baseTex.height;
        hidden.scale = cfg.logoScale;

        final float[] quad = new float[24];
        Element logo = new Element() {
            @Override
            public void draw() {
                float width = Core.graphics.getWidth(), height = Core.graphics.getHeight() - Core.scene.marginTop;
                float scl = Scl.scl(1f) * cfg.logoScale;
                float logow = Math.min(baseTex.width * scl, Core.graphics.getWidth() - Scl.scl(20f));
                float logoh = logow * (float)baseTex.height / baseTex.width;

                float fx = (int)(width / 2f);
                float fy = (int)(height - 6 - logoh) + logoh / 2f - (Core.graphics.isPortrait() ? Scl.scl(30f) : 0f);
                if(Core.settings.getBool("macnotch")) fy -= Scl.scl(Vars.macNotchHeight);
                
                Draw.color();
                Draw.rect(baseRegion, fx, fy, logow, logoh);
                
                float phase = Time.time * cfg.logoSpeed / 60f;
                float sw = logow / SLICES;
                float left = fx - logow / 2f, bottom = fy - logoh / 2f;
                float cos = Mathf.cosDeg(cfg.logoAngle), sin = Mathf.sinDeg(cfg.logoAngle);
                float mix = Color.clearFloatBits;
                
                for(int i = 0; i < SLICES; i++) {
                    TextureRegion r = slices[i];
                    float x0 = left + sw * i, x1 = x0 + sw + 1f, y0 = bottom, y1 = bottom + logoh;
                    int o = 0;
                    for(int k = 0; k < 4; k++) {
                        float px = (k == 0 || k == 1) ? x0 : x1;
                        float py = (k == 0 || k == 3) ? y0 : y1;
                        float t = (((px - fx) * cos + (py - fy) * sin) / logow + 0.5f) * cfg.logoSpan - phase;
                        float u = (k == 0 || k == 1) ? r.u : r.u2;
                        float v = (k == 0 || k == 3) ? r.v2 : r.v;
                        quad[o++] = px;
                        quad[o++] = py;
                        quad[o++] = gradient(t).toFloatBits();
                        quad[o++] = u;
                        quad[o++] = v;
                        quad[o++] = mix;
                    }
                    Draw.vert(maskTex, quad, 0, quad.length);
                }
                Draw.color();
            }
        };
        logo.touchable = Touchable.disabled;
        logo.setFillParent(true);
        menu.addChild(logo);
    }
    
    private static Color gradient(float t) {
        int n = cfg.logoColors.size;
        t -= Mathf.floor(t);
        float p = t * n;
        int i = (int)p % n;
        float f = p - (int)p;
        return Tmp.c1.set(cfg.logoColors.get(i)).lerp(cfg.logoColors.get((i + 1) % n), f);
    }
}