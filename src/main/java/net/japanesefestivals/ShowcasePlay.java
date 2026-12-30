package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.*;

/** Cooks every dish, plays both games, hires villagers and fires a launcher in a place nobody has loaded. Development only. */
final class ShowcasePlay {
    private static void verify(boolean ok,String what) { System.out.println((ok?"Play test OK ":"Play test failed: ")+what); }
    private static final Map<Villager,String> hopefuls=new LinkedHashMap<>();
    private static final BlockPos KITCHEN=new BlockPos(0,-60,0),TANK=new BlockPos(4,-60,0),SHELF=new BlockPos(0,-60,20),FAR=new BlockPos(1600,-60,0);
    private static BlockHitResult top(BlockPos p) { return new BlockHitResult(p.getCenter(),Direction.UP,p,false); }
    private static int wait,dish,far,served;

    private static void cook(ServerPlayer p,ServerLevel l) {
        if(dish>=5) return;
        var kind=Cooker.Dish.values()[dish];
        var block=(Cooker)Fair.block(kind.block);
        if(!l.getBlockState(KITCHEN).is(block)) { l.setBlockAndUpdate(KITCHEN,block.defaultBlockState());p.getInventory().clearContent(); }
        BlockState s=l.getBlockState(KITCHEN);
        var step=kind.steps.get(Math.min(s.getValue(Cooker.STEP),kind.steps.size()-1));
        if(step instanceof Cooker.Step.Wait) return;
        if(step instanceof Cooker.Step.Add a) {
            var in=new ItemStack(a.items().getFirst().get());
            p.setItemInHand(InteractionHand.MAIN_HAND,in);
            s.useItemOn(in,l,p,InteractionHand.MAIN_HAND,top(KITCHEN));
        } else s.useWithoutItem(l,p,top(KITCHEN));
        var food=kind.result(0);
        if(p.getInventory().countItem(food.getItem())==food.getCount()) {
            verify(food.getCount()==2 && l.getBlockState(KITCHEN).getValue(Cooker.STEP)==0,"cooked "+food);
            dish++;
        }
    }

