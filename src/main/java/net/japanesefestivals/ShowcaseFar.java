package net.japanesefestivals;

import java.util.ArrayList;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;

/** The same shells and the same battery from 150 up to 2500 blocks away, with a render distance of eight chunks. Development only. */
final class ShowcaseFar {
    private static final int[] AWAY={150,350,600,1000,1600,2500};
    static void tick(Minecraft mc,int k) {
        if(k==1) {
            mc.options.hideGui=true;
            mc.options.renderDistance().set(8);
            for(String c:new String[]{"time set midnight","gamerule doDaylightCycle false","weather clear","gamemode spectator @p","tp @p 0.5 -40 0.5 180 -8"}) mc.player.connection.sendCommand(c);
        }
        int n=(k-40)/150,at=(k-40)%150;
        if(k<40) return;
        if(n>=AWAY.length) { mc.stop();return; }
        int d=AWAY[n];
        if(at==0) {
            Sky.shells.clear();Smoke.clear();
            mc.player.connection.sendCommand("tp @p 0.5 -40 0.5 180 "+(d<200?-32:d<400?-16:-6));
            for(int i=0;i<2;i++) Festivals.receive.accept(new Festivals.Shot(new BlockPos((i==0?-1:1)*(d<200?55:110),-61,-d),(i==0?1:12)+32*Caliber.TEN.ordinal(),7+i));
        }
        if(at==45) {
            var loads=new ArrayList<Integer>();
            for(int i=0;i<Salvo.LIMIT;i++) loads.add(i%3+32*Caliber.FIVE.ordinal());
            int j=0;
            for(var beat:Salvo.beats(Salvo.Mode.WIDE,2,loads)) Festivals.receive.accept(new Festivals.Shot(new BlockPos(beat.station(),-61,-d),loads.get(j++),beat.delay()+5L,beat.delay(),beat.offset(),0,0));
        }
        if(at==92 || at==128) Screenshot.grab(mc.gameDirectory,"far-%04d-%s.png".formatted(d,at==92?"a":"b"),mc.getMainRenderTarget(),System.out::println);
    }
}
