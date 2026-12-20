package multiblock;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import arc.graphics.g2d.TextureRegion;
import arc.math.geom.Geometry;
import arc.math.geom.Rect;
import arc.util.Log;
import arc.struct.Seq;
import mindustry.content.Blocks;
import mindustry.entities.Units;
import mindustry.entities.units.BuildPlan;
import mindustry.game.EventType.TileChangeEvent;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.ConstructBlock.ConstructBuild;
import mindustry.world.blocks.defense.turrets.BaseTurret.BaseTurretBuild;
import mindustry.world.meta.Stat;

import static mindustry.Vars.*;

/**
 * All shared logic for buildings of any shape.
 * The game only understands square blocks, so such a block has size 1 and this class links the
 * remaining tiles of its footprint to the same building.
 */
public class Rects{
    public static final int maxSide = 16;
    /** Rotation used while the game asks placement questions about a building that does not exist yet. */
    public static int placing = 0;

    //region geometry

    public static RectBlock rect(Block b){
        return (RectBlock)b;
    }

    public static Shape shape(Block b){
        return rect(b).layout();
    }

    /** Width of the bounding box. */
    public static int w(Block b, int rotation){
        return shape(b).w[rotation & 3];
    }

    public static int h(Block b, int rotation){
        return shape(b).h[rotation & 3];
    }

    /** Number of tiles covered. */
    public static int area(Block b){
        return shape(b).count;
    }

    /** Whether cell (dx, dy) of the bounding box belongs to the block. */
    public static boolean filled(Block b, int rotation, int dx, int dy){
        Shape s = shape(b);
        int r = rotation & 3;
        return dx >= 0 && dy >= 0 && dx < s.w[r] && dy < s.h[r] && s.filled[r][dx][dy];
    }

    /** Lowest x of the footprint. */
    public static int ox(Block b, int x, int rotation){
        return x - shape(b).ax[rotation & 3];
    }

    public static int oy(Block b, int y, int rotation){
        return y - shape(b).ay[rotation & 3];
    }

    /** World x of the middle of the footprint. */
    public static float cx(Block b, int x, int rotation){
        return (ox(b, x, rotation) + (w(b, rotation) - 1) / 2f) * tilesize;
    }

    public static float cy(Block b, int y, int rotation){
        return (oy(b, y, rotation) + (h(b, rotation) - 1) / 2f) * tilesize;
    }

    /** The existing tiles of a footprint anchored at (x, y). */
    public static Seq<Tile> tiles(Block b, int x, int y, int rotation){
        Seq<Tile> out = new Seq<>();
        int ox = ox(b, x, rotation), oy = oy(b, y, rotation);
        for(int dx = 0; dx < w(b, rotation); dx++){
            for(int dy = 0; dy < h(b, rotation); dy++){
                if(!filled(b, rotation, dx, dy)) continue;
                Tile t = world.tile(ox + dx, oy + dy);
                if(t != null) out.add(t);
            }
        }
        return out;
    }

    public static Seq<Tile> tiles(Building b){
        return tiles(b.block, b.tile.x, b.tile.y, b.rotation);
    }

    /** Rotation of the building anchored at (x, y), or the rotation currently being placed. */
    public static int rotationAt(Block b, int x, int y){
        Building build = world.build(x, y);
        return build != null && build.block == b && build.tileX() == x && build.tileY() == y ? build.rotation : placing;
    }

    //endregion
    //region footprint

    /** The rectangular block whose footprint a building holds (also while it is being built or removed). */
    public static Block footprint(Building b){
        if(b.block instanceof RectBlock) return b.block;
        if(b instanceof ConstructBuild && ((ConstructBuild)b).current instanceof RectBlock) return ((ConstructBuild)b).current;
        return null;
    }

    private static void changed(Tile t){
        Events.fire(new TileChangeEvent().set(t));
    }

