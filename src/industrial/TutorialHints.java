package industrial;

import arc.*;
import arc.func.*;
import arc.scene.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.type.*;

import static mindustry.Vars.*;

/** Hides the classic tutorial hint bubbles while playing on the industrial planet. Classic campaign unchanged. */
public final class TutorialHints{
    private TutorialHints(){}

    static Planet planet;
    static boolean patched;

    public static void init(Planet industrialPlanet){
        planet = industrialPlanet;
        if(headless) return;
        Events.on(ClientLoadEvent.class, e -> patch());
        patch();
    }

    /** @return whether hints must stay hidden right now. */
    public static boolean hidden(){
        return planet != null && state.isCampaign() && state.getPlanet() == planet;
    }

    static void patch(){
        if(patched || ui == null || ui.hints == null) return;
        Group group = Reflect.get(ui.hints, "group");
        if(group == null || group.visibility == null) return;
        Boolp native_ = group.visibility;
        group.visibility = () -> !hidden() && native_.get();
        patched = true;
    }
}
