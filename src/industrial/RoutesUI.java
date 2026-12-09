package industrial;

import arc.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;
import mindustry.world.blocks.campaign.LaunchPad.*;

import static mindustry.Vars.*;

/** Adds a "destinations per item" button to the launch pad panel on the industrial planet. */
public final class RoutesUI{
    private RoutesUI(){}

    static final String buttonName = "industrial-routes";
    static BaseDialog dialog;

    public static void init(){
        if(headless) return;
        Core.app.addListener(new arc.ApplicationListener(){
            @Override
            public void update(){
                attach();
            }
        });
    }

    static void attach(){
        if(control == null || control.input == null || !state.isCampaign() || state.getPlanet() != IndustrialMod.planet) return;
        var config = control.input.config;
        if(!config.isShown() || !(config.getSelected() instanceof LaunchPadBuild)) return;
        Table table = Reflect.get(config, "table");
        if(table == null || table.find(buttonName) != null) return;
        table.button(Icon.list, Styles.cleari, RoutesUI::show).size(40f).name(buttonName).tooltip("@industrial.routes.title");
        table.pack();
    }

    public static void show(){
        if(dialog == null){
            dialog = new BaseDialog("@industrial.routes.title");
            dialog.addCloseButton();
        }
        rebuild();
        dialog.show();
    }

    static void rebuild(){
        Sector from = state.rules.sector;
        dialog.cont.clear();
        if(from == null) return;

        Sector fallback = from.info.destination == from ? null : from.info.destination;
        dialog.cont.add(Core.bundle.format("industrial.routes.default", fallback == null ? Core.bundle.get("sectors.nonelaunch") : fallback.name()))
            .wrap().width(420f).padBottom(8f).row();

        Seq<Item> items = new Seq<>();
        var core = player.team().core();
        for(Item item : content.items()){
            boolean exported = from.info.export.containsKey(item) && from.info.export.get(item).mean > 0f;
            if(ExportRoutes.routed(from, item) || exported || (core != null && core.items.has(item))) items.add(item);
        }

        dialog.cont.pane(list -> {
            for(Item item : items){
                Sector dest = ExportRoutes.destination(from, item);
                boolean own = ExportRoutes.routed(from, item);
                list.image(item.uiIcon).size(32f).padRight(6f);
                list.add(item.localizedName).left().width(130f);
                list.add((own ? "[accent]" : "[lightgray]") + (dest == null || dest == from ? "-" : dest.name())).left().width(170f).wrap();
                list.button(Icon.upOpen, Styles.cleari, () -> ui.planet.showSelect(from, other -> {
                    if(other.planet == from.planet) ExportRoutes.set(from, item, other);
                    rebuild();
                })).size(40f);
                list.button(Icon.cancel, Styles.cleari, () -> {
                    ExportRoutes.set(from, item, null);
                    rebuild();
                }).size(40f).disabled(b -> !own).row();
            }
        }).growX();
    }
}