    private static boolean holds(Building b, Block shape, int rotation){
        for(Tile t : tiles(shape, b.tile.x, b.tile.y, rotation)){
            if(t.build != b) return false;
        }
        return true;
    }

    /** Links every tile of the footprint to the building. Safe to call repeatedly. */
    public static void claim(Building b){
        Block shape = footprint(b);
        if(shape == null || b.tile == null || b.tile.build != b) return;

        //rotating a finished building in place is only allowed if the turned footprint is free
        boolean linked = false;
        for(Tile t : tiles(shape, b.tile.x, b.tile.y, b.rotation)){
            if(t != b.tile && t.build == b) linked = true;
        }

        int reach = Math.max(rect(shape).rectWidth(), rect(shape).rectHeight());
        if(linked && !holds(b, shape, b.rotation)){
            for(Tile t : tiles(shape, b.tile.x, b.tile.y, b.rotation)){
                if(t.build != b && (t.build != null || t.block() != Blocks.air)){
                    for(int r = 0; r < 4; r++){
                        if(holds(b, shape, r)){
                            b.rotation = r;
                            break;
                        }
                    }
                    break;
                }
            }
        }

        //free tiles that no longer belong to the footprint
        Seq<Tile> wanted = tiles(shape, b.tile.x, b.tile.y, b.rotation);
        for(int x = b.tile.x - reach; x <= b.tile.x + reach; x++){
            for(int y = b.tile.y - reach; y <= b.tile.y + reach; y++){
                Tile t = world.tile(x, y);
                if(t != null && t != b.tile && t.build == b && !wanted.contains(t, true)){
                    t.build = null;
                    t.updateBlockReference(Blocks.air);
                    changed(t);
                }
            }
        }

        for(Tile t : wanted){
            if(t == b.tile || t.build == b) continue;
            if(t.build != null || t.block() != Blocks.air) t.setBlock(Blocks.air);
            t.build = b;
            t.updateBlockReference(b.block);
            changed(t);
        }

        if(b.block instanceof RectBlock){
            position(b);
        }
    }

    /**
     * Where the building's drawings and effects sit: the middle of the bounding box. A turret's head and shots
     * move onto the anchor tile if the middle is not covered.
     */
    public static void position(Building b){
        if(b instanceof BaseTurretBuild){
            b.set(spotX(b), spotY(b));
        }else{
            b.set(cx(b.block, b.tile.x, b.rotation), cy(b.block, b.tile.y, b.rotation));
        }
    }

    /** A point near the middle that is always on the block, for moving parts such as rotors. */
    public static float spotX(Building b){
        return shape(b.block).middle[b.rotation & 3] ? cx(b.block, b.tile.x, b.rotation) : b.tile.x * tilesize;
    }

    public static float spotY(Building b){
        return shape(b.block).middle[b.rotation & 3] ? cy(b.block, b.tile.y, b.rotation) : b.tile.y * tilesize;
    }

    /** Called just before the game changes a tile: unlinks all other tiles of the building on it. */
    public static void release(Tile trigger){
        Building b = trigger.build;
        if(b == null || b.tile == null) return;
        Block shape = footprint(b);
        if(shape == null) return;

        for(Tile t : tiles(shape, b.tile.x, b.tile.y, b.rotation)){
            if(t != trigger && t.build == b){
                t.build = null;
                t.updateBlockReference(Blocks.air);
                changed(t);
            }
        }
    }

