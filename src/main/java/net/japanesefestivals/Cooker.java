package net.japanesefestivals;

import com.mojang.serialization.MapCodec;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/** The appliance of one stall. The block state counts the finished steps of its dish, so it needs no block entity. */
final class Cooker extends Decor {
    sealed interface Step {
        /** Any one of the items. With several, the choice decides what comes out. */
        record Add(List<Supplier<Item>> items) implements Step {}
        record Wait(int ticks) implements Step {}
        record Tend(String how,Supplier<SoundEvent> sound) implements Step {}
        record Take() implements Step {}
    }
    @SafeVarargs private static Step add(Supplier<Item>... items) { return new Step.Add(List.of(items)); }
    private static Step heat(int ticks) { return new Step.Wait(ticks); }
    private static Step tend(String how,Supplier<SoundEvent> sound) { return new Step.Tend(how,sound); }
    private static final Supplier<SoundEvent> SIZZLE=()->SoundEvents.CAMPFIRE_CRACKLE,SHAVE=()->SoundEvents.POWDER_SNOW_BREAK;

    /** Times are shorter than in a real kitchen, but the order of the work is the same. */
    enum Dish {
        SHAVED_ICE("shaved_ice_machine",2,add(()->Items.ICE),tend("crank",SHAVE),tend("crank",SHAVE),tend("crank",SHAVE),
            add(()->Items.SWEET_BERRIES,()->Items.MELON_SLICE,()->Items.GLOW_BERRIES,()->Items.CORNFLOWER)),
        TAKOYAKI("takoyaki_griddle",2,add(()->Fair.item("batter")),add(()->Fair.item("octopus")),heat(60),tend("quarter",SIZZLE),heat(60),tend("turn",SIZZLE),heat(50),new Step.Take()),
        YAKISOBA("yakisoba_griddle",2,add(()->Items.PORKCHOP),add(()->Items.CARROT),add(()->Fair.item("noodles")),heat(50),tend("stir",SIZZLE),heat(50),tend("stir",SIZZLE),heat(40),new Step.Take()),
        IKAYAKI("squid_grill",2,add(()->Fair.item("squid")),heat(80),tend("flip",SIZZLE),heat(80),tend("sauce",()->SoundEvents.FIRE_EXTINGUISH),heat(40),new Step.Take()),
        KARAAGE("karaage_fryer",2,add(()->Items.CHICKEN),add(()->Fair.item("batter")),heat(90),tend("lift",SIZZLE),heat(60),new Step.Take());

        final String block;
        final int count;
        final List<Step> steps;
        Dish(String block,int count,Step... steps) { this.block=block;this.count=count;this.steps=List.of(steps); }
        /** Shaved ice comes in one flavour for each syrup. */
        static final List<String> FLAVOURS=List.of("shaved_ice_strawberry","shaved_ice_melon","shaved_ice_lemon","shaved_ice_blue");
        ItemStack result(int choice) { return new ItemStack(Fair.item(this==SHAVED_ICE?FLAVOURS.get(choice):name().toLowerCase(Locale.ROOT)),count); }
        boolean hot() { return this!=SHAVED_ICE; }
    }
    static final IntegerProperty STEP=IntegerProperty.create("step",0,8);
    final Dish dish;

