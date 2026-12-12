package industrial;

import arc.*;
import arc.graphics.g2d.*;
import arc.scene.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.world.blocks.*;
import mindustry.world.blocks.campaign.*;

import static mindustry.Vars.*;

/**
 * A launch pad with its own item and its own destination, on the industrial planet only: elsewhere it is the native pad.
 * The save format is the native one; the choice is stored under {@code industrial-pad-<sector>-<position>}.
 */
public class RoutedPad extends LaunchPad.LaunchPadBuild{
    public static final String prefix = "industrial-pad-";

    private final LaunchPad pad;
    private boolean loaded;
    /** Sector id, or -1 for the sector's default destination. */
    private int destination = -1;
    /** Only item accepted, or null for the first one that comes. */
    private @Nullable Item filter;
    /** What this pad really sends, in items/second, measured between two launches. */
    private @Nullable Item sentItem;
    private float rate;
    private float sinceLaunch;
    private boolean launchedSinceLoad;

    public RoutedPad(LaunchPad pad){
        pad.super();
        this.pad = pad;
    }

    private String key(){
        return prefix + state.rules.sector.id + "-" + tile.pos();
    }

    private void load(){
        if(loaded) return;
        loaded = true;
        String[] parts = Core.settings.getString(key(), "").split("\\|", -1);
        if(parts.length < 4) return;
        destination = Strings.parseInt(parts[0], -1);
        filter = content.item(parts[1]);
        sentItem = content.item(parts[2]);
        rate = Strings.parseFloat(parts[3], 0f);
    }

    private void store(){
        Core.settings.put(key(), destination + "|" + (filter == null ? "" : filter.name) + "|" + (sentItem == null ? "" : sentItem.name) + "|" + rate);
        ExportRoutes.updateShares();
    }

    public @Nullable Item filter(){
        load();
        return filter;
    }

    /** @return the chosen item, or the one being loaded or sent. */
    public @Nullable Item item(){
        load();
        return filter != null ? filter : items.total() > 0 ? items.first() : sentItem;
    }

    /** @return the chosen sector id, or -1 for the default destination. */
    public int destinationId(){
        load();
        return destination;
    }

    /** @return the sector this pad sends to; null when there is none to receive anything. */
    public @Nullable Sector destination(){
        load();
        Sector from = state.rules.sector;
        Sector to = destination >= 0 && destination < from.planet.sectors.size ? from.planet.sectors.get(destination) : ExportRoutes.defaultDestination(from);
        return to == null || to == from || !to.hasBase() ? null : to;
    }

    public @Nullable Item sentItem(){
        load();
        return sentItem;
    }

    /** Items/second really sent; fades when the pad stops launching. */
    public float rate(){
        load();
        return Math.min(rate, itemRate(pad.itemCapacity, sinceLaunch));
    }

    private static float itemRate(int amount, float ticks){
        return amount / Math.max(ticks / 60f, 0.1f);
    }

    /** @param to the receiving sector; null or the current one goes back to the default destination. */
    public void setDestination(@Nullable Sector to){
        load();
        Sector from = state.rules.sector;
        destination = to == null || to == from || to.planet != from.planet ? -1 : to.id;
        //the route per item of the previous version must not come back
        if(destination == -1 && item() != null) ExportRoutes.set(from, item(), null);
        store();
    }

    public void setFilter(@Nullable Item item){
        load();
        if(filter == item) return;
        filter = item;
        if(item != null && items.total() > 0 && items.first() != item){
            //another item would block the pad forever: give it back to the core
            var core = team.core();
            if(core != null) items.each((other, amount) -> core.items.add(other, Math.min(amount, Math.max(core.storageCapacity - core.items.get(other), 0))));
            items.clear();
        }
        if(item != null && sentItem != item) rate = 0f;
        store();
    }

    @Override
    public boolean acceptItem(Building source, Item item){
        return super.acceptItem(source, item) && (!ExportRoutes.active() || filter() == null || filter == item);
    }

