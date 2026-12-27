package net.japanesefestivals;

import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.inventory.ContainerLevelAccess;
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
        Item dye=DyeItem.byColor(BenchMenu.TYPES[k].dye);
        inv.setItem(2,new ItemStack(dye));
        inv.setItem(9,new ItemStack(dye));
    }

    static ItemStack craft(ServerPlayer player,ServerLevel level,int k) {
        stock(player,k);
        var inv=player.getInventory();
        var menu=new BenchMenu(0,inv,ContainerLevelAccess.create(level,TABLE));
        var item=Festivals.SHELLS.get(k);
        if(level.getRecipeManager().byKey(item.getId()).isPresent() || !menu.clickMenuButton(player,k))
            throw new IllegalStateException("Unexpected recipe or selection "+k);
        int first=menu.action();
        long now=level.getGameTime();
        if(menu.clickMenuButton(player,first+2) || !menu.clickMenuButton(player,first)
                || menu.clickMenuButton(player,first) || menu.clickMenuButton(player,first+1))
            throw new IllegalStateException("Step order "+k);
        menu.updateWork(now+BenchMenu.duration(0));
        if(!menu.clickMenuButton(player,first+1)) throw new IllegalStateException("Fill "+k);
        menu.updateWork(now+BenchMenu.duration(1));
        var paper=inv.removeItem(0,2);
        if(menu.clickMenuButton(player,first+2) || inv.getItem(1).isEmpty())
            throw new IllegalStateException("Missing materials "+k);
        inv.setItem(0,paper);
        if(!menu.clickMenuButton(player,first+2) || menu.clickMenuButton(player,first+2))
            throw new IllegalStateException("Finish failed "+k);
        menu.updateWork(now+BenchMenu.duration(2)-1);
        if(inv.getItem(0).getCount()!=2) throw new IllegalStateException("Early consumption "+k);
        menu.updateWork(now+BenchMenu.duration(2));
        var result=inv.removeItem(0,1);
        if(!result.is(item.get()) || !inv.isEmpty()) throw new IllegalStateException("Incorrect output "+k);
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
        if(t==45) mc.getSingleplayerServer().execute(()->{
            var level=mc.getSingleplayerServer().overworld();
            var player=level.players().getFirst();
            stock(player,7);
            Festivals.BENCH.get().useWithoutItem(level.getBlockState(TABLE),level,TABLE,player,null);
        });
        if(mc.player.containerMenu instanceof BenchMenu bench) {
            if(t==55) mc.gameMode.handleInventoryButtonClick(bench.containerId,7);
            if(t==69 || t==110 || t==169) mc.gameMode.handleInventoryButtonClick(bench.containerId,bench.action());
            if(t>=60 && t<=232)
                Screenshot.grab(mc.gameDirectory,"craft"+t+".png",mc.getMainRenderTarget(),System.out::println);
            if(t==233) mc.player.closeContainer();
        }
        if(t==240) Screenshot.grab(mc.gameDirectory,"bench-finished.png",mc.getMainRenderTarget(),System.out::println);
        if(t<246) return;
        int t=Showcase.t-134;
        if(t==112) {
            mc.getSingleplayerServer().execute(()->{
                var inv=mc.getSingleplayerServer().overworld().players().getFirst().getInventory();
                if(!inv.getItem(0).is(Festivals.SHELLS.get(7).get())) throw new IllegalStateException("GUI craft failed");
                System.out.println("GUI craft OK");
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
