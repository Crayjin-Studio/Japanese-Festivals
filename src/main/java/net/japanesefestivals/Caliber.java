package net.japanesefestivals;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import static net.japanesefestivals.Festivals.*;

enum Caliber {
    FIVE(60,52,1), THREE(42,42,.65), SEVEN(78,60,1.36), TEN(96,69,1.83),
    TWENTY(124,80,2.72), THIRTY(152,93,3.52), FORTY(180,106,4.4);

    final int height,riseTicks;
    final double scale;
    Caliber(int h,int ticks,double scale) { height=h;riseTicks=ticks;this.scale=scale; }
    static final Caliber[] ORDER={THREE,FIVE,SEVEN,TEN,TWENTY,THIRTY,FORTY};
    static Caliber read(ItemStack stack) {
        int n=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getInt("Caliber");
        return n>=0 && n<ORDER.length?values()[n]:FIVE;
    }
    void apply(ItemStack stack) {
        if(this==FIVE) {
            CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.remove("Caliber"));
        } else CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putInt("Caliber",ordinal()));
    }
    Component label() { return Component.translatable("size.japanese_festivals."+ordinal()); }

    // Keep a fixed stride so adding designs never changes existing mortar contents.
    static int code(int design,ItemStack stack) { return design+32*read(stack).ordinal(); }
    static Caliber of(int code) { return values()[code/32]; }
    static boolean valid(int code) { return code>=0 && code/32<ORDER.length && code%32<SHELLS.size(); }
    static ItemStack shell(int code) {
        var stack=new ItemStack(SHELLS.get(code%32).get());
        of(code).apply(stack);
        return stack;
    }
    static class SizedItem extends Item {
        SizedItem(int limit) { super(new Properties().stacksTo(limit)); }
        @Override public Component getName(ItemStack stack) {
            return super.getName(stack).copy().append(" · ").append(read(stack).label());
        }
    }
    static final class Gauge extends SizedItem {
        Gauge() { super(1); }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if(hand==InteractionHand.MAIN_HAND && player.getOffhandItem().getItem() instanceof HandTool tool
                    && tool.read(player.getOffhandItem()).stage()==BenchWork.Stage.FINISHED)
                return InteractionResultHolder.pass(stack);
            if(!level.isClientSide) {
                int i=java.util.List.of(ORDER).indexOf(read(stack));
                ORDER[Math.floorMod(i+(player.isShiftKeyDown()?-1:1),ORDER.length)].apply(stack);
                player.displayClientMessage(getName(stack),true);
            }
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
    }
}
