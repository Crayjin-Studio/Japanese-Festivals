package net.japanesefestivals;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Things that stand, hang or lie around on a festival ground. Shapes are written for a block that faces north. */
class Decor extends HorizontalDirectionalBlock {
    private final Map<Direction,VoxelShape> shapes=new EnumMap<>(Direction.class);
    private final boolean solid;

    Decor(Properties properties,boolean solid,VoxelShape north) {
        super(properties.noOcclusion());
        this.solid=solid;
        for(var facing:Direction.Plane.HORIZONTAL) shapes.put(facing,turn(north,facing));
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));
    }
    static VoxelShape turn(VoxelShape north,Direction facing) {
        var out=new VoxelShape[]{Shapes.empty()};
        north.forAllBoxes((x0,y0,z0,x1,y1,z1)->out[0]=Shapes.or(out[0],switch(facing) {
            case EAST -> Shapes.box(1-z1,y0,x0,1-z0,y1,x1);
            case SOUTH -> Shapes.box(1-x1,y0,1-z1,1-x0,y1,1-z0);
            case WEST -> Shapes.box(z0,y0,1-x1,z1,y1,1-x0);
            default -> Shapes.box(x0,y0,z0,x1,y1,z1);
        }));
        return out[0];
    }
    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return simpleCodec(p->new Decor(p,true,Shapes.block())); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite()); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) { return shapes.get(s.getValue(FACING)); }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) { return solid?getShape(s,l,p,c):Shapes.empty(); }
    @Override protected VoxelShape getOcclusionShape(BlockState s,BlockGetter l,BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s,BlockGetter l,BlockPos p) { return true; }
    @Override protected boolean isPathfindable(BlockState s,PathComputationType type) { return !solid; }

    /** Cloth with a word that runs over several blocks. Each block finds its place in the word from the one to its left. */
    static final class Noren extends Decor {
        static final int WORD=5;
        static final IntegerProperty PART=IntegerProperty.create("part",0,WORD-1);
        Noren(Properties p) { this(p,false,box(0,2,14,16,16,16)); }
        /** Boards work like cloth. */
        Noren(Properties p,boolean solid,VoxelShape shape) {
            super(p,solid,shape);
            registerDefaultState(defaultBlockState().setValue(PART,0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { super.createBlockStateDefinition(b);b.add(PART); }
        /** The reader's left: someone who looks at the front sees it against the facing. */
        static Direction left(Direction facing) { return facing.getClockWise(); }
        private BlockState place(BlockState s,LevelReader l,BlockPos p) {
            var before=l.getBlockState(p.relative(left(s.getValue(FACING))));
            return s.setValue(PART,before.is(this) && before.getValue(FACING)==s.getValue(FACING)?(before.getValue(PART)+1)%WORD:0);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return place(super.getStateForPlacement(c),c.getLevel(),c.getClickedPos()); }
        @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor l,BlockPos p,BlockPos from) {
            return side==left(s.getValue(FACING))?place(s,l,p):s;
        }
    }

    /** Striped cloth over a stall: two rising rows and a level one. An empty hand changes the row, and a string of bulbs gives light below it. Cloth hangs down at both ends. */
    static final class Canopy extends Decor {
        static final IntegerProperty TIER=IntegerProperty.create("tier",0,2);
        static final BooleanProperty POST=BooleanProperty.create("post"),LEFT=BooleanProperty.create("left"),RIGHT=BooleanProperty.create("right"),BULB=BooleanProperty.create("bulb");
        private static final VoxelShape[] TIERS={box(0,0,0,16,7,16),box(0,6,0,16,14,16),box(0,12,0,16,14,16)};
        Canopy(Properties p) {
            super(p,true,box(0,12,0,16,14,16));
            registerDefaultState(defaultBlockState().setValue(TIER,2).setValue(POST,false).setValue(LEFT,false).setValue(RIGHT,false).setValue(BULB,false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { super.createBlockStateDefinition(b);b.add(TIER,POST,LEFT,RIGHT,BULB); }
        private BlockState ends(BlockState s,LevelReader l,BlockPos p) {
            var left=Noren.left(s.getValue(FACING));
            return s.setValue(LEFT,!(l.getBlockState(p.relative(left)).getBlock() instanceof Canopy)).setValue(RIGHT,!(l.getBlockState(p.relative(left.getOpposite())).getBlock() instanceof Canopy));
        }
        @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor l,BlockPos p,BlockPos from) {
            return side.getAxis()==s.getValue(FACING).getClockWise().getAxis()?ends(s,l,p):s;
        }
        @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) { return TIERS[s.getValue(TIER)]; }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            return ends(super.getStateForPlacement(c),c.getLevel(),c.getClickedPos()).setValue(POST,c.getLevel().getBlockState(c.getClickedPos().below()).is(Fair.block("stall_post")));
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player who,BlockHitResult h) {
            if(!who.mayBuild()) return InteractionResult.PASS;
            if(!l.isClientSide) l.setBlock(p,s.cycle(TIER),3);
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player who,InteractionHand hand,BlockHitResult h) {
            if(!stack.is(Fair.item("bulb_string")) || s.getValue(BULB) || !who.mayBuild()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if(!l.isClientSide) { l.setBlock(p,s.setValue(BULB,true),3);stack.consume(1,who); }
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
    }

    /** A flag on a pole, or paper that hangs from above, two blocks tall. */
    static final class Nobori extends Decor {
        static final EnumProperty<DoubleBlockHalf> HALF=BlockStateProperties.DOUBLE_BLOCK_HALF;
        Nobori(Properties p) { this(p,box(2,0,7,14,16,9)); }
        Nobori(Properties p,VoxelShape shape) {
            super(p,false,shape);
            registerDefaultState(defaultBlockState().setValue(HALF,DoubleBlockHalf.LOWER));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { super.createBlockStateDefinition(b);b.add(HALF); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            var above=c.getClickedPos().above();
            return above.getY()<c.getLevel().getMaxBuildHeight() && c.getLevel().getBlockState(above).canBeReplaced(c)?super.getStateForPlacement(c):null;
        }
        @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity who,ItemStack stack) {
            l.setBlock(p.above(),s.setValue(HALF,DoubleBlockHalf.UPPER),3);
        }
        @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor l,BlockPos p,BlockPos from) {
            boolean lower=s.getValue(HALF)==DoubleBlockHalf.LOWER;
            return side==(lower?Direction.UP:Direction.DOWN) && !other.is(this)?Blocks.AIR.defaultBlockState():s;
        }
        // Only the lower half has a drop, so breaking the upper one by hand has to leave it behind.
        @Override public BlockState playerWillDestroy(Level l,BlockPos p,BlockState s,Player who) {
            if(!l.isClientSide && !who.isCreative() && s.getValue(HALF)==DoubleBlockHalf.UPPER) popResource(l,p,new ItemStack(this));
            return super.playerWillDestroy(l,p,s,who);
        }
    }

    /** Struck with the hand it answers from the middle of the skin, while sneaking from the wooden rim. */
    static final class Taiko extends Decor {
        Taiko(Properties p) { super(p,true,Shapes.or(box(1,0,3,15,4,13),box(1,3,2,15,16,14))); }
        static void beat(Level l,BlockPos p,boolean rim,float force) {
            l.playSound(null,p,Festivals.sound(rim?Festivals.Cue.TAIKO_RIM:Festivals.Cue.TAIKO),net.minecraft.sounds.SoundSource.RECORDS,force,.96f+.08f*l.random.nextFloat());
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player who,BlockHitResult h) {
            if(!l.isClientSide) beat(l,p,who.isShiftKeyDown(),1);
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
    }
}