    Cooker(Dish dish,Properties p) {
        super(p,true,box(0,0,0,16,14,16));
        this.dish=dish;
        registerDefaultState(defaultBlockState().setValue(STEP,0));
    }
    @Override protected MapCodec<Cooker> codec() { return simpleCodec(p->new Cooker(dish,p)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { super.createBlockStateDefinition(b);b.add(STEP); }
    /** A kitchen in the middle of its work, as it stands in a stall. */
    BlockState busy() { return defaultBlockState().setValue(STEP,switch(dish) { case SHAVED_ICE -> 2;case TAKOYAKI -> 5;case YAKISOBA -> 5;case IKAYAKI -> 3;case KARAAGE -> 2; }); }
    private Step next(BlockState s) { return dish.steps.get(Math.min(s.getValue(STEP),dish.steps.size()-1)); }

    private void advance(Level l,BlockPos p,BlockState s) {
        var now=s.setValue(STEP,(s.getValue(STEP)+1)%dish.steps.size());
        l.setBlock(p,now,3);
        if(next(now) instanceof Step.Wait w) l.scheduleTick(p,this,w.ticks);
    }
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource r) {
        if(next(s) instanceof Step.Wait) {
            advance(l,p,s);
            l.playSound(null,p,SoundEvents.CAMPFIRE_CRACKLE,SoundSource.BLOCKS,.8f,1.3f);
        }
    }
    private void hint(Player who,BlockState s) {
        var text=switch(next(s)) {
            case Step.Add a -> Component.translatable("cook.japanese_festivals.add",a.items.stream().map(i->i.get().getDescription()).reduce((x,y)->x.copy().append(" / ").append(y)).orElseThrow());
            case Step.Wait w -> Component.translatable("cook.japanese_festivals.wait");
            case Step.Tend t -> Component.translatable("cook.japanese_festivals."+t.how);
            case Step.Take t -> Component.translatable("cook.japanese_festivals.take");
        };
        who.displayClientMessage(text,true);
    }
    private void serve(Level l,BlockPos p,Player who,int choice) {
        var food=dish.result(choice);
        if(!who.getInventory().add(food)) who.drop(food,false);
        l.playSound(null,p,SoundEvents.ITEM_PICKUP,SoundSource.BLOCKS,.5f,1);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player who,InteractionHand hand,BlockHitResult hit) {
        if(!(next(s) instanceof Step.Add a)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        for(int i=0;i<a.items.size();i++) if(stack.is(a.items.get(i).get())) {
            if(!l.isClientSide) {
                stack.consume(1,who);
                l.playSound(null,p,dish.hot()?SoundEvents.LAVA_EXTINGUISH:SoundEvents.SNOW_PLACE,SoundSource.BLOCKS,.25f,1.5f);
                if(s.getValue(STEP)==dish.steps.size()-1) serve(l,p,who,i);
                advance(l,p,s);
                hint(who,l.getBlockState(p));
            }
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player who,BlockHitResult hit) {
        if(l.isClientSide) return InteractionResult.SUCCESS;
        switch(next(s)) {
            case Step.Tend t -> {
                l.playSound(null,p,t.sound.get(),SoundSource.BLOCKS,1,.9f+.3f*l.random.nextFloat());
                advance(l,p,s);
            }
            case Step.Take t -> { serve(l,p,who,0);advance(l,p,s); }
            // A stall that came with the world has nothing scheduled yet.
            case Step.Wait w -> { if(!l.getBlockTicks().hasScheduledTick(p,this)) l.scheduleTick(p,this,w.ticks); }
            default -> {}
        }
        hint(who,l.getBlockState(p));
        return InteractionResult.CONSUME;
    }
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving) {
        // What was put in and is still raw comes back.
        if(!next.is(this) && !l.isClientSide) for(int i=0;i<s.getValue(STEP);i++) {
            if(!(dish.steps.get(i) instanceof Step.Add a)) break;
            popResource(l,p,new ItemStack(a.items.getFirst().get()));
        }
        super.onRemove(s,l,p,next,moving);
    }
    @Override public void animateTick(BlockState s,Level l,BlockPos p,RandomSource r) {
        if(!dish.hot() || s.getValue(STEP)==0) return;
        double x=p.getX()+.2+.6*r.nextDouble(),z=p.getZ()+.2+.6*r.nextDouble();
        if(r.nextInt(2)==0) l.addParticle(ParticleTypes.WHITE_SMOKE,x,p.getY()+1,z,0,.03,0);
        if(dish==Dish.KARAAGE && next(s) instanceof Step.Wait) l.addParticle(ParticleTypes.BUBBLE_POP,x,p.getY()+.95,z,0,.01,0);
        if(r.nextInt(12)==0) l.playLocalSound(p,SoundEvents.CAMPFIRE_CRACKLE,SoundSource.BLOCKS,.35f,1.5f,false);
    }
}
