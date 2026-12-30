package net.japanesefestivals;

import com.google.common.collect.ImmutableSet;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import static net.japanesefestivals.Festivals.*;

/** Everything that a festival ground needs besides the fireworks: decoration, kitchens, games, food and trades. */
final class Fair {
    private Fair() {}
    /** In the order of the creative tab. */
    static final Map<String,DeferredBlock<? extends Block>> BLOCK=new LinkedHashMap<>();
    static final Map<String,DeferredItem<? extends Item>> ITEM=new LinkedHashMap<>();
    static Block block(String name) { return BLOCK.get(name).get(); }
    static Item item(String name) { return ITEM.get(name).get(); }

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
    static final List<String> NOREN=List.of("shaved_ice","takoyaki","yakisoba","ikayaki","karaage","goldfish","shooting","masks","headquarters","plain");
    static final List<String> STRIPES=List.of("red","blue","yellow","green","white");
    static final List<String> FLAGS=List.of("festival","fireworks","stalls");
    static {
        // Lights
        VoxelShape hanging=box(4,1,4,12,16,12);
        for(var c:List.of("red","white","yellow")) decor(c+"_festival_lantern",()->cloth().lightLevel(s->14),false,hanging);
        decor("lantern_string",()->cloth().lightLevel(s->13),false,box(0,4,6,16,14,10));
        decor("lantern_pole",()->cloth().lightLevel(s->14),true,Shapes.or(box(7,0,7,9,16,9),box(3,3,3,13,16,13)));
        decor("floodlight",()->metal().lightLevel(s->15),true,Shapes.or(box(7,0,7,9,16,9),box(2,4,2,14,16,14)));
        // Cloth
        for(var c:STRIPES) place(c+"_canopy",()->new Decor.Canopy(cloth()));
        for(var word:NOREN) place(word+"_noren",()->new Decor.Noren(cloth()));
        decor("red_white_curtain",Fair::cloth,false,box(0,0,14,16,16,16));
        decor("ice_flag",Fair::cloth,false,box(1,1,14,15,16,16));
        for(var word:FLAGS) place(word+"_nobori",()->new Decor.Nobori(cloth()));
        decor("blue_sheet",Fair::cloth,true,box(0,0,0,16,.5,16));
        decor("straw_mat",Fair::cloth,true,box(0,0,0,16,1,16));
        // Stalls
        decor("stall_post",Fair::metal,true,box(6,0,6,10,16,10));
        for(var c:List.of("red","blue","wooden")) decor(c+"_stall_counter",Fair::wood,true,box(0,0,0,16,16,16));
        decor("candy_apple_stand",Fair::wood,true,box(1,0,3,15,10,13));
        decor("cotton_candy_rack",Fair::wood,true,box(1,0,5,15,16,11));
        decor("mask_rack",Fair::wood,true,box(0,0,10,16,16,16));
        decor("pinwheel_rack",Fair::wood,true,box(0,0,5,16,16,11));
        decor("ramune_tub",Fair::metal,true,box(1,0,1,15,11,15));
        // Festival square
        place("taiko",()->new Decor.Taiko(wood()));
        decor("yagura_post",Fair::wood,true,box(5,0,5,11,16,11));
        decor("yagura_railing",Fair::wood,true,box(0,0,0,16,14,2));
        decor("festival_bench",Fair::wood,true,box(0,0,2,16,7,14));
        decor("spectator_bench",Fair::metal,true,box(0,0,4,16,8,12));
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
        // Kitchens and games
        for(var dish:Cooker.Dish.values()) place(dish.block,()->new Cooker(dish,metal()));
        place("goldfish_tank",()->new Goldfish.Tank(cloth()));
        place("goldfish_bowl",()->new Goldfish.Bowl(Properties.of().strength(.4f).sound(SoundType.GLASS)));
        place("prize_shelf",()->new Gallery.Shelf(wood()));

        dish("shaved_ice_strawberry",box(5,0,5,11,9,11),64,meal(3,.3f,true,new MobEffectInstance(MobEffects.FIRE_RESISTANCE,400)));
        dish("shaved_ice_melon",box(5,0,5,11,9,11),64,meal(3,.3f,true,new MobEffectInstance(MobEffects.FIRE_RESISTANCE,400)));
        dish("shaved_ice_lemon",box(5,0,5,11,9,11),64,meal(3,.3f,true,new MobEffectInstance(MobEffects.FIRE_RESISTANCE,400)));
        dish("shaved_ice_blue",box(5,0,5,11,9,11),64,meal(3,.3f,true,new MobEffectInstance(MobEffects.FIRE_RESISTANCE,400)));
        dish("takoyaki",box(2,0,4,14,4,12),64,meal(7,.7f,false,null));
        dish("yakisoba",box(2,0,4,14,5,12),64,meal(9,.8f,false,null));
        dish("ikayaki",box(1,0,4,15,3,12),64,meal(7,.8f,false,null));
        dish("karaage",box(4,0,4,12,9,12),64,meal(8,.8f,false,null));
        food("frankfurter",6,.7f,false,null);
        food("candy_apple",6,.5f,true,null);
        food("cotton_candy",2,.1f,true,new MobEffectInstance(MobEffects.MOVEMENT_SPEED,300));
        dish("ramune",box(6,0,6,10,12,10),16,meal(2,.3f,true,new MobEffectInstance(MobEffects.MOVEMENT_SPEED,400)));
        for(var raw:List.of("squid","octopus")) thing(raw,()->new Item(new Item.Properties().food(meal(2,.2f,false,null))));
        for(var raw:List.of("noodles","batter")) thing(raw,()->new Item(new Item.Properties()));
        thing("poi",Goldfish.Poi::new);
        for(var breed:Goldfish.Breed.values()) thing(breed.item,()->new Item(new Item.Properties().stacksTo(16)));
        thing("cork_rifle",Gallery.Rifle::new);
        thing("cork",()->new Item(new Item.Properties()));
        for(var mask:List.of("fox_mask","hyottoko_mask","oni_mask")) thing(mask,Mask::new);
        thing("pinwheel",()->new Item(new Item.Properties()));
        thing("festival_fan",()->new Item(new Item.Properties()));
        thing("remote_igniter",Igniter::new);
    }
    private static FoodProperties meal(int food,float filling,boolean always,MobEffectInstance effect) {
        var b=new FoodProperties.Builder().nutrition(food).saturationModifier(filling);
        if(always) b.alwaysEdible();
        if(effect!=null) b.effect(()->new MobEffectInstance(effect),1);
        return b.build();
    }
    private static void food(String name,int food,float filling,boolean always,MobEffectInstance effect) {
        thing(name,()->new Item(new Item.Properties().food(meal(food,filling,always,effect))));
    }
    /** Food that can also be set down as a block. */
    private static void dish(String name,VoxelShape shape,int stack,FoodProperties meal) {
        boolean drink=name.equals("ramune");
        var block=BLOCKS.register(name,()->new Served(Properties.of().instabreak().sound(drink?SoundType.GLASS:SoundType.WOOL).pushReaction(PushReaction.DESTROY),drink,shape));
        BLOCK.put(name,block);
        ITEM.put(name,ITEMS.register(name,()->new Served.Portion(block.get(),drink,new Item.Properties().stacksTo(stack).food(meal))));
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
    private static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,ID);
    static final DeferredHolder<StructurePieceType,StructurePieceType> VENUE_PIECE=PIECES.register("fireworks_venue",()->(context,tag)->new Venue.Site(tag));

    static void register(IEventBus bus) {
        MOVING.register(bus);
        POINTS.register(bus);
        PROFESSIONS.register(bus);
        STRUCTURES.register(bus);
        PIECES.register(bus);
    }
}
