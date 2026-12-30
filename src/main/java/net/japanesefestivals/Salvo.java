package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
    enum Mode {
        RUN(15), WIDE(4), FAN(2), ALTERNATE(10), SYNC(0), FINALE(7);
        /** Ticks between two shells, or between two groups of the finale, until somebody changes it. */
        final int start;
        Mode(int start) { this.start=start; }
    }
    static final int LIMIT=12,SLOWEST=100;
    static int[] gaps(int[] raw) {
        var out=new int[Mode.values().length];
        for(var m:Mode.values()) out[m.ordinal()]=m.ordinal()<raw.length?Math.clamp(raw[m.ordinal()],0,SLOWEST):m.start;
        return out;
    }
    /** When a shell leaves, how far sideways it breaks and how far from the battery it starts. */
    record Beat(int delay,int offset,int station) {}
    static List<Beat> beats(Mode mode,int gap,List<Integer> loads) {
        int n=loads.size();
        int longest=loads.stream().mapToInt(c->Caliber.of(c).riseTicks).max().orElse(0);
        var beats=new ArrayList<Beat>();
        for(int i=0;i<n;i++) {
            var size=Caliber.of(loads.get(i));
            double lane=n==1?0:2.*i/(n-1)-1;
            int delay=i*gap,offset=0,station=0;
            switch(mode) {
                case RUN -> {}
                case WIDE -> station=(int)Math.round(lane*6*Math.min(10,n-1));
                case FAN -> offset=(int)Math.round(lane*size.height*.83);
                case ALTERNATE -> offset=(i%2==0?-1:1)*(24+i/2*5);
                // The gap lies between the breaks here, so larger shells leave earlier.
                case SYNC -> { offset=(int)Math.round(lane*Math.min(78,16*(n-1)));delay+=longest-size.riseTicks; }
                case FINALE -> {
                    int group=i/4;
                    int count=Math.min(4,n-group*4);
                    offset=(2*(i%4)-count+1)*(12+group*4);
                    delay=group*gap+longest-size.riseTicks;
                }
            }
            beats.add(new Beat(delay,offset,station));
        }
        return beats;
    }
    Salvo() { super(Properties.ofFullCopy(Blocks.SMITHING_TABLE).noOcclusion()); }
    @Override public Magazine newBlockEntity(BlockPos p,BlockState s) { return new Magazine(p,s); }
    static final class Magazine extends BlockEntity {
        final List<Integer> loads=new ArrayList<>();
        Mode mode=Mode.RUN;
        int[] gaps=gaps(new int[0]);
        Direction right=Direction.EAST;
        Magazine(BlockPos p,BlockState s) { super(MAGAZINE.get(),p,s); }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.saveAdditional(tag,provider);
            tag.putIntArray("Loads",loads);
            tag.putInt("Mode",mode.ordinal());
            tag.putIntArray("Gaps",gaps);
            tag.putInt("Right",right.get2DDataValue());
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.loadAdditional(tag,provider);
            loads.clear();
            Arrays.stream(tag.getIntArray("Loads")).limit(LIMIT).filter(Caliber::valid).forEach(loads::add);
            mode=Mode.values()[Math.floorMod(tag.getInt("Mode"),Mode.values().length)];
            gaps=gaps(tag.getIntArray("Gaps"));
            right=Direction.from2DDataValue(tag.getInt("Right"));
        }
        int gap() { return gaps[mode.ordinal()]; }
        // The settings screen reads the block entity on the client.
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) { return saveWithoutMetadata(provider); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
        void changed() {
            setChanged();
            if(level!=null) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        }
        void status(Player p) {
            p.displayClientMessage(Component.translatable("salvo.japanese_festivals."+mode.ordinal())
                .append("  "+loads.size()+" / "+LIMIT),true);
        }

        // Send one schedule in the same server tick. Different flight times share a break beat in SYNC.
        List<Shot> plan(ServerLevel server) {
            var beats=beats(mode,gap(),loads);
            var shots=new ArrayList<Shot>();
            for(int i=0;i<beats.size();i++) {
                int code=loads.get(i),offset=beats.get(i).offset;
                var size=Caliber.of(code);
                var origin=worldPosition.relative(right,beats.get(i).station);
                // Validate the full route before consuming any shell, without loading distant chunks.
                for(int h=1;h<=size.height+1;h++) {
                    var p=origin.above(h).relative(right,(int)Math.round(offset*(h-1.)/size.height));
                    if(!server.isOutsideBuildHeight(p) && (!server.hasChunkAt(p) || !server.isEmptyBlock(p))) return List.of();
                }
                shots.add(new Shot(origin,code,server.random.nextLong(),beats.get(i).delay,offset*right.getStepX(),offset*right.getStepZ(),0));
            }
            return shots;
        }
        boolean fire(ServerLevel server) {
            var shots=plan(server);
            if(shots.isEmpty()) return false;
            loads.clear();
            changed();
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
                    m.changed();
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
        if(!(l.getBlockEntity(pos) instanceof Magazine m)) return InteractionResult.PASS;
        // An empty battery has nothing to fire, so it opens its settings too.
        if(p.isShiftKeyDown() || m.loads.isEmpty()) { if(l.isClientSide) Festivals.settings.accept(pos); }
        else if(l instanceof ServerLevel server && !m.fire(server)) blocked(p);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    private static void blocked(Player p) { p.displayClientMessage(Component.translatable("message.japanese_festivals.blocked"),true); }

    /** What the settings screen sends. The server trusts neither the numbers nor the distance. */
    record Tune(BlockPos pos,Action action,Mode mode,int[] gaps) implements CustomPacketPayload {
        enum Action { SET, FIRE, UNLOAD }
        static final Type<Tune> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ID,"salvo"));
        static final StreamCodec<RegistryFriendlyByteBuf,Tune> CODEC=StreamCodec.of((buf,t)->{
            buf.writeBlockPos(t.pos).writeEnum(t.action).writeEnum(t.mode);
            for(int gap:t.gaps) buf.writeByte(gap);
        },buf->{
            var pos=buf.readBlockPos();
            var action=buf.readEnum(Action.class);
            var mode=buf.readEnum(Mode.class);
            var raw=new int[Mode.values().length];
            for(int i=0;i<raw.length;i++) raw[i]=buf.readUnsignedByte();
            return new Tune(pos,action,mode,Salvo.gaps(raw));
        });
        @Override public Type<Tune> type() { return TYPE; }
    }
    static void tune(ServerPlayer p,Tune t) {
        var level=p.serverLevel();
        if(p.isSpectator() || !level.isLoaded(t.pos) || !p.canInteractWithBlock(t.pos,2) || !p.mayBuild() || !level.mayInteract(p,t.pos)
            || !(level.getBlockEntity(t.pos) instanceof Magazine m)) return;
        if(m.mode!=t.mode || !Arrays.equals(m.gaps,t.gaps)) { m.mode=t.mode;m.gaps=t.gaps.clone();m.changed(); }
        switch(t.action) {
            case SET -> {}
            case FIRE -> { if(!m.loads.isEmpty() && !m.fire(level)) blocked(p); }
            case UNLOAD -> {
                var stacks=m.loads.stream().map(Caliber::shell).toList();
                m.loads.clear();
                m.changed();
                stacks.forEach(s->p.getInventory().placeItemBackInInventory(s));
            }
        }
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
