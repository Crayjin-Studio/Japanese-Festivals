package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.japanesefestivals.FanStand.*;

/** Fan stand: loading, the settings screen with real clicks, limits, saving, redstone, then one photographed show per case. Development only. */
final class ShowcaseStand {
    private static final BlockPos HUB=new BlockPos(0,-60,2);
    private static final int[][] CASES={
        {0,0,0,90,7,28,100,2,40,1},{0,0,0,120,13,34,100,1,40,4},{90,45,0,60,7,34,100,2,40,2},
        {0,0,-45,40,5,30,60,3,40,3},{0,0,0,100,9,20,180,1,30,5},{330,30,0,0,3,40,150,4,30,0}};
    private static final Novelty.Type[] TYPES={Novelty.Type.TIGER_TAIL,Novelty.Type.CRACKLE_FLOWERS,Novelty.Type.STAR_BOUQUET};
    private static void check(boolean ok,String what) { if(!ok) throw new IllegalStateException("Stand "+what);System.out.println("Stand OK "+what); }
    private static void shoot(Minecraft mc,String name) { Screenshot.grab(mc.gameDirectory,"stand-"+name+".png",mc.getMainRenderTarget(),System.out::println); }
    private static BlockHitResult hit(BlockPos pos) { return new BlockHitResult(pos.getCenter(),Direction.UP,pos,false); }
    private static Stand client(Minecraft mc) { return (Stand)mc.level.getBlockEntity(HUB); }

