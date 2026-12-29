package net.japanesefestivals;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import static net.japanesefestivals.Festivals.*;

final class Novelty extends Item {
    enum Type {
        NIAGARA, LETTERS, PICTURE, WHEEL, FOUNTAIN, ARCH, JET, MOUSE,
        SENKO, SUSUKI, RAINBOW,
        TIGER_TAIL, STAR_BOUQUET, CRACKLE_FLOWERS;
        boolean handheld() { return this==SENKO || this==SUSUKI || this==RAINBOW; }
        /** Shot from a fan of tubes instead of burning in one place. */
        boolean fired() { return this==TIGER_TAIL || this==STAR_BOUQUET || this==CRACKLE_FLOWERS; }
    }
    final Type type;
    Novelty(Type type) { super(new Properties().stacksTo(16));this.type=type; }

    @Override public InteractionResult useOn(UseOnContext context) {
        if(type.handheld()) return InteractionResult.PASS;
        var p=context.getPlayer();
        var pos=context.getClickedPos();
        Level level=context.getLevel();
        if(p==null || context.getClickedFace()!=Direction.UP ||
                !level.getBlockState(pos).isFaceSturdy(level,pos,Direction.UP) || !level.isEmptyBlock(pos.above()))
            return InteractionResult.FAIL;
        if(level instanceof ServerLevel server) {
            var shot=new Shot(pos,-1-type.ordinal(),level.random.nextLong(),0,0,0,p.getDirection().get2DDataValue());
            PacketDistributor.sendToPlayersNear(server,null,pos.getX(),pos.getY(),pos.getZ(),160,shot);
            context.getItemInHand().consume(1,p);
            level.playSound(null,pos,Festivals.sound(Festivals.Cue.IGNITE),SoundSource.BLOCKS,.66f,1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return type==Type.SENKO?500:190; }
    @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand) {
        var stack=p.getItemInHand(hand);
        if(!type.handheld()) return InteractionResultHolder.pass(stack);
        p.startUsingItem(hand);
        if(!l.isClientSide) l.playSound(null,p.blockPosition(),Festivals.sound(Festivals.Cue.IGNITE),SoundSource.PLAYERS,.4f,1.24f);
        return InteractionResultHolder.consume(stack);
    }
    static int stage(int t) { return t<95?0:t<243?1:t<403?2:3; }
    @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
        if(!(level instanceof ServerLevel server) || !(user instanceof Player p)) return;
        int t=getUseDuration(stack,p)-remaining;
        if(t%19==4) level.playSound(null,p.blockPosition(),SoundEvents.FIRE_AMBIENT,SoundSource.PLAYERS,
            type==Type.SENKO?.085f:.23f,1.6f);
        if(type!=Type.SENKO) return;
        if(t==1 || stage(t)!=stage(t-1))
            p.displayClientMessage(Component.translatable("stage.japanese_festivals."+stage(t)),true);
        double speed=Math.hypot(p.getX()-p.xOld,p.getZ()-p.zOld);
        if(t>10 && (p.isSprinting() || speed>.27 || Math.abs(p.getY()-p.yOld)>.29
                    || Math.abs(net.minecraft.util.Mth.wrapDegrees(p.getYRot()-p.yRotO))>34)) {
            // Every client sees the use end and lets the ball fall from where it hung.
            p.stopUsingItem();
            stack.consume(1,p);
        }
    }
    @Override public void releaseUsing(ItemStack stack,Level level,LivingEntity user,int remaining) {
        if(!level.isClientSide) stack.consume(1,user);
    }
    @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity user) {
        if(!level.isClientSide) stack.consume(1,user);
        return stack;
    }
}
