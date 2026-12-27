package net.japanesefestivals;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mod(Festivals.ID)
public class Festivals {
    static final String ID = "japanese_festivals";
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    static final DeferredBlock<Mortar> MORTAR = BLOCKS.register("mortar", () -> new Mortar());
    static final DeferredItem<BlockItem> TUBE = ITEMS.registerSimpleBlockItem(MORTAR);
    static final DeferredBlock<Block> BENCH = BLOCKS.register("firework_bench",
        () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.CRAFTING_TABLE)));
    static final DeferredItem<BlockItem> BENCH_ITEM = ITEMS.registerSimpleBlockItem(BENCH);
    static final DeferredBlock<FireworkBench> TRAY = BLOCKS.register("star_tray", () -> new FireworkBench(FireworkBench.Tool.TRAY));
    static final DeferredBlock<FireworkBench> MOLD = BLOCKS.register("casing_mold", () -> new FireworkBench(FireworkBench.Tool.MOLD));
    static final DeferredBlock<FireworkBench> RACK = BLOCKS.register("packing_stand", () -> new FireworkBench(FireworkBench.Tool.RACK));
    static final DeferredBlock<FireworkBench> WHEEL = BLOCKS.register("wrapping_wheel", () -> new FireworkBench(FireworkBench.Tool.WHEEL));
    static final List<DeferredItem<BlockItem>> TOOLS = List.of(TRAY,MOLD,RACK,WHEEL).stream()
            .map(block -> ITEMS.registerSimpleBlockItem(block)).toList();
    static final DeferredItem<Item> SCOOP = ITEMS.registerSimpleItem("star_scoop",new Item.Properties().stacksTo(1));
    static final DeferredItem<Item> BRUSH = ITEMS.registerSimpleItem("paste_brush",new Item.Properties().stacksTo(1));
    static final DeferredItem<Item> CASING = ITEMS.registerSimpleItem("paper_casing",new Item.Properties());
    static final DeferredItem<ShellPart> STARS = ITEMS.register("star_portion", ShellPart::new);
    static final DeferredItem<ShellPart> FILLED = ITEMS.register("filled_casing", ShellPart::new);
    static final DeferredItem<ShellPart> BARE = ITEMS.register("bare_shell", ShellPart::new);
    static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BenchWork>> WORK = ENTITIES.register("firework_bench",
        () -> BlockEntityType.Builder.of(BenchWork::new, TRAY.get(), MOLD.get(), RACK.get(), WHEEL.get()).build(null));
    // Network byte and saved mortar loads use this order. Append new shells at the end.
    enum Shell {
        SHIRAGIKU(DyeColor.WHITE), PEONY(DyeColor.RED), WILLOW(DyeColor.YELLOW), NISHIKI(DyeColor.PURPLE),
        SENRIN(DyeColor.MAGENTA), PALM(DyeColor.ORANGE), BEES(DyeColor.LIGHT_GRAY), SATURN(DyeColor.LIGHT_BLUE),
        CHANGING(DyeColor.LIME), HEART(DyeColor.PINK);

        final DyeColor dye;
        Shell(DyeColor dye) { this.dye=dye; }
    }
    static final List<DeferredItem<Item>> SHELLS = Arrays.stream(Shell.values())
        .map(kind -> kind.name().toLowerCase(Locale.ROOT))
        .map(name -> ITEMS.registerSimpleItem(name, new Item.Properties().stacksTo(16))).toList();
    static final List<DeferredHolder<SoundEvent,SoundEvent>> AUDIO = List.of("launch","burst","crackle","distant","echo","facade").stream()
        .map(name -> SOUNDS.register(name, () -> SoundEvent.createFixedRangeEvent(ResourceLocation.fromNamespaceAndPath(ID,name), 352))).toList();
    static Consumer<Shot> receive = shot -> {};

    public Festivals(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        SOUNDS.register(bus);
        ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(BENCH_ITEM.get());
                TOOLS.forEach(tool -> event.accept(tool.get()));
                event.accept(SCOOP.get());
                event.accept(BRUSH.get());
                event.accept(CASING.get());
                for (var part:List.of(STARS,FILLED,BARE))
                    for(int i=0;i<SHELLS.size();i++) event.accept(part.get().ofDesign(i));
                event.accept(TUBE.get());
                SHELLS.forEach(i -> event.accept(i.get()));
            }
        });
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").playToClient(Shot.TYPE, Shot.CODEC,
            (shot, context) -> context.enqueueWork(() -> receive.accept(shot))));
    }

    record Shot(BlockPos pos, int kind, long seed) implements CustomPacketPayload {
        static final Type<Shot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ID,"shot"));
        static final StreamCodec<RegistryFriendlyByteBuf,Shot> CODEC = StreamCodec.of(
            (buf,s) -> buf.writeBlockPos(s.pos).writeByte(s.kind).writeLong(s.seed),
            buf -> new Shot(buf.readBlockPos(),buf.readByte(),buf.readLong()));
        public Type<Shot> type() { return TYPE; }
    }

    static class Mortar extends Block {
        static final IntegerProperty LOAD = IntegerProperty.create("load",0,SHELLS.size());
        static final VoxelShape BODY = Shapes.or(box(1,0,1,15,3,15),box(4,3,4,12,16,12));
        Mortar() {
            super(Properties.of().strength(2).sound(SoundType.METAL).noOcclusion());
            registerDefaultState(defaultBlockState().setValue(LOAD,0));
        }
        protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(LOAD); }
        protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) { return BODY; }

        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            for (int i=0;i<SHELLS.size();i++) {
                if (!stack.is(SHELLS.get(i).get())) continue;
                if (state.getValue(LOAD)!=0) return ItemInteractionResult.FAIL;
                if (!level.isClientSide) {
                    level.setBlockAndUpdate(pos,state.setValue(LOAD,i+1));
                    stack.consume(1,player);
                    level.playSound(null,pos,SoundEvents.CROSSBOW_LOADING_END.value(),SoundSource.BLOCKS,1,.7f);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult h) {
            if (s.getValue(LOAD)==0) return InteractionResult.PASS;
            if (l instanceof ServerLevel server && !fire(server,p,s))
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.japanese_festivals.blocked"),true);
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        protected void neighborChanged(BlockState s,Level l,BlockPos p,Block other,BlockPos from,boolean moving) {
            if (l instanceof ServerLevel server && l.hasNeighborSignal(p)) fire(server,p,l.getBlockState(p));
        }
        static boolean fire(ServerLevel l,BlockPos p,BlockState s) {
            int load=s.getValue(LOAD);
            if (load==0 || !l.canSeeSky(p.above())) return false;
            for(int i=1;i<=62;i++) if (!l.isEmptyBlock(p.above(i))) return false;
            l.setBlockAndUpdate(p,s.setValue(LOAD,0));
            PacketDistributor.sendToPlayersNear(l,null,p.getX(),p.getY(),p.getZ(),320,new Shot(p,load-1,l.random.nextLong()));
            return true;
        }
        protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving) {
            if (!next.is(this) && !l.isClientSide && s.getValue(LOAD)>0)
                popResource(l,p,new ItemStack(SHELLS.get(s.getValue(LOAD)-1).get()));
            super.onRemove(s,l,p,next,moving);
        }
    }
}
