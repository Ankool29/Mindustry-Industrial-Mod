package industrial;

import arc.*;
import arc.math.*;
import arc.math.geom.*;
import arc.struct.*;
import arc.util.*;
import mindustry.type.*;

import static mindustry.Vars.*;

/**
 * J4.2: snapshot of every transfer between sectors, for {@link LogisticsMap}. Nothing is simulated: rates are the native
 * export statistics split by {@link ExportRoutes}; pad choices and landing pads are read from the stored settings.
 */
public final class LogisticsNetwork{
    public final Seq<Node> nodes = new Seq<>();
    public final Seq<Link> links = new Seq<>();
    private final IntMap<Node> byId = new IntMap<>();

    public static class Node{
        public final Sector sector;
        /** Position on the map, in units. */
        public float x, y;
        /** Pads of this sector that have an item but nowhere to send it. */
        public int waitingPads;
        public boolean alert;

        Node(Sector sector){
            this.sector = sector;
        }
    }

    /** One item going from a sector to another. */
    public static class Link{
        public final Node from, to;
        public final Item item;
        /** Items/second; 0 when a pad is set up but sends nothing. */
        public float rate;
        /** Known to have no landing pad for this item at the other end. */
        public boolean noLanding;

        Link(Node from, Node to, Item item){
            this.from = from;
            this.to = to;
            this.item = item;
        }

        public boolean touches(Node node){
            return from == node || to == node;
        }
    }

    public @Nullable Node node(Sector sector){
        return sector == null ? null : byId.get(sector.id);
    }

    public @Nullable Link link(Sector from, Sector to, Item item){
        return links.find(l -> l.from.sector == from && l.to.sector == to && l.item == item);
    }

    public static LogisticsNetwork build(Planet planet){
        LogisticsNetwork net = new LogisticsNetwork();
        for(Sector s : planet.sectors){
            if(!s.hasBase()) continue;
            Node node = new Node(s);
            net.nodes.add(node);
            net.byId.put(s.id, node);
        }

        //what really moves
        for(Node from : net.nodes){
            from.sector.info.export.each((item, stat) -> {
                if(stat.mean < 0.001f) return;
                for(Node to : net.nodes){
                    if(to == from) continue;
                    float rate = stat.mean * ExportRoutes.share(from.sector, item, to.sector);
                    if(rate > 0.001f) net.add(from, to, item).rate = rate;
                }
            });
        }

        //what is set up, even when nothing moves
        for(String key : Seq.with(Core.settings.keys())){
            if(!key.startsWith(RoutedPad.prefix)) continue;
            String[] ids = key.substring(RoutedPad.prefix.length()).split("-", 2);
            Node from = net.byId.get(Strings.parseInt(ids[0], -1));
            String[] parts = Core.settings.getString(key, "").split("\\|", -1);
            if(from == null || parts.length < 3) continue;
            Item item = content.item(parts[1].isEmpty() ? parts[2] : parts[1]);
            if(item == null) continue;
            int id = Strings.parseInt(parts[0], -1);
            Node to = id >= 0 ? net.byId.get(id) : net.node(ExportRoutes.defaultDestination(from.sector));
            if(to == null || to == from) from.waitingPads++;
            else net.add(from, to, item);
        }

        for(Link link : net.links){
            link.noLanding = !ExportRoutes.mayLand(link.to.sector, link.item);
            if(link.noLanding) link.to.alert = true;
        }
        for(Node node : net.nodes) node.alert |= node.waitingPads > 0;
        net.layout();
        return net;
    }

    private Link add(Node from, Node to, Item item){
        Link link = links.find(l -> l.from == from && l.to == to && l.item == item);
        if(link == null) links.add(link = new Link(from, to, item));
        return link;
    }

    static final float spacing = 170f;

    /** Flattens the planet around the network, then pushes apart the sectors that are too close. Deterministic. */
    private void layout(){
        if(nodes.isEmpty()) return;
        Vec3 center = new Vec3();
        for(Node n : nodes) center.add(n.sector.tile.v);
        if(center.len() < 0.01f) center.set(nodes.first().sector.tile.v);
        center.nor();
        Vec3 right = new Vec3(0f, 1f, 0f).crs(center);
        if(right.len() < 0.01f) right.set(1f, 0f, 0f);
        right.nor();
        Vec3 up = new Vec3(center).crs(right).nor();
        for(Node n : nodes){
            Vec3 v = new Vec3(n.sector.tile.v).nor();
            float angle = (float)Math.acos(Mathf.clamp(v.dot(center), -1f, 1f));
            float dx = v.dot(right), dy = v.dot(up), len = Math.max(Mathf.len(dx, dy), 0.0001f);
            //far sectors are brought closer, so that a spread network stays readable
            float dist = Mathf.pow(angle, 0.8f) * 700f;
            n.x = dx / len * dist;
            n.y = dy / len * dist;
        }
        for(int pass = 0; pass < 120; pass++){
            boolean moved = false;
            for(int i = 0; i < nodes.size; i++){
                for(int j = i + 1; j < nodes.size; j++){
                    Node a = nodes.get(i), b = nodes.get(j);
                    float dx = b.x - a.x, dy = b.y - a.y, dst = Mathf.len(dx, dy);
                    if(dst >= spacing) continue;
                    if(dst < 0.01f){
                        dx = Mathf.cosDeg(j * 137f);
                        dy = Mathf.sinDeg(j * 137f);
                        dst = 1f;
                    }
                    float push = (spacing - Math.min(dst, spacing)) / 2f + 0.5f;
                    a.x -= dx / dst * push;
                    a.y -= dy / dst * push;
                    b.x += dx / dst * push;
                    b.y += dy / dst * push;
                    moved = true;
                }
            }
            if(!moved) break;
        }
    }
}
