package net.japanesefestivals;

import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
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
        t++;
        if(t==20) {
            mc.options.hideGui=true;
            for(String command:new String[]{"time set midnight","weather clear","tp @p 0 -60 74 180 -35","fill -45 -61 -5 45 -61 7 minecraft:stone"})
                mc.player.connection.sendCommand(command);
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
                var item=Festivals.SHELLS.get(k);
                var crafted=level.getRecipeManager().byKey(item.getId()).orElseThrow().value()
                        .getResultItem(level.registryAccess()).copy();
                if (!crafted.is(item.get())) throw new IllegalStateException("Wrong shell recipe "+k);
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
