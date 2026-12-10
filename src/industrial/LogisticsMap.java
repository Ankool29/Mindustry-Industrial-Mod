package industrial;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.input.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import industrial.LogisticsNetwork.*;
import mindustry.content.*;
import mindustry.core.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import static mindustry.Vars.*;

/**
 * J4.2: full-screen map of the transfers between sectors. Drag to move, pinch to zoom, tap a sector to isolate it,
 * tap an item to follow it. Opened from the planet screen and from the launch pads.
 */
public final class LogisticsMap{
    private LogisticsMap(){}

    static final String buttonName = "industrial-logistics";
    static final Color idleColor = Color.valueOf("7d7f8c");

    static BaseDialog dialog;
    static LogisticsNetwork net = new LogisticsNetwork();
    static @Nullable Sector selected;
    static @Nullable Item filter;
    static MapView view;
    static Table items, info;
    static String signature = "";

    public static void init(){
        if(headless) return;
        Core.app.addListener(new arc.ApplicationListener(){
            @Override
            public void update(){
                attach();
            }
        });
    }

    /** The planet screen rebuilds its buttons at will: put ours back when it is missing. */
    static void attach(){
        if(ui == null || ui.planet == null || !ui.planet.isShown()) return;
        Table buttons = ui.planet.buttons;
        boolean wanted = ui.planet.state.planet == IndustrialMod.planet && ui.planet.mode == PlanetDialog.Mode.look;
        Element old = buttons.find(buttonName);
        if(old != null){
            old.visible = wanted;
            return;
        }
        if(!wanted || buttons.getChildren().isEmpty()) return;
        if(Core.graphics.isPortrait()) buttons.row();
        buttons.button("@industrial.map.title", Icon.map, LogisticsMap::show).height(54f).minWidth(200f)
            .colspan(Core.graphics.isPortrait() ? 2 : 1).fillX().pad(2f).bottom().name(buttonName);
    }

    public static void show(){
        if(dialog == null){
            dialog = new BaseDialog("@industrial.map.title"){{
                onResize(LogisticsMap::rebuild);
            }};
            dialog.addCloseButton();
            Interval timer = new Interval();
            dialog.update(() -> {
                if(timer.get(90f)) refresh();
            });
        }
        selected = null;
        filter = null;
        net = LogisticsNetwork.build(IndustrialMod.planet);
        rebuild();
        dialog.show();
    }

    static void rebuild(){
        boolean portrait = Core.graphics.isPortrait();
        view = new MapView();
        items = new Table();
        info = new Table();
        info.top().left();
        signature = "";

        Table cont = dialog.cont;
        cont.clear();
        cont.margin(0f);
        ScrollPane itemPane = new ScrollPane(items, Styles.smallPane);
        itemPane.setScrollingDisabledY(true);
        cont.add(itemPane).growX().height(52f).colspan(2).row();
        cont.add(view).grow();
        if(portrait) cont.row();
        ScrollPane infoPane = new ScrollPane(info, Styles.smallPane);
        infoPane.setScrollingDisabledX(true);
        Cell<?> cell = cont.table(Styles.black6, t -> t.add(infoPane).grow().pad(8f));
        if(portrait) cell.growX().height(250f);
        else cell.width(340f).growY();
        fillPanels();
    }

    static void refresh(){
        net = LogisticsNetwork.build(IndustrialMod.planet);
        fillPanels();
    }

    static void select(@Nullable Sector sector){
        selected = sector;
        fillPanels();
    }

    static @Nullable Node selectedNode(){
        return net.node(selected);
    }

    /** Rebuilds the item row and the panel only when their content changes, so that scrolling is not interrupted. */
    static void fillPanels(){
        StringBuilder sig = new StringBuilder().append(selected == null ? -1 : selected.id).append(filter).append(net.nodes.size);
        for(Link l : net.links) sig.append(l.from.sector.id).append('>').append(l.to.sector.id).append(l.item.name).append(perMinute(l.rate)).append(l.noLanding);
        for(Node n : net.nodes) sig.append(n.waitingPads).append(n.sector.name());
        if(signature.equals(sig.toString())) return;
        signature = sig.toString();
        fillItems();
        fillInfo();
    }

