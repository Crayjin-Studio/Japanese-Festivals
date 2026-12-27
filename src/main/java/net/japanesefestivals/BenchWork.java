package net.japanesefestivals;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

final class BenchWork extends BlockEntity {
    static final Festivals.Shell[] TYPES=Festivals.Shell.values();
    enum Action {
        SET(8), ROLL(14), ROLL_AGAIN(14), PICK(9), PLACE(12), PICK_2(9), PLACE_2(12),
        PICK_3(9), PLACE_3(12), CLOSE(14), WRAP(14), SEAL(14);
        final int ticks;
        Action(int ticks) { this.ticks=ticks; }
    }
    static final Action[] ACTIONS=Action.values();
    private static final String[] NEXT={"dye","roll","roll","pick","place","pick","place","pick","place","close","wrap","seal","take"};
    UUID owner;
    int design, count;
    Direction right=Direction.EAST;
    long start;

    BenchWork(BlockPos pos, BlockState state) { super(Festivals.WORK.get(),pos,state); }
    Action action() { return ACTIONS[count-1]; }

    private void tell(Player player,String key) {
        player.displayClientMessage(Component.translatable("bench.japanese_festivals."+key),true);
    }

    private boolean ready(Player p) {
        return p.hasInfiniteMaterials() || (available(p,DyeItem.byColor(TYPES[design].dye))>=2
                && available(p,Items.GUNPOWDER)>=1 && available(p,Items.PAPER)>=2);
    }

    private int available(Player player, Item item) {
        int total=0;
        for (ItemStack stack:player.getInventory().items) if (stack.is(item)) total+=stack.getCount();
        return total;
    }

    private void consume(Player p, Item item, int left) {
        for (ItemStack stack:p.getInventory().items) {
            if (!stack.is(item)) continue;
            int used=Math.min(left,stack.getCount());
            stack.shrink(used);
            left-=used;
            if (left==0) return;
        }
    }

    void use(Player p,BlockHitResult hit) {
        if (!p.isAlive() || p.isSpectator() || !p.mayBuild() || !p.canInteractWithBlock(worldPosition,0)) return;
        long now=level.getGameTime();
        if (count>0 && !p.getUUID().equals(owner)) {
            if (now-start<1200) { tell(p,"busy"); return; }
            reset();
        }
        if (count>0 && p.isShiftKeyDown() && p.getMainHandItem().isEmpty()) {
            reset();
            tell(p,"cancel");
            return;
        }
        if (!level.isEmptyBlock(worldPosition.above())) { tell(p,"space"); return; }
        if (count==0) {
            if (!(p.getMainHandItem().getItem() instanceof DyeItem dye)) { tell(p,"dye"); return; }
            int index=0;
            while (index<TYPES.length && TYPES[index].dye!=dye.getDyeColor()) index++;
            if (index==TYPES.length) { tell(p,"dye"); return; }
            design=index;
            if (!ready(p)) { tell(p,"missing"); return; }
            owner=p.getUUID();
            right=p.getDirection().getClockWise();
        } else {
            if (now-start<action().ticks) return;
            if (!p.getMainHandItem().isEmpty()) { tell(p,"empty"); return; }
            double side=hit.getLocation().subtract(worldPosition.getCenter()).dot(Vec3.atLowerCornerOf(right.getNormal()));
            // The physical left/right division stays fixed even when the player turns.
            boolean wrongSide=switch(ACTIONS[count-1]) {
                case SET, ROLL, ROLL_AGAIN, PLACE, PLACE_2 -> side>=0;
                case PICK, PICK_2, PICK_3 -> side<0;
                case CLOSE -> side>0;
                case WRAP -> side<0;
                case PLACE_3, SEAL -> false;
            };
            if (wrongSide) {
                tell(p,NEXT[count]);
                return;
            }
            if (count==ACTIONS.length) {
                if (!ready(p)) { tell(p,"missing"); return; }
                if (!p.hasInfiniteMaterials()) {
                    consume(p,DyeItem.byColor(TYPES[design].dye),2);
                    consume(p,Items.GUNPOWDER,1);
                    consume(p,Items.PAPER,2);
                }
                ItemStack result=new ItemStack(Festivals.SHELLS.get(design).get());
                reset();
                result.onCraftedBy(level,p,1);
                p.getInventory().placeItemBackInInventory(result,false);
                p.inventoryMenu.broadcastChanges();
                sound(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT);
                return;
            }
        }
        start=now;
        count++;
        changed();
        sound(switch(action()) {
            case ROLL,ROLL_AGAIN -> SoundEvents.GRINDSTONE_USE;
            case WRAP, SEAL -> SoundEvents.BOOK_PAGE_TURN;
            case CLOSE, SET -> SoundEvents.WOOD_PLACE;
            default -> SoundEvents.BUNDLE_INSERT;
        });
        if (count==1) p.displayClientMessage(Component.translatable("bench.japanese_festivals.start",
                Festivals.SHELLS.get(design).get().getDescription()),true);
        else tell(p,NEXT[count]);
    }

    private void sound(SoundEvent event) {
        level.playSound(null,worldPosition,event,SoundSource.BLOCKS,.46f,1.12f);
    }

    private void reset() { owner=null; count=0; changed(); }
    private void changed() {
        setChanged();
        level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        tag.putInt("Actions",count);
        if (count==0) return;
        tag.putUUID("Worker",owner);
        tag.putInt("Design",design);
        tag.putInt("Right",right.get2DDataValue());
        tag.putLong("Started",start);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        owner=tag.hasUUID("Worker")?tag.getUUID("Worker"):null;
        design=tag.getInt("Design");
        count=tag.getInt("Actions");
        if (owner==null || count<0 || count>ACTIONS.length || design<0 || design>=TYPES.length) count=0;
        right=Direction.from2DDataValue(tag.getInt("Right"));
        start=tag.getLong("Started");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        return saveWithoutMetadata(provider);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