    static void tick(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        if(k==1) for(String c:new String[]{"time set midnight","weather clear","gamemode survival @p","clear @p","tp @p 0.5 -60 4.6 180 35"}) mc.player.connection.sendCommand(c);
        if(k==20) server.execute(()->{
            var level=server.overworld();
            var p=level.players().getFirst();
            level.setBlockAndUpdate(HUB,Festivals.STAND.get().defaultBlockState());
            Festivals.STAND.get().setPlacedBy(level,HUB,level.getBlockState(HUB),p,ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Festivals.NOVELTIES.get(Novelty.Type.TIGER_TAIL.ordinal()).get(),10));
        });
        // From here on the client acts as a player would.
        if(k==30) mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit(HUB));
        // Two more for the picture, aimed differently.
        if(k==31) server.execute(()->{
            int[][] dials={{45,20,0,0,3,40},{0,0,35,60,11,28}};
            for(int i=0;i<2;i++) {
                var pos=HUB.east(i==0?-2:2);
                server.overworld().setBlockAndUpdate(pos,Festivals.STAND.get().defaultBlockState());
                var stand=(Stand)server.overworld().getBlockEntity(pos);
                stand.dials=Dial.fit(dials[i]);
                stand.add(i==0?Novelty.Type.CRACKLE_FLOWERS:Novelty.Type.STAR_BOUQUET,1);
            }
            server.overworld().setDayTime(1000);
        });
        if(k==37) { mc.options.hideGui=true; }
        if(k==39) { shoot(mc,"three");mc.options.hideGui=false; }
        if(k==41) server.execute(()->{
            for(int i=-2;i<3;i+=4) { ((Stand)server.overworld().getBlockEntity(HUB.east(i))).loads.clear();server.overworld().removeBlock(HUB.east(i),false); }
            server.overworld().setDayTime(18000);
        });
        if(k==40) {
            check(client(mc).loads.size()==10 && mc.player.getMainHandItem().isEmpty(),"load and sync");
            check(Dial.BEARING.of(client(mc).dials)==0,"faces north like the player");
            shoot(mc,"block");
            mc.player.setShiftKeyDown(true);
            mc.options.keyShift.setDown(true);
        }
        if(k==43) mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit(HUB));
        if(k==44) mc.options.keyShift.setDown(false);
        if(k==46) check(mc.screen instanceof StandScreen && client(mc).loads.size()==10,"settings open");
        if(k==74) shoot(mc,"screen");
        if(k==75) {
            // Drag the spread to its end, click the order once, turn the wheel over the tubes.
            click(mc,3,.999);click(mc,5,.5);
            var tubes=(net.minecraft.client.gui.components.AbstractWidget)mc.screen.children().get(4);
            for(int i=0;i<4;i++) mc.screen.mouseScrolled(tubes.getX()+9,tubes.getY()+9,0,1);
        }
        if(k==90) {
            shoot(mc,"changed");
            var d=client(mc).dials;
            check(Dial.WIDTH.of(d)==120 && Dial.TURN.of(d)==2 && Dial.TUBES.of(d)==11,"screen to server and back "+Arrays.toString(d));
            click(mc,11,.5);
        }
        if(k==96) { check(client(mc).loads.isEmpty(),"unload");mc.screen.onClose(); }
        if(k==100) server.execute(()->{
            var level=server.overworld();
            var p=level.players().getFirst();
            check(p.getInventory().countItem(Festivals.NOVELTIES.get(Novelty.Type.TIGER_TAIL.ordinal()).get())==10,"pieces returned");
            var stand=(Stand)level.getBlockEntity(HUB);
            FanStand.tune(p,new Tune(HUB,Tune.Action.SET,Dial.fit(new int[]{-20,900,-900,33,99,0,1000,-5,3,77})));
            check(Arrays.equals(stand.dials,new int[]{345,60,-60,35,13,8,200,0,10,6}),"limits "+Arrays.toString(stand.dials));
            var before=stand.dials;
            p.teleportTo(0,-60,40);
            FanStand.tune(p,new Tune(HUB,Tune.Action.SET,Dial.fit(new int[0])));
            check(Arrays.equals(stand.dials,before),"too far away");
            p.setGameMode(GameType.SPECTATOR);
            var next=HUB.east();
            level.setBlockAndUpdate(next,Festivals.STAND.get().defaultBlockState());
            Festivals.STAND.get().setPlacedBy(level,next,level.getBlockState(next),p,ItemStack.EMPTY);
            var other=(Stand)level.getBlockEntity(next);
            check(Arrays.equals(other.dials,before),"neighbour copies");
            check(stand.add(Novelty.Type.CRACKLE_FLOWERS,20)==16 && other.add(Novelty.Type.STAR_BOUQUET,3)==3,"capacity");
            var copy=new Stand(HUB,stand.getBlockState());
            copy.loadWithComponents(stand.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
            check(copy.loads.equals(stand.loads) && Arrays.equals(copy.dials,stand.dials),"save");
            level.setBlockAndUpdate(HUB.above(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(next.above(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            check(!FanStand.fire(level,HUB) && stand.loads.size()==16,"covered");
            level.removeBlock(HUB.above(),false);
            level.removeBlock(next.above(),false);
            level.setBlockAndUpdate(HUB.west(),net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
            check(stand.loads.isEmpty() && other.loads.isEmpty(),"redstone and neighbours");
            level.removeBlock(HUB.west(),false);
            level.setBlockAndUpdate(HUB.west(),Festivals.SALVO.get().defaultBlockState());
            var battery=(Salvo.Magazine)level.getBlockEntity(HUB.west());
            battery.loads.add(3);
            stand.add(Novelty.Type.TIGER_TAIL,1);
            check(battery.fire(level) && stand.loads.isEmpty(),"lit by a starmine battery");
            level.removeBlock(HUB.west(),false);
            level.removeBlock(next,false);
        });
        if(k==112) {
            check(SparkShow.active.size()==20 && SparkShow.active.getLast().aim!=null,"shots arrive "+SparkShow.active.size());
            for(int i=0;i<Dial.values().length;i++) for(var type:TYPES) for(int v:new int[]{Dial.values()[i].min,Dial.values()[i].max}) {
                var d=Dial.fit(new int[0]);
                d[i]=v;
                var show=new SparkShow(new Festivals.Shot(HUB,-1-type.ordinal(),i,0,0,0,0,d),0);
                if(show.duration<=0 || show.duration>800) throw new IllegalStateException("Duration "+show.duration);
            }
            System.out.println("Stand OK every extreme");
            mc.options.hideGui=true;
        }
        int length=110,which=(k-120)/length,f=(k-120)%length;
        if(k<120) return;
        if(which>=CASES.length) { mc.stop();return; }
        if(f==0) {
            SparkShow.clear();
            mc.player.connection.sendCommand("tp @p 0.5 -59 44 180 -14");
            server.execute(()->{
                var level=server.overworld();
                for(int i=0;i<TYPES.length;i++) {
                    var pos=HUB.offset((i-1)*(which==0 || which==1?0:24),0,0);
                    if(which<2 && i>0) break;
                    level.setBlockAndUpdate(pos,Festivals.STAND.get().defaultBlockState());
                    var stand=(Stand)level.getBlockEntity(pos);
                    stand.dials=Dial.fit(CASES[which]);
                    stand.changed();
                    stand.add(which==1?Novelty.Type.CRACKLE_FLOWERS:TYPES[i],2);
                    if(!FanStand.fire(level,pos)) throw new IllegalStateException("Fire");
                }
            });
        }
        if(Set.of(8,14,20,27,35,50,75,100).contains(f)) shoot(mc,which+"-"+String.format("%03d",f));
    }
    private static void click(Minecraft mc,int child,double at) {
        var w=(net.minecraft.client.gui.components.AbstractWidget)mc.screen.children().get(child);
        double x=w.getX()+w.getWidth()*at,y=w.getY()+9;
        mc.screen.mouseClicked(x,y,0);
        mc.screen.mouseReleased(x,y,0);
    }
}
