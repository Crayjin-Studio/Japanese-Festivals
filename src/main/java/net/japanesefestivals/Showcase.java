package net.japanesefestivals;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import net.japanesefestivals.acoustics.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import static net.japanesefestivals.Festivals.Cue.*;

@EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT)
public class Showcase {
    static final List<Festivals.Cue> heard=new ArrayList<>();
    static boolean moved;
    static int arrival=-1;

    private static void listen(Festivals.Cue cue) {
        if(cue==BIG_BURST) arrival=t;
        heard.add(cue);
        System.out.println("Audio "+t+" "+cue);
    }

    private static void verify(boolean test,String name) {
        if(!test) throw new IllegalStateException(name+" failed: "+heard+" "+SpatialAudioClient.stats());
        System.out.println("Acoustic test OK "+name+" "+SpatialAudioClient.stats());
    }

    private static float direct(net.minecraft.world.phys.Vec3 from,net.minecraft.world.phys.Vec3 to) {
        return AcousticProbe.tracePath(new AcousticProbe.LevelVoxelWorld(Minecraft.getInstance().level),from,to).directHigh();
    }

    private static void acoustics(Minecraft mc) {
        var connection=mc.player.connection;
        boolean shoji=net.neoforged.fml.ModList.get().isLoaded("japanese_hot_springs");
        if(t==20) {
            Reports.monitor=Showcase::listen;
            mc.options.hideGui=true;
            for(String command:new String[]{"time set midnight","weather clear","gamemode spectator @p",
                    "tp @p 0.5 -60 0.5 180 -49","fill -38 -60 -56 -38 -14 56 stone",
                    "fill 50 -60 -56 50 -14 56 stone","fill 3 -60 -2 3 -57 2 glass_pane"})
                connection.sendCommand(command);
            if(shoji) connection.sendCommand("setblock -2 -59 1 japanese_hot_springs:shoji_window");
        }
        var ear=mc.gameRenderer.getMainCamera().getPosition();
        var source=ear.add(0,152,-126);
        if(t==60) {
            verify(Reports.travel(343)==20 && direct(source,ear)>.99,"travel and open air");
            var routes=Echoes.paths(ear,source,true);
            var twice=routes.stream().filter(p->p.order()==2).findFirst().orElseThrow();
            var thrice=routes.stream().filter(p->p.order()==3).findFirst().orElseThrow();
            verify(twice.length()>ear.distanceTo(source) && thrice.length()>twice.length()
                && twice.gain()>thrice.gain() && thrice.point().x*twice.point().x<0,"opposing slopes");
            Festivals.receive.accept(new Festivals.Shot(new BlockPos(0,-61,-126),32*Caliber.THIRTY.ordinal()+12,61));
        }
        if(t>60 && t<260 && Reports.kick(.5,1)!=0) {
            if(!heard.contains(BIG_BURST) || Reports.kick(.5,0)!=0) throw new IllegalStateException("Shock timing");
            moved=true;
        }
        if(t==260) {
            // The voice starts LEAD ticks before its report, which itself waits for the distance.
            int expected=60+Caliber.THIRTY.riseTicks+Reports.travel(ear.distanceTo(source));
            verify(Math.abs(arrival-expected)<=3,"burst arrival "+arrival+" "+expected);
            verify(moved && heard.containsAll(List.of(LAUNCH,WHISTLE,RUMBLE,GLASS)) && (!shoji || heard.contains(SHOJI)),
                "whistle, shock and windows, JHS="+shoji);
            heard.clear();
            // Every flute in a full battery must sound, whatever else plays.
            for(int i=0;i<24;i++) Festivals.receive.accept(new Festivals.Shot(new BlockPos(2*i-24,-61,-90),i,0));
        }
        if(t==262+Caliber.FIVE.riseTicks) verify(Collections.frequency(heard,WHISTLE)==24,"24 whistles at once");
        if(t==470) {
            heard.clear();
            verify(SpatialAudioClient.stats().openSkyRatio()>.5,"open sky");
            connection.sendCommand("fill -4 -61 -4 4 -56 4 oak_planks hollow");
        }
        if(t==500) {
            var stats=SpatialAudioClient.stats();
            verify(stats.openSkyRatio()<.05 && direct(source,ear)<.2,"room");
            new Reports(1).emit(BURST,source);
        }
        if(t==560) {
            verify(heard.contains(BURST),"indoor report");
            connection.sendCommand("fill -4 -61 -4 4 -56 4 air");
            connection.sendCommand("fill -4 -61 -4 4 -61 4 stone");
        }
        if(t==590) {
            heard.clear();
            for(int i=0;i<12;i++) new Reports(1).emit(BURST,ear.add(i,50,-87));
            for(int i=0;i<32;i++) Reports.ground(CRACKLE,ear.add(0,50,-87),.45f,1,16);
        }
        if(t==640) {
            verify(Collections.frequency(heard,BURST)==12 && Collections.frequency(heard,CRACKLE)==4,"salvo priority");
            verify(SpatialAudioClient.stats().lastBlockMicros()<5000,"render time");
        }
        if(t==760) verify(SpatialAudioClient.stats().registeredSpeakers()==0,"released voices");
        if(t>=770 && (!net.neoforged.fml.ModList.get().isLoaded("media_systems") || ShowcaseCompanion.tick(mc,t-770))) mc.stop();
    }

