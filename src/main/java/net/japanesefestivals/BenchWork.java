package net.japanesefestivals;

import java.util.*;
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
import net.japanesefestivals.FireworkBench.Tool;
import static net.japanesefestivals.Festivals.*;

final class BenchWork extends BlockEntity {
    static final Shell[] TYPES=Shell.values();
    // Every non-empty state represents inputs already paid for. The same state determines
    // both the next legal gesture and exactly what can be recovered on removal.
    enum Stage {
        EMPTY(null,0,""),
        TINT(Tool.TRAY,7,"powder"), MIX(Tool.TRAY,8,"roll"), ROLLED(Tool.TRAY,14,"again"), READY(Tool.TRAY,14,"scoop"),
        SCOOP_ONE(Tool.TRAY,10,"scoop"), SCOOP_TWO(Tool.TRAY,10,"scoop"), SCOOP_THREE(Tool.TRAY,10,"dye"),
        SHEET(Tool.MOLD,7,"press"), PRESSED(Tool.MOLD,13,"take_case"),
        CASE(Tool.RACK,7,"stars"), FIRST(Tool.RACK,12,"stars"), SECOND(Tool.RACK,12,"stars"), PACKED(Tool.RACK,12,"take_filled"),
        OPEN(Tool.WHEEL,8,"close"), JOINED(Tool.WHEEL,14,"paper"), MOUNTED(Tool.WHEEL,7,"paper"),
        PAPER(Tool.WHEEL,7,"left"), HALF(Tool.WHEEL,14,"right"), FINISHED(Tool.WHEEL,14,"take");
        final FireworkBench.Tool tool;
        final int ticks;
        final String hint;
        Stage(FireworkBench.Tool tool,int ticks,String hint) { this.tool=tool; this.ticks=ticks; this.hint=hint; }
    }
    final FireworkBench.Tool tool;
    Stage stage=Stage.EMPTY;
    UUID owner;
    int design;
    Direction right=Direction.EAST;
    long start;

    BenchWork(BlockPos pos,BlockState state) {
        super(WORK.get(),pos,state);
        tool=((FireworkBench)state.getBlock()).tool;
    }

    private void tell(Player p,String key) {
        p.displayClientMessage(Component.translatable("bench.japanese_festivals."+key),true);
    }

    private void change(Player p,Stage next,SoundEvent sound) {
        owner=p.getUUID();
        start=level.getGameTime();
        right=p.getDirection().getClockWise();
        stage=next;
        setChanged();
        level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        level.playSound(null,worldPosition,sound,SoundSource.BLOCKS,.46f,1.12f);
        if(next!=Stage.EMPTY) tell(p,next.hint);
    }

    private void put(Player p,int amount,Stage next) {
        p.getMainHandItem().consume(amount,p);
        change(p,next,SoundEvents.BUNDLE_INSERT);
    }

    private void collect(Player p) {
        var stacks=contents();
        change(p,Stage.EMPTY,SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT);
        stacks.forEach(stack->p.getInventory().placeItemBackInInventory(stack,false));
    }

    List<ItemStack> contents() { return contents(stage,design); }

    static List<ItemStack> contents(Stage stage,int design) {
        ItemStack dye=new ItemStack(DyeItem.byColor(TYPES[design].dye),2);
        return switch(stage) {
            case EMPTY,SCOOP_THREE -> List.of();
            case TINT -> List.of(dye);
            case MIX,ROLLED,READY -> List.of(dye,new ItemStack(Items.GUNPOWDER));
            case SCOOP_ONE -> List.of(STARS.get().ofDesign(design).copyWithCount(2));
            case SCOOP_TWO -> List.of(STARS.get().ofDesign(design));
            case SHEET -> List.of(new ItemStack(Items.PAPER));
            case PRESSED,CASE -> List.of(new ItemStack(CASING.get()));
            case FIRST,SECOND -> List.of(new ItemStack(CASING.get()),STARS.get().ofDesign(design).copyWithCount(stage==Stage.FIRST?1:2));
            case PACKED,OPEN -> List.of(FILLED.get().ofDesign(design));
            case MOUNTED,JOINED -> List.of(BARE.get().ofDesign(design));
            case PAPER,HALF -> List.of(BARE.get().ofDesign(design),new ItemStack(Items.PAPER));
            case FINISHED -> List.of(new ItemStack(SHELLS.get(design).get()));
        };
    }

    void use(Player p,BlockHitResult hit) {
        if(!p.isAlive() || p.isSpectator() || !p.mayBuild() || !p.canInteractWithBlock(worldPosition,0)) return;
        if(tool!=Tool.RACK) {
            // Old worlds: dismantle the obsolete base and recover all paid inputs via onRemove.
            level.destroyBlock(worldPosition,true,p);
            return;
        }
        if(level.getGameTime()-start<stage.ticks) return;
        ItemStack hand=p.getMainHandItem();
        if(stage==Stage.EMPTY) {
            if(hand.is(CASING.get())) put(p,1,Stage.CASE);
            else tell(p,"case");
            return;
        }
        if(!p.getUUID().equals(owner) && level.getGameTime()-start<1200) { tell(p,"busy"); return; }
        if(hand.isEmpty() && (p.isShiftKeyDown() || stage==Stage.PACKED)) {
            collect(p);
            return;
        }
        if((stage==Stage.CASE || stage==Stage.FIRST || stage==Stage.SECOND) && hand.is(STARS.get())) {
            if(stage!=Stage.CASE && design!=ShellPart.design(hand)) { tell(p,"mismatch"); return; }
            design=ShellPart.design(hand);
            put(p,1,stage==Stage.CASE?Stage.FIRST:stage==Stage.FIRST?Stage.SECOND:Stage.PACKED);
            return;
        }
        tell(p,stage.hint);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        tag.putString("Stage",stage.name());
        if(stage==Stage.EMPTY) return;
        tag.putUUID("Worker",owner);
        tag.putInt("Design",design);
        tag.putInt("Right",right.get2DDataValue());
        tag.putLong("Started",start);
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        owner=tag.hasUUID("Worker")?tag.getUUID("Worker"):null;
        design=tag.getInt("Design");
        stage=Stage.EMPTY;
        if(owner==null || design<0 || design>=TYPES.length) { design=0; return; }
        for(Stage saved:Stage.values()) if(saved.tool==tool && saved.name().equals(tag.getString("Stage"))) stage=saved;
        right=Direction.from2DDataValue(tag.getInt("Right"));
        start=tag.getLong("Started");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) { return saveWithoutMetadata(provider); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