    static void tick(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        if(k==1) {
            Festivals.receive=((java.util.function.Consumer<Festivals.Shot>)s->{ if(s.pos().distManhattan(FAR)<20) far++; }).andThen(Festivals.receive);
            for(String c:new String[]{"time set 2000","gamerule doDaylightCycle false","gamerule doMobSpawning false","weather clear","gamemode survival @p","tp @p 0.5 -60 3.5 180 20"}) mc.player.connection.sendCommand(c);
            server.execute(()->{
                var l=server.overworld();
                for(int x=0;x<3;x++) for(int z=0;z<2;z++) {
                    var p=TANK.offset(x,0,z);
                    l.setBlockAndUpdate(p,((Goldfish.Tank)Fair.block("goldfish_tank")).join(Fair.block("goldfish_tank").defaultBlockState(),l,p));
                }
                verify(l.getBlockState(TANK).getValue(Goldfish.Tank.OPEN.get(Direction.EAST)) && !l.getBlockState(TANK).getValue(Goldfish.Tank.OPEN.get(Direction.WEST)),"tanks join");
                l.setBlockAndUpdate(SHELF,Fair.block("prize_shelf").defaultBlockState());
                var prizes=(Gallery.Prizes)l.getBlockEntity(SHELF);
                prizes.stock=true;
                l.scheduleTick(SHELF,l.getBlockState(SHELF).getBlock(),1);
                l.setBlockAndUpdate(FAR,Festivals.MORTAR.get().defaultBlockState());
                int i=0;
                for(var job:Fair.JOB.keySet()) {
                    var at=new BlockPos(-30+8*i++,-60,-30);
                    // A room each, so that nobody takes the job of a neighbour.
                    for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) for(int y=0;y<3;y++) if(Math.abs(x)==2 || Math.abs(z)==2) l.setBlock(at.offset(x,y,z),net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(),2);
                    l.setBlockAndUpdate(at,Fair.SITE.get(job).get().defaultBlockState());
                    var who=EntityType.VILLAGER.create(l);
                    who.moveTo(at.getX()+1.5,-60,at.getZ()+.5);
                    l.addFreshEntity(who);
                    hopefuls.put(who,job);
                    for(int level=1;level<=5;level++) {
                        var test=EntityType.VILLAGER.create(l);
                        test.setVillagerData(new VillagerData(VillagerType.PLAINS,Fair.JOB.get(job).get(),level));
                        MerchantOffers offers=test.getOffers();
                        if(offers.stream().anyMatch(o->o.getResult().getCount()>o.getResult().getMaxStackSize())) verify(false,"stack "+job);
                        if(offers.isEmpty()) verify(false,"offers "+job+" "+level);
                        offers.forEach(o->{ if(o.getResult().isEmpty() || o.getCostA().isEmpty()) verify(false,"empty offer "+job); });
                    }
                }
                var r=l.random;
                for(var table:List.of(Gallery.PRIZES,Venue.STORES)) {
                    var found=server.reloadableRegistries().getLootTable(table).getRandomItems(new LootParams.Builder(l).create(LootContextParamSets.EMPTY),5);
                    verify(!found.isEmpty(),"loot "+table.location()+" "+found);
                }
            });
        }
        if(k==22) server.execute(()->{
            var l=server.overworld();
            var p=l.players().getFirst();
            var at=new BlockPos(-6,-60,0);
            for(var name:List.of("takoyaki","ramune","shaved_ice_blue")) {
                var stack=new ItemStack(Fair.item(name),2);
                p.setItemInHand(InteractionHand.OFF_HAND,stack);
                p.getFoodData().setFoodLevel(4);
                var c=new UseOnContext(l,p,InteractionHand.OFF_HAND,stack,new BlockHitResult(at.below().getCenter().add(0,.5,0),Direction.UP,at.below(),false));
                p.setShiftKeyDown(false);
                verify(!stack.useOn(c).consumesAction() && l.getBlockState(at).isAir(),name+" stays in the hand without sneaking");
                p.setShiftKeyDown(true);
                verify(stack.useOn(c).consumesAction() && stack.getCount()==1 && l.getBlockState(at).is(Fair.block(name)),name+" set down");
                p.setShiftKeyDown(false);
                for(int i=0;i<3;i++) l.getBlockState(at).useWithoutItem(l,p,top(at));
                int gain=p.getFoodData().getFoodLevel()-4;
                verify(l.getBlockState(at).isAir() && gain==stack.getFoodProperties(p).nutrition(),name+" eaten in three helpings, food +"+gain);
            }
            p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        });
        if(k>30 && k%4==0) server.execute(()->cook(server.overworld().players().getFirst(),server.overworld()));
        if(k==30) server.execute(()->{
            var l=server.overworld();
            var p=l.players().getFirst();
            var prizes=(Gallery.Prizes)l.getBlockEntity(SHELF);
            verify(prizes.items.stream().noneMatch(ItemStack::isEmpty),"prizes stand "+prizes.items);
            // Paper scoop above a fish that swims now.
            var poi=new ItemStack(Fair.item("poi"));
            int caught=0,torn=0;
            for(int n=0;n<40;n++) {
                int fish=n%Goldfish.FISH;
                var cell=TANK.offset(n%3,0,n/3%2);
                if(!((Goldfish.Water)l.getBlockEntity(cell)).here(fish,l.getGameTime())) continue;
                var s=Goldfish.swim(cell,fish,l.getGameTime());
                p.moveTo(cell.getX()+s.x(),-60,cell.getZ()+s.z()+1.1,180,(float)Math.toDegrees(Math.atan2(1.62-.5,1.1)));
                if(poi.isEmpty()) { torn++;poi=new ItemStack(Fair.item("poi")); }
                p.setItemInHand(InteractionHand.OFF_HAND,poi);
                int before=p.getInventory().items.stream().filter(i->BuiltIn(i).startsWith("goldfish_")).mapToInt(ItemStack::getCount).sum();
                poi.getItem().releaseUsing(poi,l,p,72000-20);
                if(p.getInventory().items.stream().filter(i->BuiltIn(i).startsWith("goldfish_")).mapToInt(ItemStack::getCount).sum()>before) caught++;
            }
            p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            verify(caught>10 && torn>3,"goldfish caught "+caught+" papers torn "+torn);
            // Igniter with a launcher that is loaded only to be loaded with a shell.
            var remote=new ItemStack(Fair.item("remote_igniter"));
            p.setItemInHand(InteractionHand.MAIN_HAND,remote);
            p.setShiftKeyDown(true);
            var shell=Caliber.shell(3);
            var state=l.getBlockState(FAR);
            verify(state.useItemOn(shell,l,p,InteractionHand.MAIN_HAND,top(FAR)).consumesAction(),"far mortar loaded");
            remote.useOn(new UseOnContext(l,p,InteractionHand.MAIN_HAND,remote,top(FAR)));
            p.setShiftKeyDown(false);
            p.moveTo(.5,-60,3.5,180,20);
            served=0;
        });
        if(k==200) server.execute(()->{
            var l=server.overworld();
            verify(!l.isLoaded(FAR),"far mortar is not loaded any more");
            var remote=new ItemStack(Fair.item("remote_igniter"));
            var p=l.players().getFirst();
            var tag=new net.minecraft.nbt.CompoundTag();
            tag.putString("World",l.dimension().location().toString());
            tag.putLongArray("Links",new long[]{FAR.asLong()});
            remote.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));
            p.setItemInHand(InteractionHand.OFF_HAND,remote);
            remote.use(l,p,InteractionHand.OFF_HAND);
        });
        // One cork every second at the head of the same prize.
        if(k>60 && k<200 && k%20==0) server.execute(()->{
            var l=server.overworld();
            var prizes=(Gallery.Prizes)l.getBlockEntity(SHELF);
            int slot=0;
            while(slot<5 && prizes.items.get(slot).isEmpty()) slot++;
            var goal=prizes.box(slot).getCenter().add(0,.12,0);
            var cork=new Gallery.Cork(l,l.players().getFirst());
            cork.setPos(goal.add(0,.1,-4));
            cork.setDeltaMovement(goal.subtract(cork.position()).normalize().scale(1.7));
            l.addFreshEntity(cork);
        });
        if(k==205) server.execute(()->{
            var prizes=(Gallery.Prizes)server.overworld().getBlockEntity(SHELF);
            long won=prizes.items.stream().filter(ItemStack::isEmpty).count();
            verify(won>=2,"corks won "+won+" prizes of 6 shots, pushes "+Arrays.toString(prizes.push));
        });
        if(k==330) verify(far==1,"shell from the unloaded launcher seen "+far);
        if(k==860) server.execute(()->{
            verify(dish==5,"dishes "+dish);
            hopefuls.forEach((v,job)->verify(v.getVillagerData().getProfession()==Fair.JOB.get(job).get(),"hired "+job+" -> "+v.getVillagerData().getProfession()));
        });
        if(k==880) mc.stop();
    }
    private static String BuiltIn(ItemStack i) { return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i.getItem()).getPath(); }
}