    /** Fires designs in pairs and photographs the climb, the break and the whole fall of the stars. */
    private static void bloom(Minecraft mc) {
        String[] range=System.getProperty("festival.sky").split("-");
        int first=Integer.parseInt(range[0]),last=Integer.parseInt(range[1]);
        if(t==20) {
            mc.options.hideGui=true;
            for(String command:new String[]{"time set midnight","weather clear","gamemode spectator @p","tp @p 0.5 -58 0.5 180 -44"})
                mc.player.connection.sendCommand(command);
        }
        int pair=(t-60)/190,frame=(t-60)%190;
        if(t<60) return;
        int k=first+2*pair;
        if(k>=last) { mc.stop();return; }
        if(frame==0) for(int i=0;i<2;i++)
            Festivals.receive.accept(new Festivals.Shot(new BlockPos(i==0?-31:31,-61,-62),k+i,61+k+i));
        int after=frame-Caliber.FIVE.riseTicks-1-Reports.LEAD;
        if(after>0 && after%6==0) System.out.println("Sky cost "+k+" "+after+" ms "+Sky.cost/1e6);
        for(int stage:new int[]{-14,2,5,10,18,28,42,60,85,110}) if(after==stage)
            Screenshot.grab(mc.gameDirectory,"sky-%02d-%03d.png".formatted(k,stage+14),mc.getMainRenderTarget(),System.out::println);
    }

    static int wait,t;
    static final BlockPos TABLE=new BlockPos(0,-59,71);

    static final int[] SLOTS={0,1,5,5,3,3,3, 2,5,5, 1,0,0,0,5, 0,5,2,4,4,5};
    static int station(int i) { return i<7?0:i<10?1:i<15?2:3; }

    static void stock(ServerPlayer player,int k) {
        var inv=player.getInventory();
        inv.clearContent();
        inv.setItem(0,new ItemStack(DyeItem.byColor(BenchWork.TYPES[k].dye),2));
        inv.setItem(1,new ItemStack(Items.GUNPOWDER));
        inv.setItem(2,new ItemStack(Items.PAPER,2));
        inv.setItem(3,new ItemStack(Festivals.SCOOP.get()));
        inv.setItem(4,new ItemStack(Festivals.BRUSH.get()));
    }

