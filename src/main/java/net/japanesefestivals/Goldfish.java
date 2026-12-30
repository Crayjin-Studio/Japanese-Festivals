package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.stats.Stats;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/**
 * Goldfish scooping. The fish follow a path that depends on the clock alone, so the server knows where they are
 * without entities or packets. A paper scoop softens while it is wet, faster when it is dragged, and most under a heavy fish.
 */
final class Goldfish {
    /** Weight is what the wet paper has to carry, out of a hundred. */
    enum Breed {
        RED("goldfish_red",9,1.15,.75), CALICO("goldfish_calico",16,.9,.95), POPEYE("goldfish_popeye",24,.62,1.2);
        final String item;
        final int weight;
        final double pace,size;
        Breed(String item,int weight,double pace,double size) { this.item=item;this.weight=weight;this.pace=pace;this.size=size; }
    }
    /** Position in the cell with the heading of the fish. */
    record Swim(double x,double y,double z,double yaw,Breed breed) {}
    static final int FISH=5;
    static final double SURFACE=8/16.;
    static final int AWAY=900;

    private static double unit(long seed,int i) {
        long x=seed+i*0x9e3779b97f4a7c15L;
        x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;
        x=(x^(x>>>27))*0x94d049bb133111ebL;
        return ((x^(x>>>31))>>>11)*0x1.0p-53;
    }
    static Swim swim(BlockPos cell,int fish,double time) { return swim(cell.asLong()*31+fish*7919L,time,.36); }
    static Swim swim(long seed,double time,double room) {
        double b=unit(seed,1);
        var breed=b<.6?Breed.RED:b<.86?Breed.CALICO:Breed.POPEYE;
        double t=time/20*breed.pace,a=unit(seed,2)*Math.TAU,c=unit(seed,3)*Math.TAU,u=.34+.3*unit(seed,4),v=.41+.3*unit(seed,5);
        double x=.5+room*(.7*Math.sin(u*t+a)+.3*Math.sin(2.3*u*t+c)),z=.5+room*(.7*Math.cos(v*t+c)+.3*Math.sin(1.9*v*t+a));
        double dx=.7*u*Math.cos(u*t+a)+.69*u*Math.cos(2.3*u*t+c),dz=-.7*v*Math.sin(v*t+c)+.57*v*Math.cos(1.9*v*t+a);
        return new Swim(x,.33+.07*Math.sin(.5*t+a),z,Math.atan2(dx,dz),breed);
    }

