package net.japanesefestivals;

import com.google.common.collect.ImmutableSet;
import java.util.*;
import java.util.function.*;
import net.japanesecuisine.Cuisine;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import static net.japanesefestivals.Festivals.*;

/** Everything that a festival ground needs besides the fireworks: decoration, games and trades. The kitchens and the food come from Japanese Cuisine. */
final class Fair {
    private Fair() {}
    /** In the order of the creative tab. */
    static final Map<String,DeferredBlock<? extends Block>> BLOCK=new LinkedHashMap<>();
    static final Map<String,DeferredItem<? extends Item>> ITEM=new LinkedHashMap<>();
    /** A block of the festival, or else one of the kitchen. */
    static Block block(String name) { return BLOCK.containsKey(name)?BLOCK.get(name).get():Cuisine.block(name); }
    static Item item(String name) { return ITEM.containsKey(name)?ITEM.get(name).get():Cuisine.item(name); }

    private static void place(String name,Supplier<? extends Block> make) {
        var block=BLOCKS.register(name,make);
        BLOCK.put(name,block);
        ITEM.put(name,ITEMS.registerSimpleBlockItem(block));
    }
    private static void thing(String name,Supplier<? extends Item> make) { ITEM.put(name,ITEMS.register(name,make)); }
    private static Properties wood() { return Properties.of().mapColor(MapColor.WOOD).strength(1.5f).sound(SoundType.WOOD).ignitedByLava(); }
    private static Properties metal() { return Properties.of().mapColor(MapColor.METAL).strength(2).sound(SoundType.METAL); }
    private static Properties cloth() { return Properties.of().mapColor(MapColor.WOOL).strength(.4f).sound(SoundType.WOOL).ignitedByLava(); }
    private static VoxelShape box(double a,double b,double c,double d,double e,double f) { return Block.box(a,b,c,d,e,f); }
    private static void decor(String name,Supplier<Properties> p,boolean solid,VoxelShape shape) { place(name,()->new Decor(p.get(),solid,shape)); }

