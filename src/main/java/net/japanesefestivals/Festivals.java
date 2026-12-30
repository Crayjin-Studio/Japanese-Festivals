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
    // Keep old block IDs readable, but only the packing stand has a placeable item.
    static final DeferredItem<HandTool> TRAY_ITEM=ITEMS.register("star_tray",()->new HandTool(FireworkBench.Tool.TRAY));
    static final DeferredItem<HandTool> MOLD_ITEM=ITEMS.register("casing_mold",()->new HandTool(FireworkBench.Tool.MOLD));
    static final DeferredItem<HandTool> WHEEL_ITEM=ITEMS.register("wrapping_wheel",()->new HandTool(FireworkBench.Tool.WHEEL));
    static final DeferredItem<BlockItem> RACK_ITEM=ITEMS.registerSimpleBlockItem(RACK);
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
        CHANGING(DyeColor.LIME), HEART(DyeColor.PINK),
        DOUBLE_CORE(DyeColor.WHITE),
        TRIPLE_CORE(DyeColor.RED),
        QUAD_CORE(DyeColor.YELLOW),
        KALEIDOSCOPE(DyeColor.PURPLE),
        WANDERERS(DyeColor.MAGENTA),
        THUNDER(DyeColor.ORANGE),
        SILVER_FALLS(DyeColor.LIGHT_GRAY),
        SUNFLOWER(DyeColor.LIGHT_BLUE),
        BUTTERFLY(DyeColor.LIME),
        CAT(DyeColor.PINK),
        SMILE(DyeColor.BLUE),
        GIANT_SPARKLER(DyeColor.BROWN),
        DRAGON(DyeColor.GREEN),
        RISING_FLOWERS(DyeColor.CYAN),
        GOLDEN_WEEP(DyeColor.BLACK);

        final DyeColor dye;
        Shell(DyeColor dye) { this.dye=dye; }
    }
    static final List<DeferredItem<Item>> SHELLS = Arrays.stream(Shell.values())
        .map(kind -> kind.name().toLowerCase(Locale.ROOT))
        .map(name -> ITEMS.<Item>register(name, () -> new Caliber.SizedItem(16))).toList();
    enum Cue {
        LAUNCH, WHISTLE, BURST, BIG_BURST, RUMBLE, POP, VOLLEY, CRACKLE, SIZZLE, SWARM, ECHO, FACADE, GLASS, SHOJI,
        ROLL(16), SCOOP(16), PRESS(16), PAPER(16), PACK(16), MALLET(16), JOIN(16), TAPE(16), BRUSH(16), IGNITE(24), TAIKO(80), TAIKO_RIM(24), CORK(24);

        final float range;
        Cue() { this(432); }
        Cue(float range) { this.range=range; }
    }
    static final Map<Cue,DeferredHolder<SoundEvent,SoundEvent>> AUDIO=new EnumMap<>(Cue.class);
    static {
        for(var cue:Cue.values()) {
            String name=cue.name().toLowerCase(Locale.ROOT);
            AUDIO.put(cue,SOUNDS.register(name,()->SoundEvent.createFixedRangeEvent(ResourceLocation.fromNamespaceAndPath(ID,name),cue.range)));
        }
    }
    static SoundEvent sound(Cue cue) { return AUDIO.get(cue).get(); }
    static final DeferredItem<Caliber.Gauge> GAUGE=ITEMS.register("gauge",Caliber.Gauge::new);
    static final DeferredBlock<Salvo> SALVO=BLOCKS.register("starmine",Salvo::new);
    static final DeferredItem<BlockItem> SALVO_ITEM=ITEMS.registerSimpleBlockItem(SALVO);
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Salvo.Magazine>> MAGAZINE=ENTITIES.register("starmine",
        () -> BlockEntityType.Builder.of(Salvo.Magazine::new,SALVO.get()).build(null));
    static final DeferredBlock<GroundRack> GROUND=BLOCKS.register("ground_rack",GroundRack::new);
    static final DeferredItem<BlockItem> GROUND_ITEM=ITEMS.registerSimpleBlockItem(GROUND);
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GroundRack.Rack>> RACK_ENTITY=ENTITIES.register("ground_rack",
        () -> BlockEntityType.Builder.of(GroundRack.Rack::new,GROUND.get()).build(null));
    static final DeferredBlock<FanStand> STAND=BLOCKS.register("fan_stand",FanStand::new);
    static final DeferredItem<BlockItem> STAND_ITEM=ITEMS.registerSimpleBlockItem(STAND);
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<FanStand.Stand>> STAND_ENTITY=ENTITIES.register("fan_stand",
        () -> BlockEntityType.Builder.of(FanStand.Stand::new,STAND.get()).build(null));
    static final List<DeferredItem<Novelty>> NOVELTIES=Arrays.stream(Novelty.Type.values())
        .map(type->ITEMS.register(type.name().toLowerCase(Locale.ROOT),()->new Novelty(type))).toList();
    static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    static final DeferredHolder<CreativeModeTab,CreativeModeTab> FAIR_TAB=TABS.register("fair",()->CreativeModeTab.builder()
        .title(net.minecraft.network.chat.Component.translatable("itemGroup.japanese_festivals.fair"))
        .icon(()->new ItemStack(Fair.item("red_festival_lantern")))
        .withTabsBefore(net.minecraft.resources.ResourceKey.create(Registries.CREATIVE_MODE_TAB,ResourceLocation.fromNamespaceAndPath(ID,"main")))
        .displayItems((parameters,out)->Fair.ITEM.forEach((name,item)->{ if(!name.equals("remote_igniter")) out.accept(item.get()); })).build());
    static final DeferredHolder<CreativeModeTab,CreativeModeTab> TAB=TABS.register("main",()->CreativeModeTab.builder()
        .title(net.minecraft.network.chat.Component.translatable("itemGroup.japanese_festivals"))
        .icon(()->Caliber.shell(Shell.NISHIKI.ordinal()))
        .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
        .displayItems((parameters,out)->{
            // Stations and tools, ground and hand fireworks, finished shells by size, then work in progress.
            for(var item:List.of(BENCH_ITEM,TRAY_ITEM,MOLD_ITEM,RACK_ITEM,WHEEL_ITEM,SCOOP,BRUSH,GAUGE,TUBE,SALVO_ITEM,GROUND_ITEM,STAND_ITEM)) out.accept(item.get());
            out.accept(Fair.item("remote_igniter"));
            NOVELTIES.forEach(item->out.accept(item.get()));
            for(var size:Caliber.ORDER) for(int i=0;i<SHELLS.size();i++) out.accept(Caliber.shell(i+32*size.ordinal()));
            out.accept(CASING.get());
            for(var part:List.of(STARS,FILLED,BARE)) for(int i=0;i<SHELLS.size();i++) out.accept(part.get().ofDesign(i));
        }).build());
    static Consumer<Shot> receive = shot -> {};
    /** Opens the settings of a fan stand or a starmine battery. Set by the client. */
    static Consumer<BlockPos> settings = pos -> {};

    public Festivals(IEventBus bus,net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON,Festivities.CONFIG);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        SOUNDS.register(bus);
        ENTITIES.register(bus);
        TABS.register(bus);
        Fair.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("5").playToClient(Shot.TYPE, Shot.CODEC,
            (shot, context) -> context.enqueueWork(() -> receive.accept(shot)))
            .playToServer(FanStand.Tune.TYPE, FanStand.Tune.CODEC,
                (tune, context) -> context.enqueueWork(() -> FanStand.tune((net.minecraft.server.level.ServerPlayer)context.player(), tune)))
            .playToServer(Salvo.Tune.TYPE, Salvo.Tune.CODEC,
                (tune, context) -> context.enqueueWork(() -> Salvo.tune((net.minecraft.server.level.ServerPlayer)context.player(), tune))));
    }

    /** "Aim" holds the settings of a fan stand. The rounds that were fired before then travel as "dx". */
    record Shot(BlockPos pos, int kind, long seed,int delay,int dx,int dz,int axis,int[] aim) implements CustomPacketPayload {
        Shot(BlockPos pos,int kind,long seed,int delay,int dx,int dz,int axis) { this(pos,kind,seed,delay,dx,dz,axis,null); }
        Shot(BlockPos pos,int kind,long seed) { this(pos,kind,seed,0,0,0,0); }
        static final Type<Shot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ID,"shot"));
        static final StreamCodec<RegistryFriendlyByteBuf,Shot> CODEC = StreamCodec.of(
            (buf,s) -> { buf.writeBlockPos(s.pos).writeShort(s.kind).writeLong(s.seed).writeShort(s.delay).writeShort(s.dx).writeShort(s.dz).writeByte(s.axis);FanStand.write(buf,s.aim); },
            buf -> new Shot(buf.readBlockPos(),buf.readShort(),buf.readLong(),buf.readShort(),buf.readShort(),buf.readShort(),buf.readByte(),FanStand.read(buf)));
        public Type<Shot> type() { return TYPE; }
    }

    /** How far away, in blocks, a firework is still shown and heard. Neither side needs the chunks in between, or those of the launch site. */
    static final int SIGHT=4096;
    static void show(ServerLevel level,BlockPos from,Shot shot) {
        PacketDistributor.sendToPlayersNear(level,null,from.getX(),from.getY(),from.getZ(),SIGHT,shot);
    }

    static class Mortar extends Block {
        static final IntegerProperty LOAD = IntegerProperty.create("load",0,32*6+SHELLS.size());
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
                    level.setBlockAndUpdate(pos,state.setValue(LOAD,Caliber.code(i,stack)+1));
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
            if (!Caliber.valid(load-1) || !l.canSeeSky(p.above())) return false;
            for(int i=1;i<=Caliber.of(load-1).height+2;i++) if (!l.isEmptyBlock(p.above(i))) return false;
            l.setBlockAndUpdate(p,s.setValue(LOAD,0));
            show(l,p,new Shot(p,load-1,l.random.nextLong()));
            return true;
        }
        protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving) {
            if (!next.is(this) && !l.isClientSide && Caliber.valid(s.getValue(LOAD)-1))
                popResource(l,p,Caliber.shell(s.getValue(LOAD)-1));
            super.onRemove(s,l,p,next,moving);
        }
    }
}
