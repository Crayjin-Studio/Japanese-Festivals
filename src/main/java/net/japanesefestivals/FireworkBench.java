package net.japanesefestivals;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

final class FireworkBench extends Block implements EntityBlock {
    FireworkBench() {
        super(Properties.ofFullCopy(Blocks.CRAFTING_TABLE));
    }

    @Override public BenchWork newBlockEntity(BlockPos pos, BlockState state) {
        return new BenchWork(pos,state);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                          Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BenchWork work)
            work.use(player,hit);
        return InteractionResult.CONSUME;
    }
}
