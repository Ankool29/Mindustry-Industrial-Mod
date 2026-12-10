package industrial;

import arc.*;
import arc.struct.*;
import mindustry.gen.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import static mindustry.Vars.*;

/** Overview of the launch pads of the sector: what each one sends, how much and where. Opened from any pad. */
public final class RoutesUI{
    private RoutesUI(){}

    static BaseDialog dialog;

    public static void show(){
        if(!ExportRoutes.active()) return;
        if(dialog == null){
            dialog = new BaseDialog("@industrial.pads.title");
            dialog.addCloseButton();
            dialog.buttons.button("@industrial.map.title", Icon.map, LogisticsMap::show).size(210f, 64f);
        }
        rebuild();
        dialog.show();
    }

    static void hide(){
        if(dialog != null) dialog.hide();
    }

    static void rebuild(){
        dialog.cont.clear();
        if(!ExportRoutes.active()) return;
        Seq<RoutedPad> pads = ExportRoutes.pads();
        dialog.cont.add("@industrial.pads.hint").color(arc.graphics.Color.lightGray).wrap().width(420f).padBottom(8f).row();

        dialog.cont.pane(list -> {
            for(RoutedPad pad : pads){
                var item = pad.item();
                if(item == null) list.image(Icon.none).size(32f).padRight(8f);
                else list.image(item.uiIcon).size(32f).padRight(8f);
                list.label(() -> Math.round(pad.rate() * 60f) + "[lightgray]/min[]").left().width(80f);
                list.label(pad::destinationText).left().width(220f).wrap();
                list.button(Icon.upOpen, Styles.cleari, () -> pad.chooseDestination(RoutesUI::rebuild)).size(44f);
                list.button(Icon.cancel, Styles.cleari, () -> {
                    pad.setDestination(null);
                    rebuild();
                }).size(44f).disabled(b -> pad.destinationId() == -1).row();
            }
        }).growX();
    }
}
