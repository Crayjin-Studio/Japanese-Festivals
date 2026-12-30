package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/** The shooting gallery: a cork rifle, and prizes that have to be pushed off their step. */
final class Gallery {
    static final ResourceKey<LootTable> PRIZES=ResourceKey.create(Registries.LOOT_TABLE,ResourceLocation.fromNamespaceAndPath(Festivals.ID,"gameplay/shooting_prizes"));
    static final int SLOTS=6,REFILL=1200;
    /** Half a width, height and half a depth of a standing prize. */
    static final double HALF=.17,TALL=.36,DEEP=.07;

    /** Three steps covered in red cloth. Two prizes stand on each of them. */
    static final class Shelf extends Decor implements EntityBlock {
        Shelf(Properties p) { super(p,true,Shapes.or(box(0,0,0,16,4,16),box(0,4,5,16,9,16),box(0,9,10.6,16,14,16))); }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) { return new Prizes(p,s); }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player who,InteractionHand hand,BlockHitResult h) {
            if(stack.isEmpty() || stack.getItem() instanceof Rifle || !(l.getBlockEntity(p) instanceof Prizes prizes)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            int slot=prizes.nearest(h.getLocation());
            if(prizes.stock || !prizes.items.get(slot).isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if(!l.isClientSide) {
                prizes.items.set(slot,stack.consumeAndReturn(1,who));
                prizes.push[slot]=0;
                prizes.changed();
                l.playSound(null,p,SoundEvents.ITEM_FRAME_ADD_ITEM,SoundSource.BLOCKS,1,1);
            }
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player who,BlockHitResult h) {
            if(!(l.getBlockEntity(p) instanceof Prizes prizes)) return InteractionResult.PASS;
            // The prizes of a stall have to be won.
            if(prizes.stock) { who.displayClientMessage(Component.translatable("shooting.japanese_festivals.how"),true);return InteractionResult.sidedSuccess(l.isClientSide); }
            int slot=prizes.nearest(h.getLocation());
            if(prizes.items.get(slot).isEmpty()) return InteractionResult.PASS;
            if(!l.isClientSide) {
                who.getInventory().placeItemBackInInventory(prizes.items.get(slot));
                prizes.items.set(slot,ItemStack.EMPTY);
                prizes.changed();
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource r) {
            if(l.getBlockEntity(p) instanceof Prizes prizes && prizes.stock) prizes.fill(l,r);
        }
        @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving) {
            if(!next.is(this) && !l.isClientSide && l.getBlockEntity(p) instanceof Prizes prizes && !prizes.stock)
                prizes.items.forEach(i->popResource(l,p,i));
            super.onRemove(s,l,p,next,moving);
        }
    }

    static final class Prizes extends BlockEntity {
        final NonNullList<ItemStack> items=NonNullList.withSize(SLOTS,ItemStack.EMPTY);
        /** 0 stands straight, 1 falls over the back. */
        final float[] push=new float[SLOTS];
        /** Belongs to a stall, which replaces what was won. */
        boolean stock;
        // Client side: what fell last and when, for the motion.
        final ItemStack[] falling=new ItemStack[SLOTS];
        final long[] fell=new long[SLOTS];
        Prizes(BlockPos p,BlockState s) { super(Fair.SHELF_ENTITY.get(),p,s); }

        /** Foot of a prize in the block. Slots run from left to right, then from the front step to the back one. */
        Vec3 foot(int slot) {
            double x=slot%2==0?.27:.73,z=slot/2==0?.17:slot/2==1?.5:.83,y=(4+5*(slot/2))/16.;
            var f=getBlockState().getValue(HorizontalDirectionalBlock.FACING);
            return switch(f) { case EAST -> new Vec3(1-z,y,x);case SOUTH -> new Vec3(1-x,y,1-z);case WEST -> new Vec3(z,y,1-x);default -> new Vec3(x,y,z); };
        }
        AABB box(int slot) {
            var c=foot(slot).add(Vec3.atLowerCornerOf(worldPosition));
            boolean along=getBlockState().getValue(HorizontalDirectionalBlock.FACING).getAxis()==Direction.Axis.Z;
            double x=along?HALF:DEEP,z=along?DEEP:HALF;
            return new AABB(c.x-x,c.y,c.z-z,c.x+x,c.y+TALL,c.z+z);
        }
        int nearest(Vec3 p) {
            int best=0;
            for(int i=1;i<SLOTS;i++) if(box(i).getCenter().distanceToSqr(p)<box(best).getCenter().distanceToSqr(p)) best=i;
            return best;
        }
        void fill(ServerLevel l,RandomSource r) {
            var table=l.getServer().reloadableRegistries().getLootTable(PRIZES);
            for(int i=0;i<SLOTS;i++) if(items.get(i).isEmpty()) {
                var found=table.getRandomItems(new LootParams.Builder(l).create(LootContextParamSets.EMPTY),r.nextLong());
                if(!found.isEmpty()) items.set(i,found.getFirst());
                push[i]=0;
            }
            changed();
        }
        /** Large things are heavier. A hit near the top tips them, a hit at the foot only shoves. */
        private static double hold(ItemStack s) { return s.getItem() instanceof BlockItem?.5:s.getRarity()!=Rarity.COMMON?.6:.3; }
        void hit(ServerLevel l,int slot,Vec3 at,Entity shooter) {
            var body=box(slot);
            double high=Math.clamp((at.y-body.minY)/TALL,0,1);
            push[slot]+=(float)Math.max(.12,.4+.75*high-hold(items.get(slot))+.1*l.random.nextDouble());
            l.playSound(null,worldPosition,SoundEvents.ITEM_FRAME_ROTATE_ITEM,SoundSource.BLOCKS,.9f,.8f);
            if(push[slot]>=1) {
                var won=items.get(slot);
                items.set(slot,ItemStack.EMPTY);
                push[slot]=0;
                l.playSound(null,worldPosition,SoundEvents.ITEM_FRAME_REMOVE_ITEM,SoundSource.BLOCKS,1,.7f);
                if(shooter instanceof Player p) {
                    p.displayClientMessage(Component.translatable("shooting.japanese_festivals.won",won.getHoverName()),true);
                    if(!p.getInventory().add(won)) p.drop(won,false);
                } else Block.popResource(l,worldPosition,won);
                l.playSound(null,worldPosition,SoundEvents.BELL_BLOCK,SoundSource.BLOCKS,.5f,1.5f);
                if(stock) l.scheduleTick(worldPosition,getBlockState().getBlock(),REFILL);
            } else if(shooter instanceof Player p) p.displayClientMessage(Component.translatable("shooting.japanese_festivals.wobble"),true);
            changed();
        }
        @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider r) {
            super.saveAdditional(t,r);
            ContainerHelper.saveAllItems(t,items,true,r);
            t.putBoolean("Stock",stock);
            var list=new ListTag();
            for(float f:push) list.add(FloatTag.valueOf(f));
            t.put("Push",list);
        }
        @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider r) {
            super.loadAdditional(t,r);
            var before=List.copyOf(items);
            items.clear();
            ContainerHelper.loadAllItems(t,items,r);
            stock=t.getBoolean("Stock");
            var list=t.getList("Push",Tag.TAG_FLOAT);
            for(int i=0;i<SLOTS;i++) push[i]=list.getFloat(i);
            if(level!=null && level.isClientSide) for(int i=0;i<SLOTS;i++) if(items.get(i).isEmpty() && !before.get(i).isEmpty()) { falling[i]=before.get(i);fell[i]=level.getGameTime(); }
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
        void changed() { setChanged();if(level!=null) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2); }
    }

    /** Loads itself from corks in the inventory. The lever has to be pulled again after every shot. */
    static final class Rifle extends Item {
        Rifle() { super(new Properties().durability(180)); }
        @Override public int getEnchantmentValue() { return 0; }
        @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            var cork=Fair.item("cork");
            int slot=p.getInventory().findSlotMatchingItem(new ItemStack(cork));
            var ammo=p.getOffhandItem().is(cork)?p.getOffhandItem():slot>=0?p.getInventory().getItem(slot):ItemStack.EMPTY;
            if(ammo.isEmpty() && !p.hasInfiniteMaterials()) {
                if(!l.isClientSide) p.displayClientMessage(Component.translatable("shooting.japanese_festivals.empty"),true);
                return InteractionResultHolder.fail(stack);
            }
            if(!l.isClientSide) {
                var shot=new Cork(l,p);
                shot.shootFromRotation(p,p.getXRot(),p.getYRot(),0,1.7f,.9f);
                l.addFreshEntity(shot);
                ammo.consume(1,p);
                stack.hurtAndBreak(1,p,LivingEntity.getSlotForHand(hand));
                l.playSound(null,p.blockPosition(),Festivals.sound(Festivals.Cue.CORK),SoundSource.PLAYERS,1,.95f+.1f*l.random.nextFloat());
            }
            p.getCooldowns().addCooldown(this,24);
            return InteractionResultHolder.sidedSuccess(stack,l.isClientSide);
        }
    }

    static final class Cork extends ThrowableItemProjectile {
        Cork(EntityType<? extends Cork> t,Level l) { super(t,l); }
        Cork(Level l,LivingEntity who) { super(Fair.CORK_ENTITY.get(),who,l); }
        @Override protected Item getDefaultItem() { return Fair.item("cork"); }
        @Override protected double getDefaultGravity() { return .02; }
        @Override public void tick() {
            if(level() instanceof ServerLevel l) {
                Vec3 from=position(),to=from.add(getDeltaMovement());
                Prizes target=null;
                int slot=-1;
                Vec3 best=null;
                for(var p:BlockPos.betweenClosed(BlockPos.containing(Math.min(from.x,to.x)-.3,Math.min(from.y,to.y)-.4,Math.min(from.z,to.z)-.3),
                        BlockPos.containing(Math.max(from.x,to.x)+.3,Math.max(from.y,to.y)+.3,Math.max(from.z,to.z)+.3))) {
                    if(!(l.getBlockEntity(p) instanceof Prizes prizes)) continue;
                    for(int i=0;i<SLOTS;i++) {
                        if(prizes.items.get(i).isEmpty()) continue;
                        var hit=prizes.box(i).inflate(.045).clip(from,to).orElse(null);
                        if(hit!=null && (best==null || hit.distanceToSqr(from)<best.distanceToSqr(from))) { best=hit;target=prizes;slot=i; }
                    }
                }
                // Something solid in front of the prize stops the cork first.
                if(target!=null && l.clip(new ClipContext(from,best,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS) {
                    target.hit(l,slot,best,getOwner());
                    puff(l,best);
                    discard();
                    return;
                }
            }
            super.tick();
        }
        private void puff(ServerLevel l,Vec3 at) { l.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,getItem()),at.x,at.y,at.z,3,.03,.03,.03,.04); }
        @Override protected void onHit(HitResult hit) {
            super.onHit(hit);
            if(level() instanceof ServerLevel l) {
                puff(l,hit.getLocation());
                l.playSound(null,blockPosition(),SoundEvents.BAMBOO_WOOD_HIT,SoundSource.PLAYERS,.4f,1.5f);
                discard();
            }
        }
    }
}
