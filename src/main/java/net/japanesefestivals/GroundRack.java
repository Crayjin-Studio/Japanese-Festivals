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
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.network.PacketDistributor;
import static net.japanesefestivals.Festivals.*;

/**
 * Launch rack for ground pieces. One rack spreads its load along a line, as crews do on a river bank, so that
 * a finale has a low wall of fire under the aerial shells. Touching racks and starmine batteries fire together.
 */
final class GroundRack extends Block implements EntityBlock {
    enum Mode { WALL, CHASE, CENTRE, FAN, CROSS, FROM_LEFT, FROM_RIGHT, WAVE }
    static final int LIMIT=16,GROUP=8,SPAN=168,BANK=208;
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty LOAD=IntegerProperty.create("load",0,4);
    private static final VoxelShape BODY=box(0,0,0,16,10,16);

    GroundRack() {
        super(Properties.ofFullCopy(Blocks.SMITHING_TABLE).noOcclusion());
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(LOAD,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING,LOAD); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) { return BODY; }
    // The row runs left to right as seen by whoever places the rack.
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(FACING,c.getHorizontalDirection());
    }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACING,r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override public Rack newBlockEntity(BlockPos p,BlockState s) { return new Rack(p,s); }

    static boolean accepts(Novelty.Type type) { return !type.handheld(); }
    /** Blocks of the row that one piece fills. */
    static double width(Novelty.Type type) {
        return switch(type) {
            case NIAGARA -> 29;
            case ARCH -> 13;
            case PICTURE -> 12;
            case LETTERS -> 9;
            case WHEEL -> 7;
            case FOUNTAIN -> 5.5;
            case JET -> 4.5;
            // Neighbouring fans cross above the gap between them.
            case TIGER_TAIL -> 13;
            case STAR_BOUQUET -> 11;
            case CRACKLE_FLOWERS -> 10;
            default -> 4;
        };
    }
    private static boolean tube(Novelty.Type type) { return type==Novelty.Type.FOUNTAIN || type==Novelty.Type.JET; }

    static final class Rack extends BlockEntity {
        final List<Novelty.Type> loads=new ArrayList<>();
        Mode mode=Mode.WALL;
        Rack(BlockPos p,BlockState s) { super(RACK_ENTITY.get(),p,s); }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.saveAdditional(tag,provider);
            tag.putIntArray("Loads",loads.stream().mapToInt(Enum::ordinal).toArray());
            tag.putInt("Mode",mode.ordinal());
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.loadAdditional(tag,provider);
            loads.clear();
            var types=Novelty.Type.values();
            Arrays.stream(tag.getIntArray("Loads")).limit(LIMIT).filter(i->i>=0 && i<types.length && accepts(types[i]))
                .forEach(i->loads.add(types[i]));
            mode=Mode.values()[Math.floorMod(tag.getInt("Mode"),Mode.values().length)];
        }
        void status(Player p) {
            p.displayClientMessage(Component.translatable("ground.japanese_festivals."+mode.ordinal())
                .append("  "+loads.size()+" / "+LIMIT),true);
        }
        void changed() {
            setChanged();
            int show=(loads.size()+3)/4;
            if(level!=null && getBlockState().getValue(LOAD)!=show)
                level.setBlock(worldPosition,getBlockState().setValue(LOAD,show),2);
        }
        int add(Novelty.Type type,int count) {
            int n=Math.min(count,LIMIT-loads.size());
            for(int i=0;i<n;i++) loads.add(type);
            if(n>0) changed();
            return n;
        }
    }

    /** Racks that touch each other, from one end of the row to the other. */
    static List<Rack> row(Level level,BlockPos start) {
        var found=new LinkedHashMap<BlockPos,Rack>();
        var next=new ArrayDeque<>(List.of(start));
        while(!next.isEmpty() && found.size()<GROUP) {
            var pos=next.poll();
            if(found.containsKey(pos) || !level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof Rack rack)) continue;
            found.put(pos,rack);
            for(var side:Direction.Plane.HORIZONTAL) next.add(pos.relative(side));
        }
        return new ArrayList<>(found.values());
    }

    /** Spread different pieces evenly over the row instead of leaving them in loading order. */
    static List<Novelty.Type> weave(List<Novelty.Type> loads) {
        var count=new EnumMap<Novelty.Type,Integer>(Novelty.Type.class);
        loads.forEach(t->count.merge(t,1,Integer::sum));
        record Slot(double at,Novelty.Type type) {}
        var slots=new ArrayList<Slot>();
        count.forEach((type,n)->{ for(int i=0;i<n;i++) slots.add(new Slot((i+.5)/n,type)); });
        slots.sort(Comparator.comparingDouble(Slot::at).thenComparing(Slot::type));
        return slots.stream().map(Slot::type).toList();
    }

    static List<Shot> plan(ServerLevel level,BlockPos centre,Direction right,Mode mode,List<Novelty.Type> loads) {
        var pieces=weave(loads);
        int n=pieces.size();
        double total=pieces.stream().mapToDouble(GroundRack::width).sum(),scale=Math.min(1,(pieces.stream().anyMatch(Novelty.Type::fired)?BANK:SPAN)/total),edge=-total/2;
        int axis=right.getCounterClockWise().get2DDataValue();
        var shots=new ArrayList<Shot>();
        for(int i=0;i<n;i++) {
            var type=pieces.get(i);
            boolean fired=type.fired(),tube=tube(type),turn=mode.ordinal()>=Mode.FROM_LEFT.ordinal();
            boolean fan=mode==Mode.FAN && (tube || fired) || turn && tube;
            double lane=n==1?0:2.*i/(n-1)-1,at=(edge+width(type)/2)*scale;
            edge+=width(type);
            // Ticks between the first and the last piece of the row, and the turn of this one.
            double step=Math.min(5,(fired?56.:80.)/n);
            int span=(int)Math.round(switch(mode) {
                case CHASE -> (n-1)*(double)Math.max(1,Math.min(5,80/n));
                case CENTRE -> Math.min(60,n*2.5);
                case FROM_LEFT,FROM_RIGHT,WAVE -> (n-1)*step;
                default -> 0;
            });
            int delay=(int)Math.round(span*switch(mode) {
                case CENTRE -> Math.abs(lane);
                case FROM_RIGHT -> (1-lane)/2;
                // A fountain burns only once, so a wave of them closes in from both ends.
                case WAVE -> fired?(1+lane)/2:1-Math.abs(lane);
                default -> n==1?0:(1+lane)/2;
            });
            int lean=!tube && !fired?0:fan?(int)Math.round(lane*52):switch(mode) {
                case CROSS -> (i%2==0?1:-1)*(fired?31:24);
                default -> 0;
            };
            // A fan opens from the rack. Longer fans stand on several feet so the tubes do not share one point.
            if(fan) at=lane*Math.min(18,(n-1)*.35);
            int power=switch(type) {
                case FOUNTAIN -> fan?30:26;
                case JET -> 19;
                case TIGER_TAIL -> fan?36:30;
                case STAR_BOUQUET -> fan?27:21;
                case CRACKLE_FLOWERS -> fan?24:18;
                default -> 0;
            };
            var order=mode==Mode.FROM_LEFT?Volley.Order.RIGHTWARD:mode==Mode.FROM_RIGHT?Volley.Order.LEFTWARD:mode==Mode.WAVE?Volley.Order.WAVE
                :mode==Mode.FAN?Volley.Order.SINGLE:mode==Mode.CROSS?Volley.Order.NARROW:Volley.Order.TOGETHER;
            if(fired && !order.aimed()) lean=span;
            // Tall and short tubes alternate, which keeps the top edge of the wall alive.
            if(tube && !fan && i%2==1) power-=5;
            shots.add(new Shot(stand(level,centre,right,at),-1-type.ordinal(),level.random.nextLong(),delay,lean,power,fired?axis+4*order.ordinal():axis));
        }
        return shots;
    }
    /** Ground or water surface near the wanted spot. Blocked places move towards the rack. */
    private static BlockPos stand(ServerLevel level,BlockPos rack,Direction right,double at) {
        for(int step=(int)Math.round(at);step!=0;step-=Integer.signum(step)) {
            var column=rack.relative(right,step);
            if(!level.hasChunkAt(column)) continue;
            // Another rack of the same row holds the tube itself.
            if(level.getBlockState(column).is(GROUND.get())) return column;
            for(int i=0;i<=16;i++) {
                var p=column.above((i%2==0?-1:1)*((i+1)/2)-1);
                boolean floor=level.getBlockState(p).isFaceSturdy(level,p,Direction.UP) || level.getFluidState(p).isSource();
                if(floor && level.isEmptyBlock(p.above()) && level.isEmptyBlock(p.above(2)) && level.isEmptyBlock(p.above(3))) return p;
            }
        }
        return rack;
    }

    /** Fires the whole row with the settings of the rack that was lit. */
    static boolean fire(ServerLevel level,BlockPos pos) {
        if(!(level.getBlockEntity(pos) instanceof Rack lead)) return false;
        var row=row(level,pos);
        var loads=new ArrayList<Novelty.Type>();
        double x=0,z=0;
        for(var rack:row) { loads.addAll(rack.loads);x+=rack.getBlockPos().getX();z+=rack.getBlockPos().getZ(); }
        if(loads.isEmpty()) return false;
        // Start from the rack nearest the middle of the row.
        double mx=x/row.size(),mz=z/row.size();
        var centre=row.stream().map(BlockEntity::getBlockPos)
            .min(Comparator.comparingDouble(p->Math.pow(p.getX()-mx,2)+Math.pow(p.getZ()-mz,2))).orElse(pos);
        if(!level.isEmptyBlock(centre.above())) return false;
        var right=lead.getBlockState().getValue(FACING).getClockWise();
        var shots=plan(level,centre,right,lead.mode,loads);
        for(var rack:row) { rack.loads.clear();rack.changed(); }
        for(var shot:shots) PacketDistributor.sendToPlayersNear(level,null,centre.getX(),centre.getY(),centre.getZ(),320,shot);
        level.playSound(null,centre,Festivals.sound(Cue.IGNITE),SoundSource.BLOCKS,1,.9f);
        return true;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level l,BlockPos pos,
            Player p,InteractionHand hand,BlockHitResult hit) {
        if(!(stack.getItem() instanceof Novelty item) || !accepts(item.type)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l instanceof ServerLevel && l.getBlockEntity(pos) instanceof Rack rack) {
            // A whole stack goes in at once: rows need many.
            int n=rack.add(item.type,stack.getCount());
            if(n>0) {
                stack.consume(n,p);
                l.playSound(null,pos,SoundEvents.CROSSBOW_LOADING_END.value(),SoundSource.BLOCKS,.8f,.9f);
            }
            rack.status(p);
        }
        return ItemInteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player p,BlockHitResult h) {
        if(l instanceof ServerLevel server && l.getBlockEntity(pos) instanceof Rack rack) {
            if(p.isShiftKeyDown()) {
                rack.mode=Mode.values()[(rack.mode.ordinal()+1)%Mode.values().length];
                rack.setChanged();
                rack.status(p);
            } else if(row(server,pos).stream().allMatch(r->r.loads.isEmpty())) rack.status(p);
            else if(!fire(server,pos)) p.displayClientMessage(Component.translatable("message.japanese_festivals.blocked"),true);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected void neighborChanged(BlockState s,Level l,BlockPos p,Block b,BlockPos from,boolean moving) {
        if(l instanceof ServerLevel server && l.hasNeighborSignal(p)) fire(server,p);
    }
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving) {
        if(!next.is(this) && !l.isClientSide && l.getBlockEntity(p) instanceof Rack rack)
            rack.loads.forEach(type->popResource(l,p,new ItemStack(NOVELTIES.get(type.ordinal()).get())));
        super.onRemove(s,l,p,next,moving);
    }
}