    static void fillItems(){
        items.clear();
        items.left();
        Seq<Item> moving = new Seq<>();
        for(Link l : net.links) moving.addUnique(l.item);
        moving.sort(i -> i.id);
        if(filter != null && !moving.contains(filter)) filter = null;
        for(Item item : moving){
            items.button(new arc.scene.style.TextureRegionDrawable(item.uiIcon), Styles.clearNoneTogglei, 32f, () -> {
                filter = filter == item ? null : item;
                fillPanels();
            }).size(48f).checked(b -> filter == item);
        }
    }

    static void fillInfo(){
        info.clear();
        info.top().left();
        info.defaults().left();
        Node node = selectedNode();
        if(node == null){
            info.add(Core.bundle.format("industrial.map.summary", net.nodes.size, net.links.count(l -> l.rate > 0f))).color(Color.lightGray).wrap().growX().row();
            Seq<Node> alerts = net.nodes.select(n -> n.waitingPads > 0);
            Seq<Node> lost = net.nodes.select(n -> net.links.contains(l -> l.noLanding && l.to == n));
            if(alerts.isEmpty() && lost.isEmpty()){
                info.add(net.links.isEmpty() ? "@industrial.map.empty" : "@industrial.map.ok").wrap().growX().padTop(6f).row();
            }
            for(Node n : alerts) waitingRow(n);
            for(Node n : lost) lostRow(n);
            return;
        }

        info.table(t -> {
            t.add("[accent]" + node.sector.name()).left().growX().wrap();
            t.button(Icon.planet, Styles.cleari, () -> openOnPlanet(node.sector)).size(44f);
            t.button(Icon.cancel, Styles.cleari, () -> select(null)).size(44f);
        }).growX().row();
        if(node.waitingPads > 0) waitingRow(node);
        section("@industrial.map.in", net.links.select(l -> l.to == node), l -> l.from);
        section("@industrial.map.out", net.links.select(l -> l.from == node), l -> l.to);

        ItemSeq stock = node.sector.items();
        info.add("@industrial.map.stock").color(Color.lightGray).padTop(6f).row();
        info.table(t -> {
            t.left();
            int[] i = {0};
            for(Item item : content.items()){
                if(stock.get(item) <= 0) continue;
                t.image(item.uiIcon).size(24f).padRight(3f);
                t.add(UI.formatAmount(stock.get(item))).left().padRight(10f);
                if(++i[0] % 4 == 0) t.row();
            }
            if(i[0] == 0) t.add("@none");
        }).row();
    }

    static void section(String title, Seq<Link> links, arc.func.Func<Link, Node> other){
        info.add(title).color(Color.lightGray).padTop(6f).row();
        if(links.isEmpty()) info.add("@none").row();
        links.sort(l -> -l.rate);
        for(Link l : links) linkRow(l, other.get(l));
    }

    /** One transfer; tapping it goes to the other sector. */
    static void linkRow(Link link, Node other){
        info.button(t -> {
            t.left();
            t.image(link.item.uiIcon).size(28f).padRight(6f);
            t.add(link.rate > 0f ? perMinute(link.rate) + "[lightgray]/min[]" : "[lightgray]" + Core.bundle.get("industrial.map.idle")).left().width(90f);
            t.add(other.sector.name()).left().growX().wrap();
            if(link.noLanding) t.add("[scarlet]" + Core.bundle.get("industrial.map.nolanding")).left().width(130f).wrap();
        }, Styles.cleart, () -> {
            select(other.sector);
            view.center(other.sector);
        }).growX().minHeight(44f).row();
    }

