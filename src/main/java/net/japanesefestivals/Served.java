package net.japanesefestivals;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Food set down on a table. It is eaten in three helpings, and what is left can be seen. */
final class Served extends Decor {
    static final int HELPINGS=3;
    static final IntegerProperty EATEN=IntegerProperty.create("eaten",0,HELPINGS-1);
    private final boolean drink;
    Served(Properties p,boolean drink,VoxelShape shape) {
        super(p,true,shape);
        this.drink=drink;
        registerDefaultState(defaultBlockState().setValue(EATEN,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { super.createBlockStateDefinition(b);b.add(EATEN); }
    @Override protected boolean canSurvive(BlockState s,LevelReader l,BlockPos p) { return canSupportCenter(l,p.below(),Direction.UP); }
    @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor l,BlockPos p,BlockPos from) {
        return side==Direction.DOWN && !s.canSurvive(l,p)?Blocks.AIR.defaultBlockState():s;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player who,BlockHitResult hit) {
        int eaten=s.getValue(EATEN);
        if(who.isShiftKeyDown()) {
            // Only an untouched dish goes back into the bag.
            if(eaten>0) return InteractionResult.PASS;
            if(!l.isClientSide) {
                l.removeBlock(p,false);
                if(!who.hasInfiniteMaterials()) who.getInventory().placeItemBackInInventory(new ItemStack(this));
                l.playSound(null,p,SoundEvents.ITEM_PICKUP,SoundSource.PLAYERS,.4f,1.2f);
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        FoodProperties food=new ItemStack(this).getFoodProperties(who);
        if(food==null || !who.canEat(food.canAlwaysEat())) return InteractionResult.PASS;
        if(l.isClientSide) return InteractionResult.SUCCESS;
        boolean last=eaten==HELPINGS-1;
        int before=food.nutrition()*eaten/HELPINGS,after=food.nutrition()*(eaten+1)/HELPINGS;
        // The saturation of the item is split in the same way.
        who.getFoodData().eat(new FoodProperties(after-before,food.saturation()/HELPINGS,food.canAlwaysEat(),food.eatSeconds(),java.util.Optional.empty(),List.of()));
        if(last) for(var e:food.effects()) if(l.random.nextFloat()<e.probability()) who.addEffect(new MobEffectInstance(e.effect()));
        l.playSound(null,p,drink?SoundEvents.GENERIC_DRINK:SoundEvents.GENERIC_EAT,SoundSource.PLAYERS,.6f,.9f+.2f*l.random.nextFloat());
        l.gameEvent(who,GameEvent.EAT,p);
        if(last) l.removeBlock(p,false);
        else l.setBlock(p,s.setValue(EATEN,eaten+1),3);
        return InteractionResult.CONSUME;
    }

    /** Eaten from the hand as before. Sneaking sets it down. */
    static final class Portion extends BlockItem {
        private final boolean drink;
        Portion(Block block,boolean drink,Item.Properties p) { super(block,p);this.drink=drink; }
        @Override public InteractionResult useOn(UseOnContext c) {
            return c.getPlayer()!=null && !c.getPlayer().isShiftKeyDown()?InteractionResult.PASS:place(new BlockPlaceContext(c));
        }
        @Override public UseAnim getUseAnimation(ItemStack s) { return drink?UseAnim.DRINK:UseAnim.EAT; }
        @Override public SoundEvent getEatingSound() { return drink?SoundEvents.GENERIC_DRINK:SoundEvents.GENERIC_EAT; }
        @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f) {
            super.appendHoverText(s,c,lines,f);
            lines.add(Component.translatable("cook.japanese_festivals.set_down").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }
    }
}