    public static boolean canPlace(Block block, Tile tile, Team team, int rotation){
        placing = rotation;
        Building there = tile.build;
        boolean building = there instanceof ConstructBuild && ((ConstructBuild)there).current == block && there.tile == tile;
        if(building) rotation = there.rotation;

        Seq<Tile> list = tiles(block, tile.x, tile.y, rotation);
        if(list.size != area(block)) return false;

        for(Tile t : list){
            if(!state.rules.editor){
                if(t.floor().isDeep() && !block.floating && !block.requiresWater && !block.placeableLiquid) return false;
                if(!t.floor().placeableOn && !block.ignoreBuildDarkness) return false;
            }
            if(t.build != null){
                if(!(building && t.build == there)) return false;
            }else if(t.block() != Blocks.air && !t.block().alwaysReplace){
                return false;
            }
        }

        if(!building && block.solid && !state.isEditor()){
            for(Tile t : list){
                if(Units.anyEntities(t.x * tilesize - tilesize / 2f, t.y * tilesize - tilesize / 2f, tilesize, tilesize)) return false;
            }
        }
        return true;
    }

    public static void hitbox(Building b, Rect out){
        out.setCentered(cx(b.block, b.tile.x, b.rotation), cy(b.block, b.tile.y, b.rotation),
            w(b.block, b.rotation) * tilesize, h(b.block, b.rotation) * tilesize);
    }

    //endregion
    //region neighbours

    public static void updateProximity(Building b){
        if(b.tile == null || b.tile.build != b) return;
        if(!world.isGenerating()) claim(b);

        Seq<Building> found = new Seq<>();
        for(Tile t : tiles(b)){
            for(int i = 0; i < 4; i++){
                Building other = world.build(t.x + Geometry.d4x(i), t.y + Geometry.d4y(i));
                if(other != null && other != b && other.team == b.team) found.addUnique(other);
            }
        }

        b.proximity.clear();
        for(Building other : found){
            other.proximity.addUnique(b);
            b.proximity.add(other);
        }

        b.onProximityAdded();
        b.onProximityUpdate();
        for(Building other : found){
            other.onProximityUpdate();
        }
    }

    public static void removed(Building b){
        for(Building other : b.proximity.copy()){
            other.proximity.remove(b, true);
            other.onProximityUpdate();
        }
    }

    /** The footprint tile of b that touches the other building, or null. */
    private static Tile port(Building b, Building other){
        for(Tile t : tiles(b)){
            for(int i = 0; i < 4; i++){
                if(world.build(t.x + Geometry.d4x(i), t.y + Geometry.d4y(i)) == other) return t;
            }
        }
        return null;
    }

    /** Which side of b (0 right, 1 up, 2 left, 3 down) the other building touches, or -1. */
    private static int side(Building b, Tile port, Building other){
        for(int i = 0; i < 4; i++){
            if(world.build(port.x + Geometry.d4x(i), port.y + Geometry.d4y(i)) == other) return i;
        }
        return -1;
    }

    //while handing something over, the building pretends to sit on the tile that touches the receiver,
    //so conveyors, junctions and conduits work out the direction correctly

    private static boolean give(Building b, Building other, Item item){
        Tile port = port(b, other);
        if(port == null) return false;
        Tile real = b.tile;
        b.tile = port;
        try{
            if(other.acceptItem(b, item) && b.canDump(other, item)){
                other.handleItem(b, item);
                return true;
            }
            return false;
        }finally{
            b.tile = real;
        }
    }

    public static boolean dump(Building b, Item todump){
        if(!b.block.hasItems || b.items.total() == 0 || b.proximity.size == 0 || (todump != null && !b.items.has(todump))) return false;

        int start = b.cdump;
        for(int i = 0; i < b.proximity.size; i++){
            Building other = b.proximity.get((i + start) % b.proximity.size);
            if(todump == null){
                for(Item item : content.items()){
                    if(b.items.has(item) && give(b, other, item)){
                        b.items.remove(item, 1);
                        b.incrementDump(b.proximity.size);
                        return true;
                    }
                }
            }else if(give(b, other, todump)){
                b.items.remove(todump, 1);
                b.incrementDump(b.proximity.size);
                return true;
            }
            b.incrementDump(b.proximity.size);
        }
        return false;
    }

