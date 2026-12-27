package net.japanesefestivals;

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

@EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT)
public class Showcase {
    static int wait,t;
    static final BlockPos TABLE=new BlockPos(0,-59,71);

    static final BlockPos[] STATIONS={TABLE.west(),TABLE,TABLE.east(),TABLE.east(2)};
    static final int[] SLOTS={0,1,5,5,3,3,3, 2,5,5, 1,0,0,0,5, 0,5,2,4,4,5};
    static int station(int i) { return i<7?0:i<10?1:i<15?2:3; }

    static void stock(ServerPlayer player,int k) {
        var inv=player.getInventory();
        inv.clearContent();
        if(k>=10) player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.PAPER));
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
        w.start-=20;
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

    static ItemStack craft(ServerPlayer player,ServerLevel level,int k) {
        if(k==3) checkRemoval(player,level);
        stock(player,k);
        var inv=player.getInventory();
        player.setYRot(180);
        for(int i=0;i<SLOTS.length;i++) {
            var pos=STATIONS[station(i)];
            var w=(BenchWork)level.getBlockEntity(pos);
            inv.selected=SLOTS[i];
            var hit=new BlockHitResult(pos.getCenter().add(i==18?-.22:.22,0,0),Direction.UP,pos,false);
            w.start-=22;
            if(i==12) {
                var stars=inv.getItem(0);
                inv.setItem(0,Festivals.STARS.get().ofDesign((k+1)%10));
                w.use(player,hit);
                if(w.stage!=BenchWork.Stage.FIRST || inv.getItem(0).isEmpty()) throw new IllegalStateException("Mixed designs");
                inv.setItem(0,stars);
            }
            if(i==17) {
                inv.selected=5;
                w.use(player,hit);
                if(!inv.getItem(0).is(Festivals.BARE.get()) || ShellPart.design(inv.getItem(0))!=k)
                    throw new IllegalStateException("Unwrapped shell did not preserve design");
                inv.selected=0;
                w.use(player,hit);
                if(w.stage!=BenchWork.Stage.MOUNTED) throw new IllegalStateException("Remount failed");
                inv.selected=2;
                w.start-=22;
            }
            if(i==18) {
                w.use(player,new BlockHitResult(pos.getCenter().add(.25,0,0),Direction.UP,pos,false));
                if(w.stage!=BenchWork.Stage.PAPER) throw new IllegalStateException("Wrong brush side");
            }
            var before=w.stage;
            w.use(player,hit);
            if(before==w.stage) throw new IllegalStateException("Step "+i+" blocked at "+before+" holding "+inv.getSelected());
            if(i==4 || i==12 || i==18) {
                var saved=w.saveWithoutMetadata(level.registryAccess());
                var restored=new BenchWork(pos,w.getBlockState());
                restored.loadWithComponents(saved,level.registryAccess());
                if(restored.stage!=w.stage || restored.design!=k || restored.contents().size()!=(i==4?1:2))
                    throw new IllegalStateException("Recovery failed");
                if(i==4 && restored.contents().getFirst().getCount()!=2) throw new IllegalStateException("Wrong remaining portions");
            }
            if(i==3 || i==4) {
                var step=w.stage;
                w.use(player,hit);
                if(w.stage!=step) throw new IllegalStateException("Skipped gesture");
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
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!Boolean.getBoolean("festival.shot")) return;
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
        if (mc.screen instanceof TitleScreen && ++wait==42) {
            var settings=new LevelSettings("Show",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("Festival"+System.currentTimeMillis(),settings,new WorldOptions(1,false,false),
                a->a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
        }
        if(mc.player==null || mc.getSingleplayerServer()==null) return;
        if(t==0 && mc.screen!=null) return;
        t++;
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
                    "setblock -1 -59 71 japanese_festivals:star_tray","setblock 0 -59 71 japanese_festivals:casing_mold",
                    "setblock 1 -59 71 japanese_festivals:packing_stand","setblock 2 -59 71 japanese_festivals:wrapping_wheel","fill -45 -61 -5 45 -61 7 minecraft:stone"})
                mc.player.connection.sendCommand(command);
        }
        if(t==40 && Boolean.getBoolean("festival.hands")) {
            mc.player.connection.sendCommand("time set midnight");
            t=348+2360+1250;
        }
        if(t==40 && Boolean.getBoolean("festival.followup")) {
            mc.player.connection.sendCommand("time set midnight");
            mc.player.connection.sendCommand("tp @p 0.5 -60 73 180 -35");
            t=348+510+7*185-4;
        }
        if(t==42) Screenshot.grab(mc.gameDirectory,"bench.png",mc.getMainRenderTarget(),System.out::println);
        if(t==45) {
            mc.player.connection.sendCommand("tp @p -0.5 -60 72.34 180 29");
            mc.getSingleplayerServer().execute(()->{
                var player=mc.getSingleplayerServer().overworld().players().getFirst();
                stock(player,7);
                player.inventoryMenu.broadcastChanges();
            });
        }
        int[] times={62,78,94,113,132,147,162, 194,207,226, 256,270,287,304,321, 351,366,385,399,418,440};
        for(int i=0;i<times.length;i++) {
            int until=times[i]-t;
            var pos=STATIONS[station(i)];
            if(until==14 && (i==7 || i==10 || i==15))
                mc.player.connection.sendCommand("tp @p "+(pos.getX()+.5)+" -60 72.34 180 29");
            if(until==4) mc.player.getInventory().selected=SLOTS[i];
            if(until>0 && until<=6) {
                float aimYaw=i==18?168:i==19?192:180;
                mc.player.setYRot(mc.player.getYRot()+(aimYaw-mc.player.getYRot())/until);
            }
            if(until==0) {
                if(mc.hitResult instanceof BlockHitResult actual && actual.getBlockPos().equals(pos))
                    mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,actual);
                else System.out.println("Ray miss "+i+" "+mc.hitResult);
            }
        }
        if(t>=55 && t<=446 && t%6==0)
            Screenshot.grab(mc.gameDirectory,"tools"+t+".png",mc.getMainRenderTarget(),System.out::println);
        if(t<460) return;
        int t=Showcase.t-348;
        if(t==112) {
            mc.getSingleplayerServer().execute(()->{
                var inv=mc.getSingleplayerServer().overworld().players().getFirst().getInventory();
                if(!inv.getItem(0).is(Festivals.SHELLS.get(7).get())) throw new IllegalStateException("Manual craft failed");
                System.out.println("Manual craft OK");
            });
            mc.player.connection.sendCommand("time set midnight");
            mc.player.connection.sendCommand("tp @p 0.5 -60 73 180 -35");
        }
        int offset=t-510;
        int pair=offset/185, frame=offset%185;
        if(t==130 || t==135 || t==143 || t==295 || (offset>=0 && pair<10 && frame<2)) {
            int k=offset>=0?4+pair*2+frame:t==295?2:t==130?3:t==135?0:1;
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
        if(t==211 || t==224 || t==240 || t==290 || t==335 || t==352 || t==365 || t==394 || t==470) Screenshot.grab(mc.gameDirectory,"show"+t+".png",mc.getMainRenderTarget(),System.out::println);
        if(offset>=0 && pair<10 && (frame==67 || frame==78 || frame==84 || frame==91 || frame==102 || frame==114))
            Screenshot.grab(mc.gameDirectory,"pair"+pair+"-"+frame+".png",mc.getMainRenderTarget(),System.out::println);
        int u=t-2360;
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
            mc.player.connection.sendCommand("tp @p 0.5 -60 56 180 12");
            mc.player.connection.sendCommand("item replace entity @p weapon.mainhand with japanese_festivals:senko");
        }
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
        if(java.util.Set.of(92,99,113,321,334,347,569,616,811,850,1112,1140,1380,1432,1466,1610,1750,1854,1920).contains(u))
            Screenshot.grab(mc.gameDirectory,"festival"+u+".png",mc.getMainRenderTarget(),System.out::println);
        if(u>=1960) mc.stop();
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
