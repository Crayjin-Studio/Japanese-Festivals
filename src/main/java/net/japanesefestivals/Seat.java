package net.japanesefestivals;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Benches, and mats and sheets on the ground, that people sit down on. */
final class Seat extends Decor {
    Seat(Properties p,VoxelShape north) { super(p,true,north); }

    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player who,BlockHitResult h) {
        // Food and lanterns can still be put down on them.
        if(who.isSecondaryUseActive() || who.isPassenger() || who.getMainHandItem().getItem() instanceof BlockItem) return InteractionResult.PASS;
        if(!l.getBlockState(p.above()).getCollisionShape(l,p.above()).isEmpty() || !l.getEntitiesOfClass(Place.class,new AABB(p)).isEmpty()) return InteractionResult.PASS;
        if(!l.isClientSide) {
            var place=new Place(Fair.SEAT_ENTITY.get(),l);
            place.setPos(p.getX()+.5,p.getY()+s.getShape(l,p).max(net.minecraft.core.Direction.Axis.Y),p.getZ()+.5);
            l.addFreshEntity(place);
            who.startRiding(place);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    /** Holds whoever sits there, and is gone once they get up or the seat is taken away. */
    static final class Place extends Entity {
        Place(EntityType<? extends Place> type,Level l) { super(type,l);noPhysics=true;setNoGravity(true); }
        @Override public void tick() {
            if(!level().isClientSide && (getPassengers().isEmpty() || !(level().getBlockState(blockPosition()).getBlock() instanceof Seat))) discard();
        }
        @Override protected Vec3 getPassengerAttachmentPoint(Entity who,EntityDimensions size,float scale) { return Vec3.ZERO; }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) {}
        @Override protected void readAdditionalSaveData(CompoundTag t) {}
        @Override protected void addAdditionalSaveData(CompoundTag t) {}
        @Override public boolean isPickable() { return false; }
        @Override protected boolean canAddPassenger(Entity who) { return getPassengers().isEmpty(); }
    }
}