    static void waitingRow(Node node){
        info.button(t -> {
            t.left();
            t.image(Icon.warning).color(Pal.remove).size(28f).padRight(6f);
            t.add("[scarlet]" + Core.bundle.format("industrial.map.waiting", node.waitingPads, node.sector.name())).left().growX().wrap();
        }, Styles.cleart, () -> {
            select(node.sector);
            view.center(node.sector);
        }).growX().minHeight(44f).row();
    }

    /** Items sent to a sector that has no landing pad for them. */
    static void lostRow(Node node){
        Seq<Item> missing = new Seq<>();
        for(Link l : net.links) if(l.noLanding && l.to == node) missing.addUnique(l.item);
        info.button(t -> {
            t.left();
            t.image(Icon.warning).color(Pal.remove).size(28f).padRight(6f);
            t.table(text -> {
                text.left();
                text.add("[scarlet]" + node.sector.name() + " : " + Core.bundle.get("industrial.map.nolanding")).left().growX().wrap().row();
                text.table(icons -> {
                    icons.left();
                    for(int i = 0; i < Math.min(missing.size, 10); i++) icons.image(missing.get(i).uiIcon).size(24f).padRight(4f);
                }).left();
            }).growX();
        }, Styles.cleart, () -> {
            select(node.sector);
            view.center(node.sector);
        }).growX().minHeight(44f).row();
    }

    static void openOnPlanet(Sector sector){
        dialog.hide();
        RoutesUI.hide();
        if(!ui.planet.isShown()) ui.planet.show();
        ui.planet.viewPlanet(sector.planet, false);
        ui.planet.lookAt(sector);
        ui.planet.selectSector(sector);
    }

    static int perMinute(float rate){
        return Math.max(Math.round(rate * 60f), rate > 0f ? 1 : 0);
    }

    /** All the items going one way between two sectors, drawn as one line. */
    static class Bundle{
        Node from, to;
        final Seq<Link> links = new Seq<>();
    }

    static class MapView extends Element{
        float panX, panY, zoom = -1f;
        private final Vec2 a = new Vec2(), b = new Vec2(), c = new Vec2(), p = new Vec2();
        private boolean pinching;
        private float startZoom, anchorX, anchorY;

