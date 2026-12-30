package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.japanesefestivals.Salvo.*;

/** Starmine battery: the settings screen with real clicks, limits, saving and the rate that arrives on the client. Development only. */
final class ShowcaseSalvo {
    private static final BlockPos HUB=new BlockPos(0,-60,2);
    private static void check(boolean ok,String what) { if(!ok) throw new IllegalStateException("Salvo "+what);System.out.println("Salvo OK "+what); }
    private static void shoot(Minecraft mc,String name) { Screenshot.grab(mc.gameDirectory,"salvo-"+name+".png",mc.getMainRenderTarget(),System.out::println); }
    private static BlockHitResult hit() { return new BlockHitResult(HUB.getCenter(),Direction.UP,HUB,false); }
    private static Magazine client(Minecraft mc) { return (Magazine)mc.level.getBlockEntity(HUB); }
    private static net.minecraft.client.gui.components.AbstractWidget widget(Minecraft mc,int child) {
        return (net.minecraft.client.gui.components.AbstractWidget)mc.screen.children().get(child);
    }
    private static void click(Minecraft mc,int child,double at) {
        var w=widget(mc,child);
        double x=w.getX()+w.getWidth()*at,y=w.getY()+9;
        mc.screen.mouseClicked(x,y,0);
        mc.screen.mouseReleased(x,y,0);
    }
    private static void hold(Minecraft mc,int shell,int n) {
        mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().players().getFirst()
            .setItemInHand(InteractionHand.MAIN_HAND,n==0?ItemStack.EMPTY:new ItemStack(Festivals.SHELLS.get(shell).get(),n)));
    }
    private static List<Long> starts() { return Sky.shells.stream().map(b->b.start).toList(); }
    private static boolean spaced(int n,int gap) {
        var s=starts();
        for(int i=1;i<s.size();i++) if(s.get(i)-s.get(i-1)!=gap) return false;
        return s.size()==n;
    }

    static void tick(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        if(k==1) for(String c:new String[]{"time set midnight","weather clear","gamemode survival @p","clear @p","tp @p 0.5 -60 4.6 180 35"}) mc.player.connection.sendCommand(c);
        if(k==20) server.execute(()->server.overworld().setBlockAndUpdate(HUB,Festivals.SALVO.get().defaultBlockState()));
        if(k==24) {
            // Shells of one size leave as they did before the rate could be set.
            int[][] before={{0,15,30,45,60},{0,4,8,12,16},{0,2,4,6,8},{0,10,20,30,40},{0,0,0,0,0},{0,0,0,0,7}};
            for(var m:Mode.values()) check(Arrays.equals(Salvo.beats(m,m.start,Collections.nCopies(5,1)).stream().mapToInt(Beat::delay).toArray(),before[m.ordinal()]),"usual rate "+m);
            check(Salvo.beats(Mode.SYNC,6,List.of(1,33,65,193)).stream().mapToInt(Beat::delay).toArray()[3]==18,"staggered breaks");
            mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit());
        }
        if(k==27) check(mc.screen instanceof SalvoScreen,"empty battery opens settings");
        if(k==70) { shoot(mc,"sample");mc.screen.onClose(); }
        if(k==71) hold(mc,1,6);
        if(k>=76 && k<82) mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit());
        if(k==86) {
            check(client(mc).loads.size()==6 && mc.player.getMainHandItem().isEmpty(),"load and sync");
            mc.options.keyShift.setDown(true);
            mc.player.setShiftKeyDown(true);
        }
        if(k==89) mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit());
        if(k==90) mc.options.keyShift.setDown(false);
        if(k==93) {
            check(mc.screen instanceof SalvoScreen && client(mc).loads.size()==6,"sneaking opens settings and fires nothing");
            click(mc,2,.9);
        }
        if(k==98) { check(client(mc).gaps[0]>85,"drag "+client(mc).gaps[0]);click(mc,1,.5); }
        if(k==103) {
            check(client(mc).gaps[0]==15,"back to default");
            for(int i=0;i<12;i++) { var w=widget(mc,2);mc.screen.mouseScrolled(w.getX()+9,w.getY()+9,0,-1); }
        }
        if(k==108) { check(client(mc).gaps[0]==3,"wheel");click(mc,0,.5); }
        if(k==113) { check(client(mc).mode==Mode.WIDE && client(mc).gap()==4,"patterns keep their own rate");for(int i=0;i<3;i++) click(mc,0,.5); }
        if(k==118) { check(client(mc).mode==Mode.SYNC,"pattern");for(int i=0;i<8;i++) { var w=widget(mc,2);mc.screen.mouseScrolled(w.getX()+9,w.getY()+9,0,1); } }
        if(k==185) { shoot(mc,"breaks");click(mc,0,.5); }
        if(k==265) { shoot(mc,"finale");click(mc,0,.5); }
        if(k==290) { shoot(mc,"rapid");check(client(mc).mode==Mode.RUN && client(mc).gap()==3,"round trip");click(mc,3,.5); }
        if(k==295) {
            check(client(mc).loads.isEmpty() && mc.player.getInventory().countItem(Festivals.SHELLS.get(1).get())==6,"unload returns the shells");
            mc.screen.onClose();
        }
        if(k==298) server.execute(()->{
            var level=server.overworld();
            var p=level.players().getFirst();
            var m=(Magazine)level.getBlockEntity(HUB);
            var copy=new Magazine(HUB,m.getBlockState());
            copy.loadWithComponents(m.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
            check(Arrays.equals(copy.gaps,m.gaps) && copy.mode==m.mode && copy.gap()==3,"save");
            // A battery from an older version has no rates.
            var old=new CompoundTag();
            old.putInt("Mode",5);
            old.putIntArray("Loads",new int[]{1,2});
            copy.loadWithComponents(old,level.registryAccess());
            check(copy.gap()==7 && copy.loads.size()==2,"battery from an older version");
            check(Arrays.equals(Salvo.gaps(new int[]{-5,900}),new int[]{0,100,2,10,0,7}),"limits");
            p.teleportTo(0,-60,40);
            Salvo.tune(p,new Tune(HUB,Tune.Action.SET,Mode.FAN,Salvo.gaps(new int[0])));
            check(m.mode==Mode.RUN && m.gap()==3,"too far away");
            for(int i=0;i<6;i++) m.loads.add(1);
            level.setBlockAndUpdate(HUB.west(),net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
            check(m.loads.isEmpty(),"redstone");
        });
        if(k==304) { check(spaced(6,3),"rapid shells arrive 3 ticks apart "+starts());Sky.shells.clear(); }
        if(k==305) server.execute(()->{
            // Five slow batteries keep 60 shells waiting.
            var level=server.overworld();
            for(int i=0;i<5;i++) {
                var pos=HUB.offset(i*8-16,0,-20);
                level.setBlockAndUpdate(pos,Festivals.SALVO.get().defaultBlockState());
                var m=(Magazine)level.getBlockEntity(pos);
                m.gaps[0]=100;
                for(int n=0;n<12;n++) m.loads.add(1);
                if(!m.fire(level)) throw new IllegalStateException("Fire");
            }
        });
        if(k==312) {
            var s=starts();
            check(s.size()==60 && Collections.max(s)-Collections.min(s)==1100,"slow shells wait their turn "+s.size());
            Sky.shells.clear();
            hold(mc,1,0);
            mc.player.connection.sendCommand("tp @p 0.5 -60 70 180 -28");
            mc.options.hideGui=true;
        }
        int f=(k-320)%130,which=(k-320)/130;
        if(k<320) return;
        if(which>1) { mc.stop();return; }
        if(f==0) server.execute(()->{
            var level=server.overworld();
            level.removeBlock(HUB.west(),false);
            var m=(Magazine)level.getBlockEntity(HUB);
            m.mode=Mode.WIDE;
            m.gaps[1]=which==0?2:12;
            for(int i=0;i<9;i++) m.loads.add(i%3==0?3:i%3==1?1:8);
            if(!m.fire(level)) throw new IllegalStateException("Fire");
        });
        if(f==74 || f==100) shoot(mc,(which==0?"fast":"slow")+f);
        if(f==129) Sky.shells.clear();
    }
}