    public static boolean put(Building b, Item item){
        int start = b.cdump;
        for(int i = 0; i < b.proximity.size; i++){
            b.incrementDump(b.proximity.size);
            if(give(b, b.proximity.get((i + start) % b.proximity.size), item)) return true;
        }
        return false;
    }

    public static void offload(Building b, Item item){
        b.produced(item, 1);
        if(!put(b, item)) b.handleItem(b, item);
    }

    public static void dumpLiquid(Building b, Liquid liquid, float scaling, int outputDir){
        if(b.liquids.get(liquid) <= 0.0001f) return;
        if(!net.client() && state.isCampaign() && b.team == state.rules.defaultTeam) liquid.unlock();

        int start = b.cdump;
        for(int i = 0; i < b.proximity.size; i++){
            b.incrementDump(b.proximity.size);
            Building other = b.proximity.get((i + start) % b.proximity.size);
            Tile port = port(b, other);
            if(port == null || (outputDir != -1 && (outputDir + b.rotation) % 4 != side(b, port, other))) continue;

            Tile real = b.tile;
            b.tile = port;
            try{
                Building target = other.getLiquidDestination(b, liquid);
                if(target != null && target.block.hasLiquids && target.liquids != null && b.canDumpLiquid(target, liquid)){
                    float theirs = target.liquids.get(liquid) / target.block.liquidCapacity;
                    float ours = b.liquids.get(liquid) / b.block.liquidCapacity;
                    if(theirs < ours) b.transferLiquid(target, (ours - theirs) * b.block.liquidCapacity / scaling, liquid);
                }
            }finally{
                b.tile = real;
            }
        }
    }

    //endregion
    //region setup and drawing

    public static void preInit(Block b){
        RectBlock r = rect(b);
        if(r.shapeRows() != null){
            r.setLayout(Shape.parse(b.name, r.shapeRows()));
        }else{
            if(r.rectWidth() < 1 || r.rectHeight() < 1 || r.rectWidth() > maxSide || r.rectHeight() > maxSide){
                throw new IllegalArgumentException(b.name + ": width and height must be between 1 and " + maxSide);
            }
            r.setLayout(Shape.rectangle(r.rectWidth(), r.rectHeight()));
        }
        b.size = 1;
        b.rotate = true;
        b.rotateDraw = true;
        b.drawArrow = true;
        b.quickRotate = false;
        b.allowDerelictRepair = false;
        if(b.health < 0){
            b.health = Math.round((b.scaledHealth < 0 ? 40f : b.scaledHealth) * area(b));
        }
    }

    public static void postInit(Block b){
        b.rotateDraw = true;
        float reach = Math.max(rect(b).rectWidth(), rect(b).rectHeight()) * tilesize * 2f;
        b.clipSize = Math.max(b.clipSize, reach);
        b.lightClipSize = Math.max(b.lightClipSize, reach);
    }

    public static void stats(Block b){
        b.stats.remove(Stat.size);
        if(shape(b).rectangle()){
            b.stats.add(Stat.size, "@x@", rect(b).rectWidth(), rect(b).rectHeight());
        }else{
            b.stats.add(Stat.size, "@x@ (@ tiles)", rect(b).rectWidth(), rect(b).rectHeight(), area(b));
        }
    }

    /** Draws the block's picture for a building anchored at tile (x, y). */
    public static void drawBody(Block b, TextureRegion region, int x, int y, int rotation){
        if(rect(b).hasSprite()){
            Draw.rect(region, cx(b, x, rotation), cy(b, y, rotation), rotation * 90);
        }else{
            drawPad(b, x, y, rotation);
        }
    }

