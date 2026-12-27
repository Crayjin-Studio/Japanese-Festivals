package net.japanesefestivals;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.japanesefestivals.FireworkBench.Tool;
import net.japanesefestivals.BenchWork.Stage;
import static net.japanesefestivals.BenchWork.Stage.*;
import static net.japanesefestivals.Festivals.*;

/** The offhand stack owns all paid inputs. No player cache or world position is needed. */
final class HandTool extends Item {
    final Tool tool;
    HandTool(Tool tool) {
        super(new Properties().stacksTo(1));
        this.tool=tool;
    }

    record Progress(Stage stage,int design,long started) {
        static final Progress EMPTY_TOOL=new Progress(EMPTY,0,0);
        boolean busy(long now) {
            return now>=started && now-started<stage.ticks;
        }
    }

    Progress read(ItemStack stack) {
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(!tag.contains("Work")) return Progress.EMPTY_TOOL;
        int design=tag.getInt("Design");
        if(design<0 || design>=SHELLS.size()) return Progress.EMPTY_TOOL;
        for(Stage stage:Stage.values())
            if(stage.tool==tool && stage.name().equals(tag.getString("Work")))
                return new Progress(stage,design,tag.getLong("Started"));
        return Progress.EMPTY_TOOL;
    }

    private String hint(Stage stage) {
        if(stage!=EMPTY) return stage.hint;
        return switch(tool) {
            case TRAY -> "dye";
            case MOLD -> "sheet";
            case WHEEL -> "mount";
            default -> throw new IllegalStateException();
        };
    }
    private Component instruction(Stage stage) {
        return Component.translatable("bench.japanese_festivals."+hint(stage));
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        var work=read(stack);
        lines.add(Component.translatable("bench.japanese_festivals.offhand"));
        if(work.stage!=EMPTY && work.stage!=SCOOP_THREE && tool!=Tool.MOLD)
            lines.add(Component.translatable("bench.japanese_festivals."+SHELLS.get(work.design).getId().getPath()));
        lines.add(instruction(work.stage));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(hand==InteractionHand.MAIN_HAND) {
            // Swap the whole stack, preserving any project already in the other hand.
            var previous=player.getOffhandItem();
            player.setItemInHand(InteractionHand.OFF_HAND,stack);
            if(!level.isClientSide) player.displayClientMessage(instruction(read(stack).stage),true);
            return InteractionResultHolder.consume(previous);
        }
        if(!level.isClientSide && player.isAlive() && !player.isSpectator() && player.mayBuild())
            work(player,stack);
        return InteractionResultHolder.consume(stack);
    }

    private void next(Player p,ItemStack stack,Stage stage,int design,SoundEvent sound) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{
            if(stage==EMPTY) {
                tag.remove("Work");tag.remove("Design");tag.remove("Started");
            } else {
                tag.putString("Work",stage.name());
                tag.putInt("Design",design);
                tag.putLong("Started",p.level().getGameTime());
            }
        });
        p.level().playSound(null,p.blockPosition(),sound,SoundSource.PLAYERS,.46f,1.12f);
        if(stage!=EMPTY) p.displayClientMessage(instruction(stage),true);
    }

    private void put(Player p,ItemStack stack,int count,Stage stage,int design) {
        p.getMainHandItem().consume(count,p);
        next(p,stack,stage,design,SoundEvents.BUNDLE_INSERT);
    }

    private void take(Player p,ItemStack stack,Progress work) {
        var output=BenchWork.contents(work.stage,work.design);
        next(p,stack,EMPTY,0,SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT);
        for(var item:output) {
            if(work.stage==FINISHED) {
                if(p.getMainHandItem().is(GAUGE.get())) Caliber.read(p.getMainHandItem()).apply(item);
                item.onCraftedBy(p.level(),p,1);
            }
            p.getInventory().placeItemBackInInventory(item,false);
        }
    }

    private void work(Player p,ItemStack stack) {
        Progress progress=read(stack);
        if(progress.busy(p.level().getGameTime())) return;
        int design=progress.design;
        Stage stage=progress.stage;
        var hand=p.getMainHandItem();
        if(stage==EMPTY || stage==SCOOP_THREE) {
            // Split legacy stacks before writing progress to a single tool.
            if(stack.getCount()>1) p.getInventory().placeItemBackInInventory(stack.split(stack.getCount()-1),false);
            if(tool==Tool.TRAY && hand.getItem() instanceof DyeItem dye && (hand.getCount()>=2 || p.hasInfiniteMaterials())) {
                for(int i=0;i<BenchWork.TYPES.length;i++)
                    if(BenchWork.TYPES[i].dye==dye.getDyeColor() && (i>=10)==p.isShiftKeyDown()) {
                        put(p,stack,2,TINT,i);
                        return;
                    }
            }
            if(tool==Tool.MOLD && hand.is(Items.PAPER)) { put(p,stack,1,SHEET,0);return; }
            if(tool==Tool.WHEEL && (hand.is(FILLED.get()) || hand.is(BARE.get()))) {
                put(p,stack,1,hand.is(FILLED.get())?OPEN:MOUNTED,ShellPart.design(hand));
                return;
            }
        } else if(p.isShiftKeyDown() && hand.isEmpty() && stage!=SCOOP_ONE && stage!=SCOOP_TWO) {
            take(p,stack,progress);
            return;
        } else switch(stage) {
            case TINT -> { if(hand.is(Items.GUNPOWDER)) { put(p,stack,1,MIX,design);return; } }
            case MIX,ROLLED -> {
                if(hand.isEmpty()) {
                    next(p,stack,stage==MIX?ROLLED:READY,design,SoundEvents.GRINDSTONE_USE);
                    return;
                }
            }
            case READY,SCOOP_ONE,SCOOP_TWO -> {
                if(hand.is(SCOOP.get())) {
                    next(p,stack,stage==READY?SCOOP_ONE:stage==SCOOP_ONE?SCOOP_TWO:SCOOP_THREE,
                        design,SoundEvents.BUNDLE_REMOVE_ONE);
                    p.getInventory().placeItemBackInInventory(STARS.get().ofDesign(design),false);
                    return;
                }
            }
            case SHEET -> {
                if(hand.isEmpty()) { next(p,stack,PRESSED,0,SoundEvents.WOOD_PLACE);return; }
            }
            case OPEN -> {
                if(hand.isEmpty()) { next(p,stack,JOINED,design,SoundEvents.WOOD_PLACE);return; }
            }
            case JOINED,MOUNTED -> {
                if(hand.isEmpty()) { take(p,stack,progress);return; }
                if(hand.is(Items.PAPER)) { put(p,stack,1,PAPER,design);return; }
            }
            case PAPER,HALF -> {
                if(hand.is(BRUSH.get())) {
                    next(p,stack,stage==PAPER?HALF:FINISHED,design,SoundEvents.BOOK_PAGE_TURN);
                    return;
                }
            }
            case PRESSED,FINISHED -> {
                if(hand.isEmpty() || (stage==FINISHED && hand.is(GAUGE.get()))) { take(p,stack,progress);return; }
            }
            default -> {}
        }
        p.displayClientMessage(instruction(stage),true);
    }
}
