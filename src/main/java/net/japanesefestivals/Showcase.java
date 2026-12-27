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
    static final BlockPos TABLE=new BlockPos(0,-60,71);

    static void stock(ServerPlayer player,int k) {
        var inv=player.getInventory();
        inv.clearContent();
        inv.setItem(0,new ItemStack(Items.PAPER,2));
        inv.setItem(1,new ItemStack(Items.GUNPOWDER));
        Item dye=DyeItem.byColor(BenchWork.TYPES[k].dye);
        inv.setItem(2,new ItemStack(dye));
        inv.setItem(9,new ItemStack(dye));
    }

    static BlockHitResult aim(int count) {
        boolean left=count<=3 || count==5 || count==7 || count==10;
        return new BlockHitResult(TABLE.getCenter().add(left?-.23:.23,.5,.07),Direction.UP,TABLE,false);
    }

    static ItemStack craft(ServerPlayer player,ServerLevel level,int k) {
        stock(player,k);
        var inv=player.getInventory();
        var w=(BenchWork)level.getBlockEntity(TABLE);
        player.setYRot(180);
        inv.selected=2;
        w.use(player,aim(0));
        inv.selected=3;
        w.start-=20;
        w.use(player,aim(4));
        if(w.count!=1) throw new IllegalStateException("Wrong side accepted");
        for(int i=1;i<=12;i++) {
            w.start-=20;
            if(i==12) {
                var paper=inv.removeItem(0,2);
                w.use(player,aim(i));
                if(w.count!=12 || inv.getItem(1).isEmpty()) throw new IllegalStateException("Early consumption");
                inv.setItem(0,paper);
            }
            w.use(player,aim(i));
            if(i<12) {
                w.use(player,aim(i+1));
                if(w.count!=i+1) throw new IllegalStateException("Incorrect work step "+i);
            }
        }
        var result=inv.removeItem(0,1);
        if(!result.is(Festivals.SHELLS.get(k).get()) || !inv.isEmpty() || w.count!=0)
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
            for(String command:new String[]{"time set noon","weather clear","gamemode survival @p","tp @p 1.5 -60 73.5 153.435 27",
                    "fill -3 -61 68 3 -61 76 minecraft:spruce_planks","setblock 0 -60 71 japanese_festivals:firework_bench","fill -45 -61 -5 45 -61 7 minecraft:stone"})
                mc.player.connection.sendCommand(command);
        }
        if(t==42) Screenshot.grab(mc.gameDirectory,"bench.png",mc.getMainRenderTarget(),System.out::println);
        if(t==45) {
            mc.player.connection.sendCommand("tp @p 0.5 -60 72.34 180 33");
            mc.getSingleplayerServer().execute(()->{
                var player=mc.getSingleplayerServer().overworld().players().getFirst();
                stock(player,7);
                player.inventoryMenu.broadcastChanges();
            });
        }
        if(t==52) mc.player.getInventory().selected=2;
        if(t==68) mc.player.getInventory().selected=3;
        int[] times={62,77,97,117,132,150,165,183,198,218,238,258,284};
        for(int i=0;i<times.length;i++) {
            int until=times[i]-t;
            if(until>0 && until<=6) {
                float aimYaw=i==0 || i==9 || i==12?180:aim(i).getLocation().x<.5?169:191;
                mc.player.setYRot(mc.player.getYRot()+(aimYaw-mc.player.getYRot())/until);
            }
            if(until==0 && mc.hitResult instanceof BlockHitResult actual && actual.getBlockPos().equals(TABLE))
                mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,actual);
        }
        if(t>=65 && t<=287)
            Screenshot.grab(mc.gameDirectory,"hands"+t+".png",mc.getMainRenderTarget(),System.out::println);
        if(t<302) return;
        int t=Showcase.t-190;
        if(t==112) {
            mc.getSingleplayerServer().execute(()->{
                var inv=mc.getSingleplayerServer().overworld().players().getFirst().getInventory();
                if(!inv.getItem(0).is(Festivals.SHELLS.get(7).get())) throw new IllegalStateException("Manual craft failed");
                System.out.println("Manual craft OK");
            });
            mc.player.connection.sendCommand("time set midnight");
            mc.player.connection.sendCommand("tp @p 0 -60 74 180 -35");
        }
        int offset=t-510;
        int pair=offset/185, frame=offset%185;
        if(t==130 || t==135 || t==143 || t==295 || (offset>=0 && pair<3 && frame<2)) {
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
        if(offset>=0 && pair<3 && (frame==67 || frame==78 || frame==84 || frame==91 || frame==102 || frame==114))
            Screenshot.grab(mc.gameDirectory,"pair"+pair+"-"+frame+".png",mc.getMainRenderTarget(),System.out::println);
        if(t>=1020) mc.stop();
    }
}
