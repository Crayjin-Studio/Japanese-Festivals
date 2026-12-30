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
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.network.PacketDistributor;
import static net.japanesefestivals.Festivals.*;

/** A frame of tubes that is aimed by hand. It fires tiger tails, star bouquets and crackling florets one piece after another. */
final class FanStand extends Block implements EntityBlock {
    /** Settings of a stand. Saved and sent in this order, so append only. Angles in degrees, times in ticks. */
    enum Dial {
        BEARING(0,345,15,0), TILT(0,60,5,0), ROLL(-60,60,5,0), WIDTH(0,120,5,90), TUBES(1,13,1,7),
        HEIGHT(8,45,1,28), SPEED(50,200,10,100), PACE(0,10,1,2), GAP(10,100,5,40), TURN(0,Turn.values().length-1,1,1);
        final int min,max,step,start;
        Dial(int min,int max,int step,int start) { this.min=min;this.max=max;this.step=step;this.start=start; }
        int fit(int value) {
            if(this==BEARING) value=Math.floorMod(value,360);
            int n=(int)Math.round((Math.clamp((long)value,min,this==BEARING?360:max)-min)/(double)step);
            return this==BEARING?n*step%360:min+n*step;
        }
        int of(int[] dials) { return dials[ordinal()]; }
        static int[] fit(int[] raw) {
            var out=new int[values().length];
            for(var d:values()) out[d.ordinal()]=d.ordinal()<raw.length?d.fit(raw[d.ordinal()]):d.start;
            return out;
        }
    }
    /** Which tube follows which. Left and right as seen when looking the way the stand points. */
    enum Turn {
        TOGETHER, RIGHTWARD, LEFTWARD, WAVE, OUTWARD, INWARD, RANDOM;
        /** Place in the queue of tube "i" out of "n". */
        double place(int i,int n,int round,long seed) {
            double middle=(n-1)*.5;
            return switch(this) {
                case TOGETHER -> 0;
                case RIGHTWARD -> i;
                case LEFTWARD -> n-1-i;
                case WAVE -> round%2==0?i:n-1-i;
                case OUTWARD -> Math.abs(i-middle)-(n%2==0?.5:0);
                case INWARD -> middle-Math.abs(i-middle);
                case RANDOM -> {
                    var order=new ArrayList<Integer>();
                    for(int k=0;k<n;k++) order.add(k);
                    Collections.shuffle(order,new Random(seed*31+round));
                    yield order.indexOf(i);
                }
            };
        }
    }
    static final int LIMIT=16,GROUP=16,ROUNDS=4;
    private static final double MUZZLE=.5;
    private static final VoxelShape BODY=Shapes.or(box(0,0,0,16,6,16),box(2,6,2,14,13,14));

    FanStand() { super(Properties.ofFullCopy(Blocks.SMITHING_TABLE).noOcclusion()); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) { return BODY; }
    @Override public Stand newBlockEntity(BlockPos p,BlockState s) { return new Stand(p,s); }

    // ---- aim, shared by the shots, the model and the settings screen ----

    static Vec3 forward(int[] d) {
        double a=Math.toRadians(Dial.BEARING.of(d));
        return new Vec3(Math.sin(a),0,-Math.cos(a));
    }
    static Vec3 right(int[] d) { var f=forward(d);return new Vec3(-f.z,0,f.x); }
    static Vec3 up(int[] d) {
        double t=Math.toRadians(Dial.TILT.of(d));
        return forward(d).scale(Math.sin(t)).add(0,Math.cos(t),0);
    }
    /** -1 for the leftmost tube, 1 for the rightmost. */
    static double side(int[] d,int i) { int n=Dial.TUBES.of(d);return n==1?0:2.*i/(n-1)-1; }
    /** Angle of a tube inside the plane of the fan. */
    static double angle(int[] d,int i) {
        return Math.toRadians(Math.clamp(Dial.ROLL.of(d)+side(d,i)*Dial.WIDTH.of(d)*.5,-80,80));
    }
    static Vec3 direction(int[] d,int i) {
        double a=angle(d,i);
        return right(d).scale(Math.sin(a)).add(up(d).scale(Math.cos(a)));
    }
    /** Foot of a tube from the middle of the floor of the block. Two staggered rows leave room for thick tubes. */
    static Vec3 foot(int[] d,int i) {
        int n=Dial.TUBES.of(d);
        return right(d).scale(side(d,i)*Math.min(.34,.09*n)).add(forward(d).scale(n<5?0:i%2==0?.1:-.1)).add(0,.36,0);
    }
    static Vec3 mouth(int[] d,int i) { return foot(d,i).add(direction(d,i).scale(MUZZLE)); }