        MapView(){
            touchable = Touchable.enabled;
            addListener(new ElementGestureListener(){
                @Override
                public void pan(InputEvent event, float x, float y, float deltaX, float deltaY){
                    panX += deltaX / zoom;
                    panY += deltaY / zoom;
                }

                @Override
                public void pinch(InputEvent event, Vec2 start1, Vec2 start2, Vec2 now1, Vec2 now2){
                    if(!pinching){
                        pinching = true;
                        startZoom = zoom;
                        anchorX = unitX((start1.x + start2.x) / 2f);
                        anchorY = unitY((start1.y + start2.y) / 2f);
                    }
                    zoom = limit(startZoom * now1.dst(now2) / Math.max(start1.dst(start2), 1f));
                    panX = ((now1.x + now2.x) / 2f - width / 2f) / zoom - anchorX;
                    panY = ((now1.y + now2.y) / 2f - height / 2f) / zoom - anchorY;
                }

                @Override
                public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button){
                    pinching = false;
                }

                @Override
                public void tap(InputEvent event, float x, float y, int count, KeyCode button){
                    Node best = null;
                    float bestDst = Scl.scl(44f);
                    for(Node n : net.nodes){
                        float dst = Mathf.dst(localX(n), localY(n), x, y);
                        if(dst < bestDst){
                            bestDst = dst;
                            best = n;
                        }
                    }
                    select(best == null ? null : best.sector);
                }
            });
            addListener(new InputListener(){
                @Override
                public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY){
                    zoom = limit(zoom * (amountY > 0f ? 0.85f : 1.18f));
                    return true;
                }
            });
        }

        float limit(float value){
            return Mathf.clamp(value, Scl.scl(0.12f), Scl.scl(2f));
        }

        float localX(Node n){
            return (n.x + panX) * zoom + width / 2f;
        }

        float localY(Node n){
            return (n.y + panY) * zoom + height / 2f;
        }

        float unitX(float local){
            return (local - width / 2f) / zoom - panX;
        }

        float unitY(float local){
            return (local - height / 2f) / zoom - panY;
        }

        void center(Sector sector){
            Node n = net.node(sector);
            if(n == null) return;
            panX = -n.x;
            panY = -n.y;
            zoom = Math.max(zoom, Scl.scl(0.6f));
        }

        /** Shows the whole network. */
        void fit(){
            if(net.nodes.isEmpty()){
                zoom = Scl.scl(1f);
                return;
            }
            float minX = net.nodes.min(n -> n.x).x, maxX = net.nodes.max(n -> n.x).x, minY = net.nodes.min(n -> n.y).y, maxY = net.nodes.max(n -> n.y).y;
            panX = -(minX + maxX) / 2f;
            panY = -(minY + maxY) / 2f;
            float margin = Scl.scl(70f);
            zoom = Mathf.clamp(Math.min((width - margin * 2f) / Math.max(maxX - minX, 1f), (height - margin * 2f) / Math.max(maxY - minY, 1f)), Scl.scl(0.12f), Scl.scl(1.2f));
        }

        boolean shown(Link l){
            Node node = selectedNode();
            return (filter == null || l.item == filter) && (node == null || l.touches(node));
        }

        @Override
        public void draw(){
            if(width <= 1f || height <= 1f) return;
            if(zoom < 0f) fit();
            Draw.color(0f, 0f, 0f, 0.45f * parentAlpha);
            Fill.crect(x, y, width, height);
            Draw.flush();
            if(!clipBegin(x, y, width, height)) return;

            boolean focused = selectedNode() != null || filter != null;
            ObjectMap<Long, Bundle> bundles = new ObjectMap<>();
            ObjectSet<Node> lit = new ObjectSet<>();
            if(selectedNode() != null) lit.add(selectedNode());
            for(Link l : net.links){
                if(!shown(l)){
                    line(l.from, l.to);
                    Draw.color(idleColor, 0.14f * parentAlpha);
                    Lines.stroke(Scl.scl(1.5f));
                    curve();
                    continue;
                }
                lit.add(l.from);
                lit.add(l.to);
                Bundle bundle = bundles.get(Pack.longInt(l.from.sector.id, l.to.sector.id), Bundle::new);
                bundle.from = l.from;
                bundle.to = l.to;
                bundle.links.add(l);
            }
            for(Bundle bundle : bundles.values()) drawBundle(bundle);
            for(Bundle bundle : bundles.values()) drawLabel(bundle, focused);
            for(Node n : net.nodes) drawNode(n, !focused || lit.contains(n));

            Draw.reset();
            Draw.flush();
            clipEnd();
        }

        /** Both directions bend to their own side, so they never overlap. */
        void line(Node from, Node to){
            a.set(x + localX(from), y + localY(from));
            b.set(x + localX(to), y + localY(to));
            float dx = b.x - a.x, dy = b.y - a.y;
            c.set((a.x + b.x) / 2f - dy * 0.16f, (a.y + b.y) / 2f + dx * 0.16f);
        }

        Vec2 at(float t){
            float u = 1f - t;
            return p.set(u * u * a.x + 2f * u * t * c.x + t * t * b.x, u * u * a.y + 2f * u * t * c.y + t * t * b.y);
        }

        void curve(){
            float px = a.x, py = a.y;
            for(int i = 1; i <= 14; i++){
                at(i / 14f);
                Lines.line(px, py, p.x, p.y, false);
                px = p.x;
                py = p.y;
            }
        }

        void drawBundle(Bundle bundle){
            line(bundle.from, bundle.to);
            float length = a.dst(b), rate = bundle.links.sumf(l -> l.rate);
            boolean lost = bundle.links.contains(l -> l.noLanding);
            Color color = lost ? Pal.remove : rate <= 0f ? idleColor : Pal.accent;

            Draw.color(color, (rate > 0f ? 0.75f : 0.5f) * parentAlpha);
            Lines.stroke(Scl.scl(1.5f + Math.min(Mathf.sqrt(rate), 4f)));
            curve();

            //moving dots give the direction
            if(rate > 0f && length > Scl.scl(40f)){
                int dots = Mathf.clamp((int)(length / Scl.scl(70f)), 1, 8);
                Draw.color(Color.white, parentAlpha);
                for(int i = 0; i < dots; i++){
                    at((Time.globalTime / 240f + i / (float)dots) % 1f);
                    Fill.circle(p.x, p.y, Scl.scl(3f));
                }
            }
            if(length > Scl.scl(60f)){
                at(0.74f);
                float tx = p.x, ty = p.y;
                at(0.78f);
                float angle = Mathf.angle(p.x - tx, p.y - ty);
                Draw.color(color, parentAlpha);
                Fill.poly(p.x, p.y, 3, Scl.scl(9f), angle);
            }
        }

        void drawLabel(Bundle bundle, boolean focused){
            line(bundle.from, bundle.to);
            if(a.dst(b) < Scl.scl(focused ? 60f : 90f)) return;
            float size = Scl.scl(22f), rate = bundle.links.sumf(l -> l.rate);
            int count = Math.min(bundle.links.size, 3);
            //around a selected sector, labels spread out on the far side
            at(bundle.from.sector == selected ? 0.66f : bundle.to.sector == selected ? 0.34f : 0.5f);
            float mx = p.x, my = p.y;
            Draw.color(0f, 0f, 0f, 0.65f * parentAlpha);
            Fill.rect(mx, my, size * count + Scl.scl(6f), size + Scl.scl(6f));
            Draw.color(Color.white, parentAlpha);
            for(int i = 0; i < count; i++){
                Draw.rect(bundle.links.get(i).item.uiIcon, mx + (i - (count - 1) / 2f) * size, my, size * 0.9f, size * 0.9f);
            }
            if(bundle.links.size > count) text("+" + (bundle.links.size - count), mx + size * (count / 2f + 0.6f), my + Scl.scl(6f), Color.lightGray, 0.8f);
            if(focused && rate > 0f) text(perMinute(rate) + "/min", mx, my - size * 0.75f, Color.white, 0.8f);
        }

        void drawNode(Node n, boolean bright){
            float nx = x + localX(n), ny = y + localY(n), r = Scl.scl(20f), alpha = (bright ? 1f : 0.3f) * parentAlpha;
            Color ring = n.alert ? Pal.remove : n.sector.isBeingPlayed() ? Pal.accent : Color.lightGray;
            if(n.sector == selected){
                Draw.color(Pal.accent, 0.3f * alpha);
                Fill.circle(nx, ny, r * 1.5f);
            }
            Draw.color(ring, alpha);
            Fill.circle(nx, ny, r);
            Draw.color(Pal.darkestGray, alpha);
            Fill.circle(nx, ny, r - Scl.scl(3f));
            Draw.color(Color.white, alpha);
            Draw.rect(resource(n.sector).uiIcon, nx, ny, r * 1.15f, r * 1.15f);
            //from afar, names would cover each other
            if(zoom > Scl.scl(0.45f) || n.sector == selected || (bright && (selected != null || filter != null))){
                text(n.sector.name(), nx, ny - r - Scl.scl(4f), n.sector.isBeingPlayed() ? Pal.accent : Color.white, 0.85f * (bright ? 1f : 0.9f), alpha);
            }
        }

        void text(String text, float tx, float ty, Color color, float scale){
            text(text, tx, ty, color, scale, parentAlpha);
        }

        void text(String text, float tx, float ty, Color color, float scale, float alpha){
            Fonts.outline.draw(text, tx, ty, Tmp.c1.set(color).a(alpha), scale, false, Align.center);
        }
    }

    /** Main resource of the sector's region, used as its symbol. */
    static Item resource(Sector sector){
        var ores = SectorRegions.of(sector).ores;
        return ores.isEmpty() ? Items.sporePod : ores.first().itemDrop;
    }
}
