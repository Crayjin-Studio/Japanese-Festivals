package net.japanesefestivals;

import net.minecraft.core.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class FireworkBench extends Block implements EntityBlock {
    enum Tool {
        TRAY(14,3), MOLD(12,6), RACK(12,6), WHEEL(14,9);
        final VoxelShape shape;
        Tool(int size,int height) {
            int inset=(16-size)/2;
            shape=Block.box(inset,0,inset,16-inset,height,16-inset);
        }
    }
    final Tool tool;

    FireworkBench(Tool tool) {
        super(Properties.ofFullCopy(Blocks.CRAFTING_TABLE).noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY));
        this.tool=tool;
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return tool.shape;
    }

    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP);
    }

    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState neighbor,LevelAccessor level,BlockPos pos,BlockPos other) {
        return side==Direction.DOWN && !canSurvive(state,level,pos)?Blocks.AIR.defaultBlockState():state;
    }

    @Override public BenchWork newBlockEntity(BlockPos pos,BlockState state) {
        return new BenchWork(pos,state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        return level.isClientSide && tool==Tool.RACK && type==Festivals.WORK.get()?(l,pos,s,work)->BenchScene.listen((BenchWork)work):null;
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if (!level.isClientSide && !state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof BenchWork work)
            work.contents().forEach(stack -> popResource(level,pos,stack));
        super.onRemove(state,level,pos,next,moving);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BenchWork work) work.use(player,hit);
        return InteractionResult.CONSUME;
    }
}