    static final class Stand extends BlockEntity {
        final List<Novelty.Type> loads=new ArrayList<>();
        int[] dials=Dial.fit(new int[0]);
        Stand(BlockPos p,BlockState s) { super(STAND_ENTITY.get(),p,s); }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.saveAdditional(tag,provider);
            tag.putIntArray("Loads",loads.stream().mapToInt(Enum::ordinal).toArray());
            tag.putIntArray("Dials",dials);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.loadAdditional(tag,provider);
            loads.clear();
            var types=Novelty.Type.values();
            Arrays.stream(tag.getIntArray("Loads")).limit(LIMIT).filter(i->i>=0 && i<types.length && types[i].fired())
                .forEach(i->loads.add(types[i]));
            dials=Dial.fit(tag.getIntArray("Dials"));
        }
        // The model and the settings screen read the block entity on the client.
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) { return saveWithoutMetadata(provider); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
        void changed() {
            setChanged();
            if(level!=null) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        }
        void status(Player p) {
            p.displayClientMessage(Component.translatable("stand.japanese_festivals.status",loads.size(),LIMIT),true);
        }
        int add(Novelty.Type type,int count) {
            int n=Math.min(count,LIMIT-loads.size());
            for(int i=0;i<n;i++) loads.add(type);
            if(n>0) changed();
            return n;
        }
        /** One shot per piece, in the order in which they were loaded. */
        List<Shot> plan(long seed) {
            var shots=new ArrayList<Shot>();
            for(int i=0;i<loads.size();i++) shots.add(new Shot(worldPosition,-1-loads.get(i).ordinal(),seed+i*7919L,
                i*ROUNDS*Dial.GAP.of(dials),i*ROUNDS,0,0,dials.clone()));
            return shots;
        }
        List<ItemStack> unload() {
            var stacks=loads.stream().map(type->new ItemStack(NOVELTIES.get(type.ordinal()).get())).toList();
            loads.clear();
            return stacks;
        }
    }

    /** What the settings screen sends. The server trusts neither the numbers nor the distance. */
    record Tune(BlockPos pos,Action action,int[] dials) implements CustomPacketPayload {
        enum Action { SET, FIRE, UNLOAD }
        static final Type<Tune> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ID,"tune"));
        static final StreamCodec<RegistryFriendlyByteBuf,Tune> CODEC=StreamCodec.of((buf,t)->{
            buf.writeBlockPos(t.pos).writeEnum(t.action);
            write(buf,t.dials);
        },buf->new Tune(buf.readBlockPos(),buf.readEnum(Action.class),read(buf)));
        @Override public Type<Tune> type() { return TYPE; }
    }
    static void write(RegistryFriendlyByteBuf buf,int[] dials) {
        buf.writeByte(dials==null?0:dials.length);
        if(dials!=null) for(int v:dials) buf.writeShort(v);
    }
    /** Null when there are none. */
    static int[] read(RegistryFriendlyByteBuf buf) {
        int n=buf.readUnsignedByte();
        if(n==0) return null;
        var raw=new int[n];
        for(int i=0;i<n;i++) raw[i]=buf.readShort();
        return Dial.fit(raw);
    }
    static void tune(ServerPlayer p,Tune t) {
        var level=p.serverLevel();
        if(p.isSpectator() || !level.isLoaded(t.pos) || !p.canInteractWithBlock(t.pos,2) || !p.mayBuild() || !level.mayInteract(p,t.pos)
            || !(level.getBlockEntity(t.pos) instanceof Stand stand)) return;
        if(t.dials!=null && !Arrays.equals(stand.dials,t.dials)) { stand.dials=t.dials.clone();stand.changed(); }
        switch(t.action) {
            case SET -> {}
            case FIRE -> { if(!stand.loads.isEmpty() && !fire(level,t.pos)) blocked(p); }
            case UNLOAD -> {
                var stacks=stand.unload();
                stand.changed();
                stacks.forEach(s->p.getInventory().placeItemBackInInventory(s));
            }
        }
    }
    private static void blocked(Player p) { p.displayClientMessage(Component.translatable("message.japanese_festivals.blocked"),true); }

    /** Lights this stand and every loaded one that touches it, each with its own settings. */
    static boolean fire(ServerLevel level,BlockPos start) {
        var seen=new HashSet<BlockPos>();
        var next=new ArrayDeque<>(List.of(start));
        boolean lit=false;
        while(!next.isEmpty() && seen.size()<GROUP) {
            var pos=next.poll();
            if(seen.contains(pos) || !level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof Stand stand)) continue;
            seen.add(pos);
            for(var side:Direction.Plane.HORIZONTAL) next.add(pos.relative(side));
            if(stand.loads.isEmpty() || !level.getBlockState(pos.above()).getCollisionShape(level,pos.above()).isEmpty()) continue;
            for(var shot:stand.plan(level.random.nextLong()))
                PacketDistributor.sendToPlayersNear(level,null,pos.getX(),pos.getY(),pos.getZ(),320,shot);
            stand.loads.clear();
            stand.changed();
            lit=true;
        }
        if(lit) level.playSound(null,start,Festivals.sound(Cue.IGNITE),SoundSource.BLOCKS,1,.9f);
        return lit;
    }

    @Override public void setPlacedBy(Level l,BlockPos pos,BlockState s,LivingEntity who,ItemStack stack) {
        if(l.isClientSide || !(l.getBlockEntity(pos) instanceof Stand stand)) return;
        // A stand set next to another one takes over its settings.
        for(var side:Direction.Plane.HORIZONTAL) if(l.getBlockEntity(pos.relative(side)) instanceof Stand other) {
            stand.dials=other.dials.clone();
            stand.changed();
            return;
        }
        if(who!=null) stand.dials[Dial.BEARING.ordinal()]=bearing(who);
        stand.changed();
    }
    static int bearing(LivingEntity who) { return Dial.BEARING.fit(Math.round(Mth.wrapDegrees(who.getYRot()+180))); }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level l,BlockPos pos,
            Player p,InteractionHand hand,BlockHitResult hit) {
        if(!(stack.getItem() instanceof Novelty item)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l instanceof ServerLevel && l.getBlockEntity(pos) instanceof Stand stand) {
            if(!item.type.fired()) p.displayClientMessage(Component.translatable("stand.japanese_festivals.wrong"),true);
            else {
                int n=stand.add(item.type,stack.getCount());
                if(n>0) {
                    stack.consume(n,p);
                    l.playSound(null,pos,SoundEvents.CROSSBOW_LOADING_END.value(),SoundSource.BLOCKS,.8f,.9f);
                }
                stand.status(p);
            }
        }
        return ItemInteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player p,BlockHitResult h) {
        if(!(l.getBlockEntity(pos) instanceof Stand stand)) return InteractionResult.PASS;
        // An empty stand has nothing to fire, so it opens its settings too.
        if(p.isShiftKeyDown() || stand.loads.isEmpty()) { if(l.isClientSide) Festivals.settings.accept(pos); }
        else if(l instanceof ServerLevel server && !fire(server,pos)) blocked(p);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected void neighborChanged(BlockState s,Level l,BlockPos p,Block b,BlockPos from,boolean moving) {
        if(l instanceof ServerLevel server && l.hasNeighborSignal(p)) fire(server,p);
    }
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving) {
        if(!next.is(this) && !l.isClientSide && l.getBlockEntity(p) instanceof Stand stand) stand.unload().forEach(stack->popResource(l,p,stack));
        super.onRemove(s,l,p,next,moving);
    }
}