    /** Words on the cloth of a stall, in the order of the texture generator. */
    static final List<String> NOREN=List.of("shaved_ice","takoyaki","yakisoba","ikayaki","karaage","goldfish","shooting","masks","candy_apple","cotton_candy","frankfurter","dango","ramune","headquarters","plain");
    static final List<String> SIGNS=List.of("fireworks","festival","evening");
    static final List<String> STRIPES=List.of("red","blue","yellow","green","white");
    static final List<String> FLAGS=List.of("festival","fireworks","stalls");
    static {
        // Lights
        VoxelShape hanging=box(4,1,4,12,16,12);
        for(var c:List.of("red","white","yellow")) decor(c+"_festival_lantern",()->cloth().lightLevel(s->14),false,hanging);
        decor("lantern_string",()->cloth().lightLevel(s->13),false,box(0,4,6,16,14,10));
        for(var c:List.of("red","white")) decor(c+"_lantern_string",()->cloth().lightLevel(s->13),false,box(0,4,6,16,14,10));
        decor("bulb_string",()->cloth().lightLevel(s->14),false,box(0,9,6,16,16,10));
        decor("lantern_rack",()->wood().lightLevel(s->14),true,box(0,0,5,16,16,11));
        decor("lantern_pole",()->cloth().lightLevel(s->14),true,Shapes.or(box(7,0,7,9,16,9),box(3,3,3,13,16,13)));
        decor("floodlight",()->metal().lightLevel(s->15),true,Shapes.or(box(7,0,7,9,16,9),box(2,4,2,14,16,14)));
        // Cloth
        for(var c:STRIPES) place(c+"_canopy",()->new Decor.Canopy(cloth().lightLevel(s->s.getValue(Decor.Canopy.BULB)?13:0)));
        for(var word:NOREN) place(word+"_noren",()->new Decor.Noren(cloth()));
        decor("red_white_curtain",Fair::cloth,false,box(0,0,14,16,16,16));
        decor("blue_white_curtain",Fair::cloth,false,box(0,0,14,16,16,16));
        for(var word:SIGNS) place(word+"_sign",()->new Decor.Noren(wood(),true,box(0,0,6,16,16,10)));
        decor("ice_flag",Fair::cloth,false,box(1,1,14,15,16,16));
        for(var word:FLAGS) place(word+"_nobori",()->new Decor.Nobori(cloth()));
        for(var c:List.of("pink","blue","yellow")) place(c+"_streamer",()->new Decor.Nobori(cloth(),box(3,0,3,13,16,13)));
        place("blue_sheet",()->new Seat(cloth(),box(0,0,0,16,.5,16)));
        for(var c:List.of("pink","green")) place(c+"_sheet",()->new Seat(cloth(),box(0,0,0,16,.5,16)));
        place("straw_mat",()->new Seat(cloth(),box(0,0,0,16,1,16)));
        // Stalls
        decor("stall_post",Fair::metal,true,box(6,0,6,10,16,10));
        for(var c:List.of("red","blue","yellow","green","wooden")) decor(c+"_stall_counter",Fair::wood,true,box(0,0,0,16,16,16));
        decor("folding_table",Fair::metal,true,box(0,0,1,16,16,15));
        decor("menu_board",Fair::wood,true,box(1,0,5,15,16,11));
        decor("drink_crates",Fair::cloth,true,box(1,0,2,15,16,14));
        decor("candy_apple_stand",Fair::wood,true,box(1,0,3,15,10,13));
        decor("cotton_candy_rack",Fair::wood,true,box(1,0,5,15,16,11));
        decor("mask_rack",Fair::wood,true,box(0,0,10,16,16,16));
        decor("pinwheel_rack",Fair::wood,true,box(0,0,5,16,16,11));
        decor("ramune_tub",Fair::metal,true,box(1,0,1,15,11,15));
        // Festival square
        place("taiko",()->new Decor.Taiko(wood()));
        decor("festival_pole",Fair::wood,true,box(6,0,6,10,16,10));
        decor("yagura_post",Fair::wood,true,box(5,0,5,11,16,11));
        decor("yagura_railing",Fair::wood,true,box(0,0,0,16,14,2));
        place("festival_bench",()->new Seat(wood(),box(0,0,2,16,7,14)));
        place("spectator_bench",()->new Seat(metal(),box(0,0,4,16,8,12)));
        place("folding_chair",()->new Seat(metal(),box(2,0,3,14,8,13)));
        decor("sake_cask",Fair::wood,true,box(1,0,1,15,16,15));
        decor("bamboo_lattice",Fair::wood,true,box(0,0,6,16,16,10));
        decor("festival_board",Fair::wood,true,box(0,0,6,16,16,10));
        decor("trash_bins",Fair::metal,true,box(1,0,3,15,14,13));
        // Venue staff
        decor("barricade",Fair::metal,true,box(0,0,5,16,14,11));
        decor("traffic_cone",Fair::cloth,true,box(4,0,4,12,12,12));
        decor("loudspeaker",Fair::metal,true,Shapes.or(box(7,0,7,9,16,9),box(3,6,3,13,16,13)));
        decor("generator",Fair::metal,true,box(0,0,3,16,12,13));
        decor("gas_cylinder",Fair::metal,true,box(4,0,4,12,15,12));
        decor("cooler_box",Fair::cloth,true,box(1,0,3,15,10,13));
        decor("fire_buckets",Fair::metal,true,box(1,0,4,15,14,12));
        decor("tube_rack",Fair::wood,true,box(0,0,3,16,14,13));
        // Games
        place("goldfish_tank",()->new Goldfish.Tank(cloth()));
        place("goldfish_bowl",()->new Goldfish.Bowl(Properties.of().strength(.4f).sound(SoundType.GLASS)));
        place("prize_shelf",()->new Gallery.Shelf(wood()));

        thing("poi",Goldfish.Poi::new);
        for(var breed:Goldfish.Breed.values()) thing(breed.item,()->new Goldfish.Bag(breed));
        thing("cork_rifle",Gallery.Rifle::new);
        thing("cork",()->new Item(new Item.Properties()));
        for(var mask:List.of("fox_mask","hyottoko_mask","oni_mask")) thing(mask,Mask::new);
        thing("pinwheel",()->new Item(new Item.Properties()));
        thing("festival_fan",()->new Item(new Item.Properties()));
        thing("remote_igniter",Igniter::new);
    }
    /** Paper masks are worn on the face. */
    static final class Mask extends Item implements Equipable {
        Mask() { super(new Properties().stacksTo(1)); }
        @Override public EquipmentSlot getEquipmentSlot() { return EquipmentSlot.HEAD; }
        @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand) { return swapWithEquipmentSlot(this,l,p,hand); }
    }

    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Goldfish.Water>> TANK_ENTITY=ENTITIES.register("goldfish_tank",
        ()->BlockEntityType.Builder.of(Goldfish.Water::new,block("goldfish_tank")).build(null));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Goldfish.Home>> BOWL_ENTITY=ENTITIES.register("goldfish_bowl",
        ()->BlockEntityType.Builder.of(Goldfish.Home::new,block("goldfish_bowl")).build(null));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Gallery.Prizes>> SHELF_ENTITY=ENTITIES.register("prize_shelf",
        ()->BlockEntityType.Builder.of(Gallery.Prizes::new,block("prize_shelf")).build(null));

    private static final DeferredRegister<EntityType<?>> MOVING=DeferredRegister.create(Registries.ENTITY_TYPE,ID);
    static final DeferredHolder<EntityType<?>,EntityType<Gallery.Cork>> CORK_ENTITY=MOVING.register("cork",
        ()->EntityType.Builder.<Gallery.Cork>of(Gallery.Cork::new,MobCategory.MISC).sized(.12f,.12f).clientTrackingRange(4).updateInterval(2).build("cork"));
    static final DeferredHolder<EntityType<?>,EntityType<Seat.Place>> SEAT_ENTITY=MOVING.register("seat",
        ()->EntityType.Builder.<Seat.Place>of(Seat.Place::new,MobCategory.MISC).sized(.2f,.2f).clientTrackingRange(6).updateInterval(20).fireImmune().build("seat"));

    static final DeferredHolder<EntityType<?>,EntityType<Goldfish.Fish>> GOLDFISH_ENTITY=MOVING.register("goldfish",
        ()->EntityType.Builder.<Goldfish.Fish>of(Goldfish.Fish::new,MobCategory.WATER_AMBIENT).sized(.4f,.3f).eyeHeight(.2f).clientTrackingRange(4).build("goldfish"));
    static final DeferredHolder<EntityType<?>,EntityType<Guest>> GUEST_ENTITY=MOVING.register("guest",
        // Both sides work out where a guest is, so nothing has to be sent while they walk.
        ()->EntityType.Builder.<Guest>of(Guest::new,MobCategory.MISC).sized(.6f,1.95f).eyeHeight(1.62f).clientTrackingRange(7).updateInterval(1200).setShouldReceiveVelocityUpdates(false).fireImmune().build("guest"));

    private static final DeferredRegister<PoiType> POINTS=DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE,ID);
    private static final DeferredRegister<VillagerProfession> PROFESSIONS=DeferredRegister.create(Registries.VILLAGER_PROFESSION,ID);
    static final Map<String,DeferredHolder<VillagerProfession,VillagerProfession>> JOB=new LinkedHashMap<>();
    /** Work block of each trade. */
    static final Map<String,Supplier<? extends Block>> SITE=new LinkedHashMap<>();
    static {
        SITE.put("pyrotechnician",BENCH);
        SITE.put("shaved_ice_seller",()->block("shaved_ice_machine"));
        SITE.put("takoyaki_cook",()->block("takoyaki_griddle"));
        SITE.put("yakisoba_cook",()->block("yakisoba_griddle"));
        SITE.put("squid_griller",()->block("squid_grill"));
        SITE.put("karaage_cook",()->block("karaage_fryer"));
        SITE.put("goldfish_keeper",()->block("goldfish_tank"));
        SITE.put("shooting_keeper",()->block("prize_shelf"));
        SITE.forEach((name,site)->{
            var key=ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE,ResourceLocation.fromNamespaceAndPath(ID,name));
            POINTS.register(name,()->new PoiType(ImmutableSet.copyOf(site.get().getStateDefinition().getPossibleStates()),1,1));
            JOB.put(name,PROFESSIONS.register(name,()->new VillagerProfession(name,p->p.is(key),p->p.is(key),ImmutableSet.of(),ImmutableSet.of(),
                switch(name) {
                    case "pyrotechnician" -> sound(Cue.PAPER);
                    case "goldfish_keeper" -> net.minecraft.sounds.SoundEvents.VILLAGER_WORK_FISHERMAN;
                    case "shooting_keeper" -> net.minecraft.sounds.SoundEvents.VILLAGER_WORK_FLETCHER;
                    default -> net.minecraft.sounds.SoundEvents.VILLAGER_WORK_BUTCHER;
                })));
        });
    }
    private static final DeferredRegister<StructureType<?>> STRUCTURES=DeferredRegister.create(Registries.STRUCTURE_TYPE,ID);
    static final DeferredHolder<StructureType<?>,StructureType<Venue>> VENUE=STRUCTURES.register("fireworks_venue",()->()->Venue.CODEC);
    static final DeferredHolder<StructureType<?>,StructureType<Hamlet>> HAMLET=STRUCTURES.register("venue_village",()->()->Hamlet.CODEC);
    private static final DeferredRegister<StructurePlacementType<?>> PLACEMENTS=DeferredRegister.create(Registries.STRUCTURE_PLACEMENT,ID);
    static final DeferredHolder<StructurePlacementType<?>,StructurePlacementType<Spots>> SPOTS=PLACEMENTS.register("level_land",()->()->Spots.CODEC);
    private static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,ID);
    static final DeferredHolder<StructurePieceType,StructurePieceType> VENUE_PIECE=PIECES.register("fireworks_venue",()->(context,tag)->new Venue.Site(tag));
    static final DeferredHolder<StructurePieceType,StructurePieceType> ROAD_PIECE=PIECES.register("venue_road",()->(context,tag)->new Hamlet.Road(tag));

    static void register(IEventBus bus) {
        MOVING.register(bus);
        bus.addListener((net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent e)->e.put(GOLDFISH_ENTITY.get(),Goldfish.Fish.createAttributes().build()));
        POINTS.register(bus);
        PROFESSIONS.register(bus);
        STRUCTURES.register(bus);
        PLACEMENTS.register(bus);
        PIECES.register(bus);
    }
}