    /** The placeholder: one stretched panel for a rectangle, one small panel per tile for other shapes. */
    public static void drawPad(Block b, int x, int y, int rotation){
        if(shape(b).rectangle()){
            float w = rect(b).rectWidth() * tilesize, h = rect(b).rectHeight() * tilesize;
            Draw.rect(placeholder(), cx(b, x, rotation), cy(b, y, rotation), w, h, rotation * 90);
        }else{
            int ox = ox(b, x, rotation), oy = oy(b, y, rotation);
            for(int dx = 0; dx < w(b, rotation); dx++){
                for(int dy = 0; dy < h(b, rotation); dy++){
                    if(filled(b, rotation, dx, dy)){
                        Draw.rect(Core.atlas.find("block-1"), (ox + dx) * tilesize, (oy + dy) * tilesize, tilesize, tilesize, 0f);
                    }
                }
            }
        }
    }

    /** Body drawing for blocks without their own sprite: the placeholder and a direction arrow. */
    public static void drawPlain(Building b){
        float z = Draw.z();
        drawPad(b.block, b.tile.x, b.tile.y, b.rotation);
        Draw.rect("bridge-arrow", spotX(b), spotY(b), b.rotation * 90);
        Draw.z(z);
    }

    public static void drawPlan(Block b, TextureRegion region, BuildPlan plan){
        drawBody(b, region, plan.x, plan.y, plan.rotation);
    }

    /** Dashed line around the edge of the shape. */
    public static void outline(Block b, int x, int y, int rotation, boolean valid){
        float z = Draw.z();
        Draw.z(Layer.overlayUI);
        int ox = ox(b, x, rotation), oy = oy(b, y, rotation);
        for(int dx = 0; dx < w(b, rotation); dx++){
            for(int dy = 0; dy < h(b, rotation); dy++){
                if(!filled(b, rotation, dx, dy)) continue;
                float left = (ox + dx) * tilesize - tilesize / 2f, bottom = (oy + dy) * tilesize - tilesize / 2f;
                float right = left + tilesize, top = bottom + tilesize;
                Color color = valid ? Pal.accent : Pal.remove;
                if(!filled(b, rotation, dx - 1, dy)) Drawf.dashLine(color, left, bottom, left, top);
                if(!filled(b, rotation, dx + 1, dy)) Drawf.dashLine(color, right, bottom, right, top);
                if(!filled(b, rotation, dx, dy - 1)) Drawf.dashLine(color, left, bottom, right, bottom);
                if(!filled(b, rotation, dx, dy + 1)) Drawf.dashLine(color, left, top, right, top);
            }
        }
        Draw.reset();
        Draw.z(z);
    }

    public static void shadow(Block b, Tile tile){
        int rotation = tile.build == null ? 0 : tile.build.rotation;
        Draw.color(0f, 0f, 0f, 0.71f);
        drawBody(b, b.customShadowRegion != null && b.customShadowRegion.found() ? b.customShadowRegion : b.region,
            tile.x, tile.y, rotation);
        Draw.color();
    }

    /**
     * Whether a body picture is big enough for the block. A smaller one (usually left over from before the shape
     * was changed) would make the block look like its old shape, so the placeholder is used instead.
     */
    public static boolean fits(Block b, TextureRegion region){
        int width = rect(b).rectWidth() * 32, height = rect(b).rectHeight() * 32;
        if(region.width >= width && region.height >= height) return true;
        Log.warn("[multiblock] @: image @ is @x@ pixels but the block needs @x@, so it is not used.",
            b.name, region instanceof AtlasRegion ? ((AtlasRegion)region).name : "", region.width, region.height, width, height);
        return false;
    }

    /**
     * Uses `name-preview.png` as the icon (build menu, database, schematics) of every block of this library
     * that has one. Without that file the game's own icon is kept.
     */
    public static void applyPreviewIcons(){
        if(headless || Core.atlas == null) return;
        for(Block b : content.blocks()){
            if(!(b instanceof RectBlock)) continue;
            TextureRegion r = Core.atlas.find(b.name + "-preview");
            if(!r.found()) continue;
            b.uiIcon = r;
            b.fullIcon = r;
        }
    }

    public static TextureRegion placeholder(){
        return Core.atlas.find("block-2");
    }

    //endregion
}