    static void checkRemoval(ServerPlayer player,ServerLevel level) {
        var pos=TABLE.east(3);
        level.setBlockAndUpdate(pos,Festivals.RACK.get().defaultBlockState());
        var w=(BenchWork)level.getBlockEntity(pos);
        var inv=player.getInventory();
        inv.selected=0;
        var hit=new BlockHitResult(pos.getCenter(),Direction.UP,pos,false);
        inv.setItem(0,new ItemStack(Festivals.CASING.get()));
        w.use(player,hit);
        inv.setItem(0,Festivals.STARS.get().ofDesign(7));
        w.start-=60;
        w.use(player,hit);
        level.removeBlock(pos,false);
        int casing=0,portions=0;
        for(var drop:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(pos))) {
            var stack=drop.getItem();
            if(stack.is(Festivals.CASING.get())) casing+=stack.getCount();
            if(stack.is(Festivals.STARS.get()) && ShellPart.design(stack)==7) portions+=stack.getCount();
            drop.discard();
        }
        if(casing!=1 || portions!=1) throw new IllegalStateException("Recovery drops "+casing+"/"+portions);
        System.out.println("Removal OK");
    }

    static void equip(ServerPlayer p,int station) {
        var item=switch(station) {
            case 0 -> Festivals.TRAY_ITEM.get();
            case 1 -> Festivals.MOLD_ITEM.get();
            case 3 -> Festivals.WHEEL_ITEM.get();
            default -> Items.AIR;
        };
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(item));
    }

    static void legacy(ServerLevel level,ServerPlayer p) {
        var pos=TABLE.west();
        level.setBlockAndUpdate(pos,Festivals.MOLD.get().defaultBlockState());
        var w=(BenchWork)level.getBlockEntity(pos);
        w.stage=BenchWork.Stage.SHEET;
        w.owner=p.getUUID();
        w.use(p,new BlockHitResult(pos.getCenter(),Direction.UP,pos,false));
        int tools=0,paper=0;
        for(var entity:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(pos))) {
            var item=entity.getItem();
            if(item.is(Festivals.MOLD_ITEM.get())) tools+=item.getCount();
            if(item.is(Items.PAPER)) paper+=item.getCount();
            entity.discard();
        }
        if(tools!=1 || paper!=1 || !level.isEmptyBlock(pos)) throw new IllegalStateException("Legacy recovery "+tools+"/"+paper);
        System.out.println("Legacy OK");
    }

    static void advance(ItemStack tool) {
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
            tool,t->t.putLong("Started",t.getLong("Started")-60));
    }

    static ItemStack craft(ServerPlayer player,ServerLevel level,int k) {
        if(k==3) checkRemoval(player,level);
        stock(player,k);
        var inv=player.getInventory();
        for(int i=0;i<SLOTS.length;i++) {
            if(i==0 || station(i)!=station(i-1)) equip(player,station(i));
            inv.selected=SLOTS[i];
            if(station(i)==2) {
                var w=(BenchWork)level.getBlockEntity(TABLE);
                var hit=new BlockHitResult(TABLE.getCenter(),Direction.UP,TABLE,false);
                w.start-=60;
                if(i==12) {
                    var stars=inv.getItem(0);
                    inv.setItem(0,Festivals.STARS.get().ofDesign((k+1)%Festivals.SHELLS.size()));
                    w.use(player,hit);
                    if(w.stage!=BenchWork.Stage.FIRST || inv.getItem(0).isEmpty()) throw new IllegalStateException("Mixed designs");
                    inv.setItem(0,stars);
                }
                var before=w.stage;
                w.use(player,hit);
                if(before==w.stage) throw new IllegalStateException("Packing step "+i);
                if(i==12) {
                    var restored=new BenchWork(TABLE,w.getBlockState());
                    restored.loadWithComponents(w.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
                    if(restored.stage!=w.stage || restored.design!=k || restored.contents().size()!=2)
                        throw new IllegalStateException("Recovery failed");
                }
                continue;
            }
            var stack=player.getOffhandItem();
            var item=(HandTool)stack.getItem();
            advance(stack);
            if(i==17) {
                inv.selected=5;
                stack.use(level,player,InteractionHand.OFF_HAND);
                if(!inv.getItem(0).is(Festivals.BARE.get()) || ShellPart.design(inv.getItem(0))!=k)
                    throw new IllegalStateException("Unwrapped shell did not preserve design");
                inv.selected=0;
                stack.use(level,player,InteractionHand.OFF_HAND);
                if(item.read(stack).stage()!=BenchWork.Stage.MOUNTED) throw new IllegalStateException("Remount failed");
                inv.selected=2;
                advance(stack);
            }
            player.setShiftKeyDown(i==0 && k>=10);
            var before=item.read(stack);
            stack.use(level,player,InteractionHand.OFF_HAND);
            player.setShiftKeyDown(false);
            var after=item.read(stack);
            if(after.stage()==before.stage()) throw new IllegalStateException("Step "+i+" blocked at "+before+" holding "+inv.getSelected());
            if(i==3 || i==4 || i==18) {
                stack.use(level,player,InteractionHand.OFF_HAND);
                if(!after.equals(item.read(stack))) throw new IllegalStateException("Skipped gesture");
                var copy=ItemStack.parse(level.registryAccess(),stack.save(level.registryAccess())).orElseThrow();
                if(!after.equals(item.read(copy)) || after.design()!=k) throw new IllegalStateException("Hand tool save");
                player.setItemInHand(InteractionHand.OFF_HAND,copy);
            }
        }
        player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        var result=inv.removeItem(0,1);
        if(!result.is(Festivals.SHELLS.get(k).get()) || !inv.removeItem(3,1).is(Festivals.SCOOP.get())
            || !inv.removeItem(4,1).is(Festivals.BRUSH.get()) || !inv.isEmpty())
            throw new IllegalStateException("Incorrect output "+k);
        System.out.println("Bench OK "+k);
        return result;
    }
    private static net.minecraft.world.entity.decoration.ArmorStand eye;
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!Boolean.getBoolean("festival.shot")) return;
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
        if (mc.screen instanceof TitleScreen && ++wait==42) {
            boolean real=System.getProperty("festival.stand","").startsWith("world");
            var settings=new LevelSettings("Show",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("Festival"+System.currentTimeMillis(),settings,new WorldOptions(Long.getLong("festival.seed",1),real,false),
                a->a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(real?WorldPresets.NORMAL:WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
        }
        if(mc.player==null || mc.getSingleplayerServer()==null) return;
        if(t==0 && mc.screen!=null) return;
        t++;
        if(Boolean.getBoolean("festival.acoustics")) { acoustics(mc);return; }
        if(System.getProperty("festival.sky")!=null) { bloom(mc);return; }
        if(Boolean.getBoolean("festival.guides")) { ShowcaseGuides.tick(mc);return; }
        if("salvo".equals(System.getProperty("festival.stand")) && t>40) { ShowcaseSalvo.tick(mc,t-40);return; }
        if("cover".equals(System.getProperty("festival.stand")) && t>40) { ShowcaseCover.tick(mc,t-40);return; }
        if(System.getProperty("festival.stand","").startsWith("world") && t>40) { ShowcaseWorld.tick(mc,t-40);return; }
        if("far".equals(System.getProperty("festival.stand")) && t>40) { ShowcaseFar.tick(mc,t-40);return; }
        if("bench".equals(System.getProperty("festival.stand")) && t>40) { ShowcaseBench.tick(mc,t-40);return; }
        if("play".equals(System.getProperty("festival.stand")) && t>40) { ShowcasePlay.tick(mc,t-40);return; }
        if("seat".equals(System.getProperty("festival.stand")) && t>40) { ShowcaseSeat.tick(mc,t-40);return; }
        if("looks".equals(System.getProperty("festival.stand")) && t>40) { ShowcaseLooks.tick(mc,t-40);return; }
        if("front".equals(System.getProperty("festival.stand")) && t>40) { ShowcaseFront.tick(mc,t-40);return; }
        if("crew".equals(System.getProperty("festival.stand")) && t>40) { ShowcaseCrew.tick(mc,t-40);return; }
        if("fair".equals(System.getProperty("festival.stand")) && t>40) { ShowcaseFair.tick(mc,t-40);return; }
        if(System.getProperty("festival.stand")!=null && t>40) { ShowcaseStand.tick(mc,t-40);return; }
        if(System.getProperty("festival.shaders")!=null && t>40) { ShowcaseShaders.tick(mc,t-40);return; }
        if(System.getProperty("festival.bank")!=null && t>40) { bank(mc,t-40);return; }
        if(Boolean.getBoolean("festival.finale") && t>40) { finale(mc,t-40);return; }
        if(t==20) {
            mc.options.hideGui=true;
            for(String command:new String[]{"time set noon","weather clear","gamemode survival @p","tp @p 2.3 -60 74.5 157 15",
                    "fill -3 -61 68 3 -61 76 minecraft:spruce_planks","fill -1 -60 71 2 -60 71 minecraft:stripped_oak_log","setblock 0 -60 71 japanese_festivals:firework_bench",
                    "fill -5 -61 66 5 -61 72 minecraft:spruce_planks",
                    "fill -5 -60 67 5 -58 67 minecraft:white_terracotta",
                    "fill -5 -60 67 5 -60 67 minecraft:dark_oak_planks",
                    "fill -5 -57 67 5 -57 67 minecraft:dark_oak_log[axis=x]",
                    "fill -3 -60 67 -3 -57 67 minecraft:dark_oak_log",
                    "fill 1 -60 67 1 -57 67 minecraft:dark_oak_log",
                    "fill 4 -60 67 4 -57 67 minecraft:dark_oak_log",
                    "fill -4 -60 68 4 -60 68 minecraft:spruce_slab[type=top]",
                    "setblock -2 -59 68 minecraft:lantern","setblock 3 -59 68 minecraft:lantern",
                    "setblock 0 -59 68 minecraft:potted_bamboo","setblock 2 -59 68 minecraft:barrel",
                    "setblock -4 -59 68 minecraft:barrel",
                    "setblock 0 -59 71 japanese_festivals:packing_stand","fill -45 -61 -5 45 -61 7 minecraft:stone"})
                mc.player.connection.sendCommand(command);
        }
        if(t==40 && Boolean.getBoolean("festival.hands")) {
            mc.player.connection.sendCommand("time set midnight");
            t=548+2360+1250;
        }
        if(t==40 && Boolean.getBoolean("festival.displays")) {
            mc.player.connection.sendCommand("time set midnight");
            t=548+2360+468;
        }
        if(t==40 && Boolean.getBoolean("festival.followup")) {
            mc.player.connection.sendCommand("time set midnight");
            mc.player.connection.sendCommand("tp @p 0.5 -60 73 180 -35");
            t=548+510+7*185-4;
        }
        if(t==42) Screenshot.grab(mc.gameDirectory,"bench.png",mc.getMainRenderTarget(),System.out::println);
        if(t==45) {
            mc.player.connection.sendCommand("tp @p -1.5 -60 74.5 180 4");
            mc.getSingleplayerServer().execute(()->{
                var player=mc.getSingleplayerServer().overworld().players().getFirst();
                stock(player,7);
                player.getInventory().setItem(6,new ItemStack(Festivals.TRAY_ITEM.get()));
                var gauge=new ItemStack(Festivals.GAUGE.get());
                Caliber.TEN.apply(gauge);
                player.getInventory().setItem(7,gauge);
                player.inventoryMenu.broadcastChanges();
            });
        }
        if(t==49) mc.player.getInventory().selected=6;
        if(t==52) mc.options.keyUse.setDown(true);
        if(t==54) mc.options.keyUse.setDown(false);
        int[] times={62,80,106,140,174,194,214, 246,262,292, 322,336,366,396,442, 472,488,530,546,580,628};
        for(int i=0;i<times.length;i++) {
            int until=times[i]-t;
            if(until==14 && (i==7 || i==10 || i==15)) {
                int which=station(i);
                mc.getSingleplayerServer().execute(()->{
                    var player=mc.getSingleplayerServer().overworld().players().getFirst();
                    equip(player,which);
                    player.inventoryMenu.broadcastChanges();
                });
                mc.player.connection.sendCommand(which==2?"tp @p 0.5 -60 72.34 180 29":"tp @p 1.5 -60 74.5 180 5");
            }
            if(until==4) mc.player.getInventory().selected=i==20?7:SLOTS[i];
            if(until==1) mc.options.keyUse.setDown(true);
            if(until==-1) mc.options.keyUse.setDown(false);
        }
        // The same work as somebody beside sees it. A click has to come from the own eyes.
        if(System.getProperty("festival.mark","").equals("outside") && t>45 && t<652) {
            if(eye==null) mc.level.addEntity(eye=new net.minecraft.world.entity.decoration.ArmorStand(net.minecraft.world.entity.EntityType.ARMOR_STAND,mc.level));
            eye.moveTo(mc.player.getX()+1.7,-60.1,mc.player.getZ()-1.1,57,10);
            eye.setOldPosAndRot();eye.setYHeadRot(57);eye.yHeadRotO=57;
            int now=t;
            mc.setCameraEntity(now<56 || java.util.Arrays.stream(times).anyMatch(k->Math.abs(k-now)<4)?mc.player:eye);
        }
        String shot=switch(t) {
            case 154 -> "design";
            case 270 -> "mold";
            case 422 -> "fill";
            case 560 -> "wrap";
            case 624 -> "finished";
            default -> null;
        };
        if(shot!=null) Screenshot.grab(mc.gameDirectory,"bench-"+shot+".png",mc.getMainRenderTarget(),System.out::println);
        if(Boolean.getBoolean("festival.workshop") && t>=52 && t<646 && t%5==0)
            Screenshot.grab(mc.gameDirectory,"work-%03d.png".formatted(t),mc.getMainRenderTarget(),System.out::println);
        if(t<660) return;
        int showTick=t-548;
        if(showTick==112) {
            mc.getSingleplayerServer().execute(()->{
                var inv=mc.getSingleplayerServer().overworld().players().getFirst().getInventory();
                if(!inv.getItem(0).is(Festivals.SHELLS.get(7).get()) || Caliber.read(inv.getItem(0))!=Caliber.TEN)
                    throw new IllegalStateException("Manual craft failed: "+inv.items+" / "+inv.offhand);
                System.out.println("Manual craft OK");
            });
            mc.player.connection.sendCommand("time set midnight");
            mc.player.connection.sendCommand("tp @p 0.5 -60 73 180 -35");
        }
        if(Boolean.getBoolean("festival.workshop")) {
            if(showTick==120) mc.getSingleplayerServer().execute(()->{
                var level=mc.getSingleplayerServer().overworld();
                legacy(level,level.players().getFirst());
                for(int k=0;k<Festivals.SHELLS.size();k++) craft(level.players().getFirst(),level,k);
                System.out.println("Workshop OK");
            });
            if(showTick>=160) mc.stop();
            return;
        }
        int offset=showTick-510;
        int pair=offset/185, frame=offset%185;
        if(showTick==130 || showTick==135 || showTick==143 || showTick==295 || (offset>=0 && pair<10 && frame<2)) {
            int k=offset>=0?4+pair*2+frame:showTick==295?2:showTick==130?3:showTick==135?0:1;
            mc.getSingleplayerServer().execute(()->{
                var level=mc.getSingleplayerServer().overworld();
                var pos=new BlockPos(k>=4?(k%2==0?-28:28):k==3?43:k==0?-43:0,-60,k==1?6:0);
                var state=Festivals.MORTAR.get().defaultBlockState();
                level.setBlockAndUpdate(pos,state);
                var mortar=Festivals.MORTAR.get();
                var player=level.players().getFirst();
                var hand=InteractionHand.MAIN_HAND;
                var hit=new net.minecraft.world.phys.BlockHitResult(pos.getCenter(),net.minecraft.core.Direction.UP,pos,false);
                var crafted=craft(player,level,k);
                mortar.useItemOn(crafted,state,level,pos,player,hand,hit);
                if(level.getBlockState(pos).getValue(Festivals.Mortar.LOAD)!=k+1) throw new IllegalStateException("Load failed");
                if(k==1 || k>=4 && k%2==1) {
                    level.setBlockAndUpdate(pos.east(),net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
                    level.removeBlock(pos.east(),false);
                } else mortar.useWithoutItem(level.getBlockState(pos),level,pos,player,hit);
                if(level.getBlockState(pos).getValue(Festivals.Mortar.LOAD)!=0) throw new IllegalStateException("Launch failed");
                System.out.println("Launch OK "+k);
            });
        }
        if(showTick==211 || showTick==224 || showTick==240 || showTick==290 || showTick==335 || showTick==352 || showTick==365 || showTick==394 || showTick==470) Screenshot.grab(mc.gameDirectory,"show"+showTick+".png",mc.getMainRenderTarget(),System.out::println);
        if(offset>=0 && pair<10 && (frame==67 || frame==78 || frame==84 || frame==91 || frame==102 || frame==114))
            Screenshot.grab(mc.gameDirectory,"pair"+pair+"-"+frame+".png",mc.getMainRenderTarget(),System.out::println);
        int u=showTick-2360;
        if(u==0) mc.player.connection.sendCommand("tp @p 0.5 -60 105 180 -29");
        if(u==10 || u==194 || u==481 || u==747 || u==1020) {
            mc.getSingleplayerServer().execute(()->{
                var level=mc.getSingleplayerServer().overworld();
                var player=level.players().getFirst();
                if(u==10) program(level,player);
                if(u==194) {
                    var pos=new BlockPos(0,-60,-5);
                    var state=Festivals.MORTAR.get().defaultBlockState();
                    level.setBlockAndUpdate(pos,state);
                    var hit=new BlockHitResult(pos.getCenter(),Direction.UP,pos,false);
                    Festivals.MORTAR.get().useItemOn(Caliber.shell(12+32*6),state,level,pos,player,InteractionHand.MAIN_HAND,hit);
                    if(!Festivals.Mortar.fire(level,pos,level.getBlockState(pos))) throw new IllegalStateException("Giant");
                }
                if(u==481) displays(level,player,0,1,0);
                if(u==747) displays(level,player,1,3,7);
                if(u==1020) displays(level,player,4,4,5);
            });
        }
        if(u==182) mc.player.connection.sendCommand("tp @p 0.5 -60 168 180 -42");
        if(u==472) mc.player.connection.sendCommand("tp @p 0.5 -60 56 180 -11");
        if(u==736 || u==1010) mc.player.connection.sendCommand("tp @p 0.5 -60 57 180 -7");
        // Scripted server-side crafting changes selected independently of the client.
        if(u==1260) mc.player.getInventory().selected=6;
        if(u==1280) {
            mc.options.hideGui=false;
            mc.player.connection.sendCommand("tp @p 0.5 -60 56 180 12");
            mc.player.connection.sendCommand("item replace entity @p weapon.mainhand with japanese_festivals:senko");
        }
        if(u==1300 || u==1825 || u==1885) mc.gui.getChat().clearMessages(true);
        if(u==1300) mc.options.keyUse.setDown(true);
        if(u==1815 || u==1870 || u==1935) mc.options.keyUse.setDown(false);
        if(u==1820 || u==1880)
            mc.player.connection.sendCommand("item replace entity @p weapon.mainhand with japanese_festivals:"+(u==1820?"susuki":"rainbow"));
        if(u==1830 || u==1890) mc.options.keyUse.setDown(true);
        if(u==1330 || u==1432 || u==1610 || u==1750 || u==1854 || u==1920) {
            if(!(mc.player.getUseItem().getItem() instanceof Novelty n)) throw new IllegalStateException("Handheld failed "+u+" main="+mc.player.getMainHandItem()+" using="+mc.player.isUsingItem());
            int elapsed=mc.player.getTicksUsingItem();
            if(n.type==Novelty.Type.SENKO && Novelty.stage(elapsed)!=Novelty.stage(u-1300))
                throw new IllegalStateException("Sparkler stage "+elapsed);
            System.out.println("Handheld OK "+n.type+" "+elapsed);
        }
        if(u==1943) mc.getSingleplayerServer().execute(()->{
            var server=mc.getSingleplayerServer().overworld();
            var player=server.players().getFirst();
            if(!player.getMainHandItem().isEmpty()) throw new IllegalStateException("Release failed");
            var stack=new ItemStack(Festivals.NOVELTIES.get(Novelty.Type.SENKO.ordinal()).get());
            player.setItemInHand(InteractionHand.MAIN_HAND,stack);
            var senko=(Novelty)stack.getItem();
            senko.use(server,player,InteractionHand.MAIN_HAND);
            player.setSprinting(true);
            senko.onUseTick(server,player,stack,400);
            player.setSprinting(false);
            if(!stack.isEmpty() || player.isUsingItem()) throw new IllegalStateException("Spark drop failed");
            System.out.println("Drop OK");
        });
        // Release, fall and the beads on the ground.
        if(u>=1772 && u<=1800 && u%2==0) Screenshot.grab(mc.gameDirectory,"drop"+u+".png",mc.getMainRenderTarget(),System.out::println);
        if(java.util.Set.of(1360,1500,1870,92,99,113,321,334,347,569,616,811,850,1112,1140,1380,1432,1466,1610,1750,1854,1920).contains(u))
            Screenshot.grab(mc.gameDirectory,"festival"+u+".png",mc.getMainRenderTarget(),System.out::println);
        if(u>=1960 || (u>=1200 && Boolean.getBoolean("festival.displays"))) mc.stop();
    }

    /** Fired ground pieces, one layout after another: "type:mode[:shells[:racks]]", or "type:solo" for one placed by hand. */
    static void bank(Minecraft mc,int k) {
        var cases=System.getProperty("festival.bank").split(",");
        if(k==1) {
            mc.options.hideGui=true;
            for(String command:new String[]{"time set midnight","weather clear","gamemode spectator @p","tp @p 0.5 -57 112 180 -13"}) mc.player.connection.sendCommand(command);
        }
        int length=Integer.getInteger("festival.bankLength",130),which=(k-20)/length,f=(k-20)%length;
        if(k<20) return;
        if(which>=cases.length) { mc.stop();return; }
        var part=cases[which].split(":");
        var type=Novelty.Type.valueOf(part[0].toUpperCase(java.util.Locale.ROOT));
        boolean solo=part[1].equals("solo");
        if(f==0) {
            SparkShow.clear();
            Sky.shells.clear();
            mc.player.connection.sendCommand(solo?"tp @p 0.5 -58 38 180 -10":part.length>2?"tp @p 0.5 -57 125 180 -22":"tp @p 0.5 -57 112 180 -13");
        }
        if(f==5) mc.getSingleplayerServer().execute(()->{
            var level=mc.getSingleplayerServer().overworld();
            var hub=new BlockPos(0,-60,10);
            if(solo) {
                Festivals.receive.accept(new Festivals.Shot(hub.below(),-1-type.ordinal(),5,0,0,0,Direction.NORTH.get2DDataValue()));
                return;
            }
            level.setBlockAndUpdate(hub,Festivals.GROUND.get().defaultBlockState().setValue(GroundRack.FACING,Direction.NORTH));
            var rack=(GroundRack.Rack)level.getBlockEntity(hub);
            rack.mode=GroundRack.Mode.valueOf(part[1].toUpperCase(java.util.Locale.ROOT));
            rack.add(type,16);
            // A fourth part gives the number of racks in the row.
            if(part.length>3) for(int i=1;i<Integer.parseInt(part[3]);i++) {
                level.setBlockAndUpdate(hub.east(i),Festivals.GROUND.get().defaultBlockState());
                ((GroundRack.Rack)level.getBlockEntity(hub.east(i))).add(type,16);
            }
            long began=System.nanoTime();
            if(!GroundRack.fire(level,hub)) throw new IllegalStateException("Bank "+cases[which]);
            if(part.length>2 && !part[2].isEmpty()) for(int i=-2;i<=2;i++) Festivals.receive.accept(new Festivals.Shot(hub.offset(i*34,0,-20),Integer.parseInt(part[2]),90+i,Math.abs(i)*4,0,0,0));
            System.out.println("Bank OK "+cases[which]+" "+(System.nanoTime()-began)/1000000+" ms");
        });
        if(java.util.Set.of(12,17,22,28,35,43,52,62,75,90,110,128,160,200,240,280,330,380).contains(f)) {
            Screenshot.grab(mc.gameDirectory,"bank"+which+"-"+String.format("%03d",f)+".png",mc.getMainRenderTarget(),System.out::println);
            System.out.println("Bank frame "+which+" "+f+" fps "+mc.getFps()+" draw ms "+SparkShow.cost/1e6);
        }
    }

    /** Ground racks: loading, saving, every layout, and a finale together with a starmine battery. */
    static void finale(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        var hub=new BlockPos(0,-60,10);
        if(k==1) for(String command:new String[]{"time set midnight","fill -90 -61 8 90 -61 13 minecraft:stone","tp @p 2.2 -58.6 13.2 145 35"}) mc.player.connection.sendCommand(command);
        if(k==5) server.execute(()->{
            var level=server.overworld();
            var player=level.players().getFirst();
            var block=Festivals.GROUND.get();
            for(int i=0;i<3;i++) {
                var pos=hub.offset(i-1,0,0);
                var state=block.defaultBlockState().setValue(GroundRack.FACING,Direction.NORTH);
                level.setBlockAndUpdate(pos,state);
                var hit=new BlockHitResult(pos.getCenter(),Direction.UP,pos,false);
                var rack=(GroundRack.Rack)level.getBlockEntity(pos);
                // The left rack is loaded in part, so the model and the counter can be checked.
                for(var type:new Novelty.Type[]{Novelty.Type.FOUNTAIN,Novelty.Type.JET}) {
                    int count=i==0?type==Novelty.Type.FOUNTAIN?6:0:type==Novelty.Type.FOUNTAIN?11:16;
                    if(count==0) continue;
                    var stack=new ItemStack(Festivals.NOVELTIES.get(type.ordinal()).get(),count);
                    player.setGameMode(GameType.SURVIVAL);
                    player.setItemInHand(InteractionHand.MAIN_HAND,stack);
                    block.useItemOn(stack,level.getBlockState(pos),level,pos,player,InteractionHand.MAIN_HAND,hit);
                    int kept=type==Novelty.Type.JET?11:0;
                    if(stack.getCount()!=kept) throw new IllegalStateException("Rack load "+stack);
                }
                if(rack.loads.size()!=(i==0?6:16) || level.getBlockState(pos).getValue(GroundRack.LOAD)!=(i==0?2:4)) throw new IllegalStateException("Rack size");
                var copy=new GroundRack.Rack(pos,state);
                copy.loadWithComponents(rack.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
                if(!copy.loads.equals(rack.loads)) throw new IllegalStateException("Rack save");
                var sparkler=new ItemStack(Festivals.NOVELTIES.get(Novelty.Type.SENKO.ordinal()).get());
                block.useItemOn(sparkler,level.getBlockState(pos),level,pos,player,InteractionHand.MAIN_HAND,hit);
                if(sparkler.isEmpty()) throw new IllegalStateException("Handheld loaded");
            }
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            if(GroundRack.row(level,hub).size()!=3) throw new IllegalStateException("Row");
            for(var mode:GroundRack.Mode.values()) for(var type:Novelty.Type.values()) {
                if(!GroundRack.accepts(type)) continue;
                var shots=GroundRack.plan(level,hub,Direction.EAST,mode,java.util.Collections.nCopies(9,type));
                if(shots.size()!=9 || shots.stream().anyMatch(s->!SparkShow.valid(s.kind()) || s.pos().getY()!=-61 && s.pos().getY()!=-60))
                    throw new IllegalStateException("Plan "+mode+" "+type+" "+shots);
            }
            System.out.println("Rack OK");
        });
        if(k==25) Screenshot.grab(mc.gameDirectory,"rack.png",mc.getMainRenderTarget(),System.out::println);
        if(k==26) for(String command:new String[]{"fill -6 -60 66 6 -50 73 minecraft:air","tp @p 0.5 -60 96 180 -22"}) mc.player.connection.sendCommand(command);
        if(k==50) server.execute(()->{
            var level=server.overworld();
            var pos=hub.south();
            level.setBlockAndUpdate(pos,Festivals.SALVO.get().defaultBlockState());
            var battery=(Salvo.Magazine)level.getBlockEntity(pos);
            battery.mode=Salvo.Mode.FINALE;
            for(int i:new int[]{3,10,16,3,11,3,16,12,3,2,3,10}) battery.loads.add(i+32*(i==12?2:0));
            level.setBlockAndUpdate(pos.south(),net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
            if(!battery.loads.isEmpty()) throw new IllegalStateException("Battery");
            for(int i=-1;i<2;i++) if(!((GroundRack.Rack)level.getBlockEntity(hub.offset(i,0,0))).loads.isEmpty()) throw new IllegalStateException("Rack not lit "+i);
            level.removeBlock(pos.south(),false);
            level.removeBlock(pos,false);
            System.out.println("Finale OK");
        });
        int f=k-50;
        if(java.util.Set.of(8,24,70,112,128,150,190,280,298).contains(f)) {
            Screenshot.grab(mc.gameDirectory,"finale"+f+".png",mc.getMainRenderTarget(),System.out::println);
            System.out.println("Finale frame "+f+" fps "+mc.getFps()+" shows "+SparkShow.active.size()+" share "+SparkShow.share+" draw ms "+SparkShow.cost/1e6);
        }
        int g=k-380,which=g/180;
        if(g>=0 && which<4) {
            if(g%180==0) server.execute(()->{
                var level=server.overworld();
                for(int i=-1;i<2;i++) {
                    var rack=(GroundRack.Rack)level.getBlockEntity(hub.offset(i,0,0));
                    rack.mode=GroundRack.Mode.values()[which+1];
                    if(i==0) rack.add(which%2==0?Novelty.Type.JET:Novelty.Type.FOUNTAIN,16);
                }
                if(!GroundRack.fire(level,hub)) throw new IllegalStateException("Layout "+which);
                if(GroundRack.fire(level,hub)) throw new IllegalStateException("Fired twice");
                System.out.println("Layout OK "+GroundRack.Mode.values()[which+1]);
            });
            if(g%180==20 || g%180==90) Screenshot.grab(mc.gameDirectory,"layout"+which+"-"+g%180+".png",mc.getMainRenderTarget(),System.out::println);
            if(g%180==179) SparkShow.clear();
        }
        if(which>=4) mc.stop();
    }

    static void program(ServerLevel level,ServerPlayer p) {
        var gauge=new ItemStack(Festivals.GAUGE.get());
        p.setItemInHand(InteractionHand.MAIN_HAND,gauge);
        for(int i=0;i<7;i++) {
            if(Caliber.read(gauge)!=Caliber.ORDER[(i+1)%7]) throw new IllegalStateException("Gauge "+i);
            for(int k=0;k<Festivals.SHELLS.size();k++) {
                int code=Caliber.code(k,gauge);
                if(Caliber.code(k,Caliber.shell(code))!=code) throw new IllegalStateException("Size "+code);
            }
            gauge.use(level,p,InteractionHand.MAIN_HAND);
        }
        System.out.println("Sizes OK");
        var pos=new BlockPos(0,-60,12);
        var state=Festivals.SALVO.get().defaultBlockState();
        level.setBlockAndUpdate(pos,state);
        var m=(Salvo.Magazine)level.getBlockEntity(pos);
        var hit=new BlockHitResult(pos.getCenter(),Direction.UP,pos,false);
        var block=Festivals.SALVO.get();
        for(int i=0;i<12;i++) {
            int code=10+i+32*(i%7);
            var item=Caliber.shell(code);
            block.useItemOn(item,state,level,pos,p,InteractionHand.MAIN_HAND,hit);
            if(!item.isEmpty() || m.loads.get(i)!=code) throw new IllegalStateException("Starmine load "+code);
        }
        var saved=m.saveWithoutMetadata(level.registryAccess());
        var copy=new Salvo.Magazine(pos,state);
        copy.loadWithComponents(saved,level.registryAccess());
        if(!m.loads.equals(copy.loads)) throw new IllegalStateException("Starmine save");
        for(var mode:Salvo.Mode.values()) {
            m.mode=mode;
            var list=m.plan(level);
            if(list.size()!=12) throw new IllegalStateException("Blocked show "+mode);
            if(mode==Salvo.Mode.SYNC && list.stream().mapToInt(s->s.delay()+Caliber.of(s.kind()).riseTicks).distinct().count()!=1)
                throw new IllegalStateException("Timing");
            if(mode==Salvo.Mode.WIDE && list.stream().map(Festivals.Shot::pos).distinct().count()!=12)
                throw new IllegalStateException("Spread");
            System.out.println("Plan OK "+mode);
        }
        m.mode=Salvo.Mode.RUN;
        level.setBlockAndUpdate(pos.above(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        if(m.fire(level) || m.loads.size()!=12) throw new IllegalStateException("Obstruction");
        level.removeBlock(pos.above(),false);
        m.loads.clear();
        m.mode=Salvo.Mode.SYNC;
        for(int n:new int[]{10,13,12,17,11}) m.loads.add(n+(n==12?64:n==13||n==17?32:0));
        level.setBlockAndUpdate(pos.east(),net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
        if(!m.loads.isEmpty()) throw new IllegalStateException("Redstone");
        System.out.println("Battery OK");
    }

    static void displays(ServerLevel level,ServerPlayer p,int first,int count,int spacing) {
        for(int i=0;i<count;i++) {
            int n=first+i;
            var pos=new BlockPos(spacing*(2*i-count+1),-61,32);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Festivals.NOVELTIES.get(n).get()));
            var hit=new BlockHitResult(pos.getCenter(),Direction.UP,pos,false);
            p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p,InteractionHand.MAIN_HAND,hit));
            if(!p.getMainHandItem().isEmpty()) throw new IllegalStateException("Display failed "+n);
            System.out.println("Display OK "+n);
        }
    }
}
