package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import static net.japanesefestivals.Festivals.*;

final class Salvo extends Block implements EntityBlock {
    enum Mode { RUN, WIDE, FAN, ALTERNATE, SYNC, FINALE }
    static final int LIMIT=12;
    Salvo() { super(Properties.ofFullCopy(Blocks.SMITHING_TABLE).noOcclusion()); }
    @Override public Magazine newBlockEntity(BlockPos p,BlockState s) { return new Magazine(p,s); }
    static final class Magazine extends BlockEntity {
        final List<Integer> loads=new ArrayList<>();
        Mode mode=Mode.RUN;
        Direction right=Direction.EAST;
        Magazine(BlockPos p,BlockState s) { super(MAGAZINE.get(),p,s); }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.saveAdditional(tag,provider);
            tag.putIntArray("Loads",loads);
            tag.putInt("Mode",mode.ordinal());
            tag.putInt("Right",right.get2DDataValue());
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.loadAdditional(tag,provider);
            loads.clear();
            Arrays.stream(tag.getIntArray("Loads")).limit(LIMIT).filter(Caliber::valid).forEach(loads::add);
            mode=Mode.values()[Math.floorMod(tag.getInt("Mode"),Mode.values().length)];
            right=Direction.from2DDataValue(tag.getInt("Right"));
        }
        void status(Player p) {
            p.displayClientMessage(Component.translatable("salvo.japanese_festivals."+mode.ordinal())
                .append("  "+loads.size()+" / "+LIMIT),true);
        }

        // Send one schedule in the same server tick. Different flight times share a break beat in SYNC.
        List<Shot> plan(ServerLevel server) {
            int n=loads.size();
            int longest=loads.stream().mapToInt(c->Caliber.of(c).riseTicks).max().orElse(0);
            var shots=new ArrayList<Shot>();
            for(int i=0;i<n;i++) {
                int code=loads.get(i);
                var size=Caliber.of(code);
                double lane=n==1?0:2.*i/(n-1)-1;
                int delay=0,offset=0,station=0;
                switch(mode) {
                    case RUN -> delay=i*15;
                    case WIDE -> { station=(int)Math.round(lane*6*Math.min(10,n-1));delay=i*4; }
                    case FAN -> { offset=(int)Math.round(lane*size.height*.83);delay=i*2; }
                    case ALTERNATE -> { offset=(i%2==0?-1:1)*(24+i/2*5);delay=i*10; }
                    case SYNC -> { offset=(int)Math.round(lane*Math.min(78,16*(n-1)));delay=longest-size.riseTicks; }
                    case FINALE -> {
                        int group=i/4;
                        int count=Math.min(4,n-group*4);
                        offset=(2*(i%4)-count+1)*(12+group*4);
                        delay=group*7+longest-size.riseTicks;
                    }
                }
                var origin=worldPosition.relative(right,station);
                // Validate the full route before consuming any shell, without loading distant chunks.
                for(int h=1;h<=size.height+1;h++) {
                    var p=origin.above(h).relative(right,(int)Math.round(offset*(h-1.)/size.height));
                    if(!server.isOutsideBuildHeight(p) && (!server.hasChunkAt(p) || !server.isEmptyBlock(p))) return List.of();
                }
                shots.add(new Shot(origin,code,server.random.nextLong(),delay,offset*right.getStepX(),offset*right.getStepZ(),0));
            }
            return shots;
        }
        boolean fire(ServerLevel server) {
            var shots=plan(server);
            if(shots.isEmpty()) return false;
            loads.clear();
            setChanged();
            for(var shot:shots) PacketDistributor.sendToPlayersNear(server,null,worldPosition.getX(),
                worldPosition.getY(),worldPosition.getZ(),320,shot);
            // Ground racks and fan stands standing against the battery light with it.
            for(var side:Direction.Plane.HORIZONTAL) { GroundRack.fire(server,worldPosition.relative(side));FanStand.fire(server,worldPosition.relative(side)); }
            return true;
        }
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level l,BlockPos pos,
            Player p,InteractionHand hand,BlockHitResult hit) {
        for(int i=0;i<SHELLS.size();i++) if(stack.is(SHELLS.get(i).get())) {
            if(l instanceof ServerLevel && l.getBlockEntity(pos) instanceof Magazine m) {
                if(m.loads.size()<LIMIT) {
                    if(m.loads.isEmpty()) m.right=p.getDirection().getClockWise();
                    m.loads.add(Caliber.code(i,stack));
                    m.setChanged();
                    stack.consume(1,p);
                    l.playSound(null,pos,SoundEvents.CROSSBOW_LOADING_END.value(),SoundSource.BLOCKS,.8f,.8f);
                }
                m.status(p);
            }
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player p,BlockHitResult h) {
        if(l instanceof ServerLevel server && l.getBlockEntity(pos) instanceof Magazine m) {
            if(p.isShiftKeyDown()) {
                m.mode=Mode.values()[(m.mode.ordinal()+1)%Mode.values().length];
                m.setChanged();
                m.status(p);
            } else if(m.loads.isEmpty()) m.status(p);
            else if(!m.fire(server)) p.displayClientMessage(Component.translatable("message.japanese_festivals.blocked"),true);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected void neighborChanged(BlockState s,Level l,BlockPos p,Block b,BlockPos from,boolean moving) {
        if(l instanceof ServerLevel server && l.hasNeighborSignal(p) && l.getBlockEntity(p) instanceof Magazine m) m.fire(server);
    }
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving) {
        if(!next.is(this) && !l.isClientSide && l.getBlockEntity(p) instanceof Magazine m)
            m.loads.forEach(code->popResource(l,p,Caliber.shell(code)));
        super.onRemove(s,l,p,next,moving);
    }
}
