package multiblock;

import arc.Events;
import arc.func.Cons;
import arc.graphics.g2d.Draw;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.serialization.JsonValue;
import mindustry.content.Blocks;
import mindustry.game.EventType.BlockBuildBeginEvent;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.TilePreChangeEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.mod.ClassMap;
import mindustry.mod.ContentParser;
import mindustry.mod.Mod;
import mindustry.world.Tile;
import mindustry.world.blocks.ConstructBlock.ConstructBuild;

import static mindustry.Vars.*;

/** No lambdas anywhere in this mod: they fail to load on Android. */
public class MultiblockMod extends Mod{
    public MultiblockMod(){
        //a problem in here must never stop the mod from loading, so everything risky is guarded and logged
        try{
            registerTypes();
        }catch(Throwable t){
            Log.err("[multiblock] Could not register the block types.", t);
        }
        Log.info("[multiblock] Mod class loaded.");

        Events.on(ClientLoadEvent.class, new Cons<ClientLoadEvent>(){ @Override public void get(ClientLoadEvent e){
            try{ Rects.applyPreviewIcons(); }catch(Throwable t){ Log.err("[multiblock] Preview icons failed.", t); }
        }});

        Events.on(TilePreChangeEvent.class, new Cons<TilePreChangeEvent>(){ @Override public void get(TilePreChangeEvent e){
            Rects.release(e.tile);
        } });

        Events.on(BlockBuildBeginEvent.class, new Cons<BlockBuildBeginEvent>(){ @Override public void get(BlockBuildBeginEvent e){
            if(e.tile.build instanceof ConstructBuild){
                Rects.claim(e.tile.build);
            }
        } });

        //saves only store the anchor tile, so the rest of each footprint is linked again after loading
        Events.on(WorldLoadEvent.class, new Cons<WorldLoadEvent>(){ @Override public void get(WorldLoadEvent e){
            //leftovers of pollution crafters that are disabled must not stay in the save
            for(Tile t : world.tiles){
                if(t.block() instanceof DisabledPollutionCrafter) t.setBlock(Blocks.air);
            }

            Seq<Building> all = new Seq<>();
            for(Tile t : world.tiles){
                Building b = t.build;
                if(b != null && b.tile == t && Rects.footprint(b) != null) all.add(b);
            }
            for(Building b : all){
                Rects.claim(b);
            }
            for(Building b : all){
                b.updateProximity();
            }
        } });

        //show the full area of buildings that are being built or deconstructed
        if(!headless){
            Events.run(Trigger.draw, new Runnable(){ @Override public void run(){
                for(Building b : Groups.build){
                    if(b instanceof ConstructBuild && Rects.footprint(b) != null){
                        Rects.outline(Rects.footprint(b), b.tileX(), b.tileY(), b.rotation, true);
                    }
                }
                Draw.reset();
            } });
        }
    }

    private static void registerTypes(){
        Types.register();
        //types that need another mod are only loaded when that mod is present
        optional("multicrafter", "RectMultiCrafter");
    }

    private static boolean present(String modName){
        //locateMod ignores mods that are turned off
        return mods != null && mods.locateMod(modName) != null && mods.locateMod(modName).isSupported();
    }

    private static void optional(String modName, String type){
        if(!present(modName)) return;
        try{
            ClassMap.classes.put(type, Class.forName("multiblock." + type, true, MultiblockMod.class.getClassLoader()));
        }catch(Throwable t){
            Log.err("[multiblock] Could not add " + type + " for " + modName, t);
        }
    }

    /** Only called once every mod is known, unlike the constructor. */
    private static void registerPollution(){
        if(present("pollution")){
            optional("pollution", "RectPollutionCrafter");
            return;
        }
        ClassMap.classes.put("RectPollutionCrafter", DisabledPollutionCrafter.class);
        //drop everything but the type, so that nothing which needs Pollution is ever read.
        //The listener sees each file's raw JSON before the block is made from it.
        mods.addParseListener(new ContentParser.ParseListener(){ @Override public void parsed(Class<?> type, JsonValue json, Object result){
            if(json == null || !json.isObject() || !"RectPollutionCrafter".equals(json.getString("type", null))) return;
            Seq<String> keys = new Seq<>();
            for(JsonValue child = json.child; child != null; child = child.next){
                if(!child.name.equals("type") && !child.name.equals("name") && !child.name.equals("description")) keys.add(child.name);
            }
            for(String key : keys){
                json.remove(key);
            }
            Log.warn("[multiblock] A RectPollutionCrafter is disabled: it needs the Pollution mod.");
        } });
    }

    @Override
    public void loadContent(){
        try{
            registerTypes();
            registerPollution();
        }catch(Throwable t){
            Log.err("[multiblock] Could not register the block types.", t);
        }
        Log.info("[multiblock] Rectangular block types are available to JSON and Java mods.");
    }
}