    /** One square of the shallow tank. Squares that touch share their water. */
    static final class Tank extends BaseEntityBlock {
        static final Map<Direction,BooleanProperty> OPEN=PipeBlock.PROPERTY_BY_DIRECTION;
        private static final VoxelShape SHAPE=Block.box(0,0,0,16,10,16);
        Tank(Properties p) {
            super(p.noOcclusion());
            var s=defaultBlockState();
            for(var side:Direction.Plane.HORIZONTAL) s=s.setValue(OPEN.get(side),false);
            registerDefaultState(s);
        }
        @Override protected com.mojang.serialization.MapCodec<Tank> codec() { return simpleCodec(Tank::new); }
        @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { for(var side:Direction.Plane.HORIZONTAL) b.add(OPEN.get(side)); }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) { return SHAPE; }
        BlockState join(BlockState s,LevelReader l,BlockPos p) {
            for(var side:Direction.Plane.HORIZONTAL) s=s.setValue(OPEN.get(side),l.getBlockState(p.relative(side)).is(this));
            return s;
        }
        @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c) { return join(defaultBlockState(),c.getLevel(),c.getClickedPos()); }
        @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor l,BlockPos p,BlockPos from) {
            return side.getAxis().isHorizontal()?s.setValue(OPEN.get(side),other.is(this)):s;
        }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) { return new Water(p,s); }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player who,BlockHitResult h) {
            who.displayClientMessage(Component.translatable("fish.japanese_festivals.how"),true);
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
    }
    /** Remembers when each fish was scooped. It is replaced after a while. */
    static final class Water extends BlockEntity {
        final long[] gone=new long[FISH];
        Water(BlockPos p,BlockState s) { super(Fair.TANK_ENTITY.get(),p,s); }
        boolean here(int fish,long now) { return gone[fish]==0 || now>=gone[fish]+AWAY || now<gone[fish]; }
        @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider r) { super.saveAdditional(t,r);t.putLongArray("Gone",gone); }
        @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider r) {
            super.loadAdditional(t,r);
            var saved=t.getLongArray("Gone");
            System.arraycopy(saved,0,gone,0,Math.min(saved.length,FISH));
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
        void changed() { setChanged();if(level!=null) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2); }
    }

    /** Where the eyes of someone meet the water of a tank, or null. */
    static Vec3 aim(Player p,float partial) {
        Vec3 eye=p.getEyePosition(partial),look=p.getViewVector(partial);
        var hit=p.level().clip(new ClipContext(eye,eye.add(look.scale(p.blockInteractionRange())),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
        if(hit.getType()!=HitResult.Type.BLOCK || !(p.level().getBlockState(hit.getBlockPos()).getBlock() instanceof Tank) || look.y>-.05) return null;
        double y=hit.getBlockPos().getY()+SURFACE;
        var at=eye.add(look.scale((y-eye.y)/look.y));
        return p.level().getBlockState(BlockPos.containing(at.x,y-.1,at.z)).getBlock() instanceof Tank?at:null;
    }

    /** Hold to dip it, follow a fish from below, let go to lift it out. */
    static final class Poi extends Item {
        static final double REACH=.17;
        static final int DIP=6;
        /** Position of the last tick, to measure how fast the scoop is dragged. Server side only. */
        private static final Map<Player,Vec3> last=new WeakHashMap<>();
        Poi() { super(new Properties().durability(100)); }
        @Override public int getEnchantmentValue() { return 0; }
        @Override public int getUseDuration(ItemStack s,LivingEntity e) { return 72000; }
        @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            if(aim(p,1)==null) return InteractionResultHolder.pass(stack);
            p.startUsingItem(hand);
            if(!l.isClientSide) { last.remove(p);l.playSound(null,p.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.PLAYERS,.12f,1.7f); }
            return InteractionResultHolder.consume(stack);
        }
        @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext c) { return InteractionResult.PASS; }
        @Override public void onUseTick(Level l,LivingEntity user,ItemStack stack,int left) {
            if(!(l instanceof ServerLevel) || !(user instanceof Player p)) return;
            var at=aim(p,1);
            if(at==null) { p.stopUsingItem();return; }
            var from=last.put(p,at);
            // Dragging the paper across the water tears it sooner than patience does.
            double drag=from==null?0:Math.min(6,60*Math.max(0,at.distanceTo(from)-.025));
            wear(stack,p,(left%3==0?1:0)+(int)Math.round(drag));
        }
        private static boolean wear(ItemStack stack,Player p,int amount) {
            if(amount<=0 || p.hasInfiniteMaterials()) return true;
            if(stack.getDamageValue()+amount<stack.getMaxDamage()) { stack.setDamageValue(stack.getDamageValue()+amount);return true; }
            p.stopUsingItem();
            stack.shrink(1);
            p.level().playSound(null,p.blockPosition(),Festivals.sound(Festivals.Cue.PAPER),SoundSource.PLAYERS,1,1.4f);
            p.displayClientMessage(Component.translatable("fish.japanese_festivals.torn"),true);
            return false;
        }
        @Override public void releaseUsing(ItemStack stack,Level l,LivingEntity user,int left) {
            if(!(l instanceof ServerLevel level) || !(user instanceof Player p)) return;
            last.remove(p);
            var at=aim(p,1);
            if(at==null || getUseDuration(stack,user)-left<DIP) return;
            l.playSound(null,p.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.PLAYERS,.16f,1.5f);
            var cell=BlockPos.containing(at.x,at.y-.1,at.z);
            if(!(l.getBlockEntity(cell) instanceof Water water)) return;
            int best=-1;
            double close=REACH;
            for(int i=0;i<FISH;i++) {
                if(!water.here(i,l.getGameTime())) continue;
                // A fish that swam away in the last moment still counts, because the player saw it a little later.
                for(int lag=0;lag<6;lag+=2) {
                    var s=swim(cell,i,l.getGameTime()-lag);
                    double d=Math.hypot(cell.getX()+s.x-at.x,cell.getZ()+s.z-at.z);
                    if(d<close) { close=d;best=i; }
                }
            }
            if(best<0) { p.displayClientMessage(Component.translatable("fish.japanese_festivals.missed"),true);return; }
            var breed=swim(cell,best,l.getGameTime()).breed;
            // A fish near the rim of the scoop hangs on the frame and strains the paper less.
            if(!wear(stack,p,(int)Math.round(breed.weight*(1.25-.5*close/REACH)))) return;
            water.gone[best]=l.getGameTime();
            water.changed();
            var bag=new ItemStack(Fair.item(breed.item));
            var name=bag.getHoverName();
            if(!p.getInventory().add(bag)) p.drop(bag,false);
            p.awardStat(Stats.ITEM_USED.get(this));
            p.displayClientMessage(Component.translatable("fish.japanese_festivals.caught",name),true);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,at.x,at.y+.05,at.z,8,.08,.02,.08,.02);
            l.playSound(null,cell,SoundEvents.BUCKET_FILL_FISH,SoundSource.PLAYERS,.4f,1.4f);
        }
    }

    /** Glass bowl for up to three fish. */
    static final class Bowl extends BaseEntityBlock {
        private static final VoxelShape SHAPE=Shapes.or(Block.box(3,0,3,13,9,13),Block.box(4,9,4,12,11,12));
        Bowl(Properties p) { super(p.noOcclusion()); }
        @Override protected com.mojang.serialization.MapCodec<Bowl> codec() { return simpleCodec(Bowl::new); }
        @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) { return SHAPE; }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) { return new Home(p,s); }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player who,InteractionHand hand,BlockHitResult h) {
            for(var breed:Breed.values()) if(stack.is(Fair.item(breed.item)) && l.getBlockEntity(p) instanceof Home home) {
                if(home.fish.size()>=3) return ItemInteractionResult.FAIL;
                if(!l.isClientSide) {
                    home.fish.add(breed.ordinal());
                    home.changed();
                    stack.consume(1,who);
                    l.playSound(null,p,SoundEvents.BUCKET_EMPTY_FISH,SoundSource.BLOCKS,.6f,1.2f);
                }
                return ItemInteractionResult.sidedSuccess(l.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player who,BlockHitResult h) {
            if(!(l.getBlockEntity(p) instanceof Home home) || home.fish.isEmpty()) return InteractionResult.PASS;
            if(!l.isClientSide) {
                who.getInventory().placeItemBackInInventory(new ItemStack(Fair.item(Breed.values()[home.fish.removeLast()].item)));
                home.changed();
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving) {
            if(!next.is(this) && !l.isClientSide && l.getBlockEntity(p) instanceof Home home)
                for(int breed:home.fish) popResource(l,p,new ItemStack(Fair.item(Breed.values()[breed].item)));
            super.onRemove(s,l,p,next,moving);
        }
    }
    static final class Home extends BlockEntity {
        final List<Integer> fish=new ArrayList<>();
        Home(BlockPos p,BlockState s) { super(Fair.BOWL_ENTITY.get(),p,s); }
        @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider r) { super.saveAdditional(t,r);t.putIntArray("Fish",fish); }
        @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider r) {
            super.loadAdditional(t,r);
            fish.clear();
            Arrays.stream(t.getIntArray("Fish")).limit(3).filter(i->i>=0 && i<Breed.values().length).forEach(fish::add);
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
        void changed() { setChanged();if(level!=null) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2); }
    }
}
