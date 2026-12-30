package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Fires linked launchers from anywhere in their dimension. A launch site far outside the simulation distance does not tick,
 * so each launcher is loaded for the moment in which it fires.
 */
@EventBusSubscriber(modid=Festivals.ID)
final class Igniter extends Item {
    static final int LIMIT=64;
    static final int[] GAPS={0,10,20,40,100,200};
    Igniter() { super(new Properties().stacksTo(1)); }

    private record Order(long tick,ResourceKey<Level> world,BlockPos pos) {}
    private static final Queue<Order> orders=new PriorityQueue<>(Comparator.comparingLong(Order::tick));

    static boolean launcher(Level l,BlockPos p) {
        var s=l.getBlockState(p);
        return s.is(Festivals.MORTAR) || s.is(Festivals.SALVO) || s.is(Festivals.GROUND) || s.is(Festivals.STAND);
    }
    static boolean fire(ServerLevel l,BlockPos p) {
        l.getChunk(p);
        var s=l.getBlockState(p);
        if(s.is(Festivals.MORTAR)) return Festivals.Mortar.fire(l,p,s);
        if(l.getBlockEntity(p) instanceof Salvo.Magazine m) return m.fire(l);
        return GroundRack.fire(l,p) || FanStand.fire(l,p);
    }
    private static CompoundTag data(ItemStack stack) { return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag(); }
    private static void say(Player p,String key,Object... args) { p.displayClientMessage(Component.translatable("igniter.japanese_festivals."+key,args),true); }

    @Override public InteractionResult useOn(UseOnContext c) {
        var l=c.getLevel();
        var who=c.getPlayer();
        var pos=c.getClickedPos();
        if(who==null || !who.isShiftKeyDown() || !launcher(l,pos)) return InteractionResult.PASS;
        if(!l.isClientSide) CustomData.update(DataComponents.CUSTOM_DATA,c.getItemInHand(),t->{
            var world=l.dimension().location().toString();
            // One igniter serves one dimension.
            var links=new ArrayList<Long>();
            if(t.getString("World").equals(world)) for(long at:t.getLongArray("Links")) links.add(at);
            if(links.remove((Object)pos.asLong())) say(who,"unlinked",links.size());
            else if(links.size()>=LIMIT) say(who,"full",LIMIT);
            else { links.add(pos.asLong());say(who,"linked",links.size()); }
            t.putString("World",world);
            t.putLongArray("Links",links);
        });
        l.playSound(who,pos,SoundEvents.UI_BUTTON_CLICK.value(),SoundSource.PLAYERS,.3f,1.4f);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override public InteractionResultHolder<ItemStack> use(Level l,Player who,InteractionHand hand) {
        var stack=who.getItemInHand(hand);
        if(l instanceof ServerLevel server) {
            var t=data(stack);
            int gap=Math.floorMod(t.getInt("Gap"),GAPS.length);
            if(who.isShiftKeyDown()) {
                int next=(gap+1)%GAPS.length;
                CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.putInt("Gap",next));
                if(next==0) say(who,"together");
                else say(who,"gap",GAPS[next]/20f);
            } else {
                var links=t.getLongArray("Links");
                if(links.length==0) say(who,"empty");
                else if(!t.getString("World").equals(l.dimension().location().toString())) say(who,"elsewhere");
                else {
                    for(int i=0;i<links.length && i<LIMIT;i++) orders.add(new Order(server.getServer().getTickCount()+1+(long)i*GAPS[gap],l.dimension(),BlockPos.of(links[i])));
                    say(who,"fire",links.length);
                    l.playSound(null,who.blockPosition(),SoundEvents.LEVER_CLICK,SoundSource.PLAYERS,.5f,1.3f);
                    who.getCooldowns().addCooldown(this,20);
                }
            }
        }
        return InteractionResultHolder.sidedSuccess(stack,l.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext c,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("igniter.japanese_festivals.links",data(stack).getLongArray("Links").length).withStyle(net.minecraft.ChatFormatting.GRAY));
        for(int i=0;i<3;i++) lines.add(Component.translatable("igniter.japanese_festivals.tip."+i).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        MinecraftServer server=event.getServer();
        while(!orders.isEmpty() && orders.peek().tick<=server.getTickCount()) {
            var order=orders.remove();
            var level=server.getLevel(order.world);
            if(level!=null) fire(level,order.pos);
        }
    }
    @SubscribeEvent static void stop(ServerStoppedEvent event) { orders.clear(); }
}