    /**
     * Natively a pad waiting for a full load has no efficiency, and when the sector is saved with every pad in that state,
     * the game clears all its exports: the receivers get nothing until the player comes back. A powered pad counts as active.
     */
    @Override
    public boolean shouldConsume(){
        return ExportRoutes.active() && team == state.rules.defaultTeam ? enabled : super.shouldConsume();
    }

    @Override
    public void updateTile(){
        if(!ExportRoutes.active() || team != state.rules.defaultTeam){
            super.updateTile();
            return;
        }
        load();
        Sector from = state.rules.sector;
        sinceLaunch += Time.delta;

        //routes per item of the previous version become the choice of the pads that send this item
        if(destination == -1 && items.total() > 0 && ExportRoutes.routed(from, items.first())){
            setDestination(ExportRoutes.destination(from, items.first()));
        }

        Sector to = destination();
        if(to == null){
            //natively the cargo would be lost: wait for a destination
            launchCounter = Math.min(launchCounter + edelta(), pad.launchTime);
            return;
        }
        ExportRoutes.ensureExportsCounted(from, to);

        Item item = items.first();
        int amount = items.total();
        super.updateTile();
        if(amount > 0 && items.total() == 0) launched(item, amount);
    }

    private void launched(Item item, int amount){
        //the first interval after loading a save is cut short: keep the stored rate
        if(launchedSinceLoad || rate <= 0f || item != sentItem){
            rate = itemRate(amount, Math.max(sinceLaunch, pad.launchTime));
        }
        sentItem = item;
        launchedSinceLoad = true;
        sinceLaunch = 0f;
        store();
    }

    @Override
    public void onRemoved(){
        super.onRemoved();
        if(ExportRoutes.active() && tile != null) Core.settings.remove(key());
    }

    @Override
    public void drawSelect(){
        super.drawSelect();
        if(ExportRoutes.active() && filter() != null) drawItemSelection(filter);
    }

    @Override
    public void display(Table table){
        super.display(table);
        if(!ExportRoutes.active() || team != player.team()) return;
        replaceLastLabel(table, () -> Core.bundle.format("launch.destination", destinationText()));
    }

    /** The native panel ends with a label that only knows the sector's default destination. */
    static void replaceLastLabel(Table table, arc.func.Prov<CharSequence> text){
        Element last = table.getChildren().isEmpty() ? null : table.getChildren().peek();
        if(last instanceof Label label) label.setText(text);
    }

    public String destinationText(){
        Sector to = destination();
        return (to == null ? Core.bundle.get("sectors.nonelaunch") : "[accent]" + to.name() + "[]")
            + (destination == -1 && to != null ? " [lightgray]" + Core.bundle.get("industrial.pads.default") + "[]" : "");
    }

    /** Opens the planet to choose the destination of this pad. */
    public void chooseDestination(Runnable done){
        ui.planet.showSelect(state.rules.sector, other -> {
            if(isValid()) setDestination(other);
            done.run();
        });
    }

    @Override
    public void buildConfiguration(Table table){
        if(!ExportRoutes.active()){
            super.buildConfiguration(table);
            return;
        }
        table.table(Styles.black6, t -> {
            t.defaults().height(44f);
            t.button(Icon.upOpen, Styles.cleari, () -> {
                chooseDestination(() -> {});
                deselect();
            }).size(44f).name("industrial-pad-destination");
            t.label(this::destinationText).width(170f).wrap().left().padLeft(4f);
            t.button(Icon.list, Styles.cleari, () -> {
                deselect();
                RoutesUI.show();
            }).size(44f);
        }).growX().row();
        ItemSelection.buildTable(pad, table, content.items(), this::filter, this::setFilter, 4, 6);
    }

    /** Landing pad whose panel lists the real sources of its item. */
    public static class Landing extends LandingPad.LandingPadBuild{
        public Landing(LandingPad pad){
            pad.super();
        }

        @Override
        public void display(Table table){
            super.display(table);
            if(!ExportRoutes.active() || team != player.team()) return;
            replaceLastLabel(table, () -> config == null || !ExportRoutes.active() ? "" : ExportRoutes.sourcesText(state.rules.sector, config));
        }
    }
}
