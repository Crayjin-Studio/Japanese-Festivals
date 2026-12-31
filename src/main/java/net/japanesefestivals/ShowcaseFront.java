package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;

/** Holds things up against burning fireworks. Whatever is in the hand has to stay in front of them. Development only. */
final class ShowcaseFront {
    /** With First Person Model the hands are seen from above, without it always. */
    private static final boolean BODY=!System.getProperty("festival.mark","").contains("hand");
    private static List<Item> things() {
        return List.of(Items.DIAMOND_SWORD,Items.SHIELD,Items.RED_BANNER,Items.STONE,Items.TRIDENT,Items.WHITE_STAINED_GLASS,Festivals.SHELLS.get(0).get(),Festivals.NOVELTIES.get(Novelty.Type.SUSUKI.ordinal()).get(),Fair.item("takoyaki"));
    }
    static void tick(Minecraft mc,int k) {
        var things=things();
        if(k==1) {
            if(System.getProperty("festival.shaders")!=null) ShowcaseShaders.use(System.getProperty("festival.shaders"));
            mc.options.hideGui=false;
            for(String c:new String[]{"time set midnight","gamerule doDaylightCycle false","weather clear","gamemode survival @p",BODY?"setblock 0 -41 0 stone":"time set midnight",BODY?"tp @p 0.5 -40 0.3 180 44":"tp @p 0.5 -60 0.5 180 -8"}) mc.player.connection.sendCommand(c);
        }
        int i=(k-30)/34,at=(k-30)%34;
        if(k<30) return;
        if(i>=things.size()) { mc.stop();return; }
        if(at==0) {
            mc.getSingleplayerServer().execute(()->{
                var p=mc.getSingleplayerServer().overworld().players().getFirst();
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(things.get(i)));
                p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(things.get(i)));
            });
            // A wall of low fire that never stops, right behind the hands
            for(int x=-12;x<=12;x+=4) for(int n=0;n<2;n++) Festivals.receive.accept(new Festivals.Shot(new BlockPos(x,-61,BODY?-14:-12),-1-Novelty.Type.CRACKLE_FLOWERS.ordinal(),x+n,n*8,0,0,net.minecraft.core.Direction.NORTH.get2DDataValue()));
            mc.gui.getChat().clearMessages(true);mc.getToasts().clear();
        }
        if(at==32) Screenshot.grab(mc.gameDirectory,"front-"+System.getProperty("festival.mark","")+i+".png",mc.getMainRenderTarget(),t->System.out.println("Front OK "+i));
    }
}
