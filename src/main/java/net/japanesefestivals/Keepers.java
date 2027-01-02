package net.japanesefestivals;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.trading.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.saveddata.maps.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import static net.japanesefestivals.Festivals.*;

/** What the festival trades buy and sell, and the villagers who stay behind their counter. */
@EventBusSubscriber(modid=Festivals.ID)
final class Keepers {
    private Keepers() {}

    private static VillagerTrades.ItemListing sell(ItemStack stack,int price,int uses,int xp) {
        // Offers with more than a full stack cannot be saved.
        return (who,r)->new MerchantOffer(new ItemCost(Items.EMERALD,price),stack.copyWithCount(Math.min(stack.getCount(),stack.getMaxStackSize())),uses,xp,.05f);
    }
    private static VillagerTrades.ItemListing sell(String item,int count,int price,int uses,int xp) { return sell(new ItemStack(Fair.item(item),count),price,uses,xp); }
    private static VillagerTrades.ItemListing buy(ItemLike item,int count,int uses,int xp) {
        return (who,r)->new MerchantOffer(new ItemCost(item,count),new ItemStack(Items.EMERALD),uses,xp,.05f);
    }
    private static VillagerTrades.ItemListing novelty(Novelty.Type type,int count,int price,int xp) { return sell(new ItemStack(NOVELTIES.get(type.ordinal()).get(),count),price,12,xp); }
    /** Every pyrotechnician has a design of their own. */
    private static VillagerTrades.ItemListing shell(Caliber size,int count,int price,int xp) {
        return (who,r)->new MerchantOffer(new ItemCost(Items.EMERALD,price),Caliber.shell(r.nextInt(SHELLS.size())+32*size.ordinal()).copyWithCount(count),6,xp,.05f);
    }
    /** A map to the nearest known launch ground. */
    private static final VillagerTrades.ItemListing MAP=(who,r)->{
        if(!(who.level() instanceof ServerLevel l)) return null;
        var site=Festivities.nearest(l,who.blockPosition());
        if(site==null) return null;
        var map=MapItem.create(l,site.getX(),site.getZ(),(byte)2,true,true);
        MapItem.renderBiomePreviewMap(l,map);
        MapItemSavedData.addTargetDecoration(map,site,"+",MapDecorationTypes.TARGET_X);
        map.set(DataComponents.ITEM_NAME,Component.translatable("filled_map.japanese_festivals.fireworks_venue"));
        return new MerchantOffer(new ItemCost(Items.EMERALD,14),Optional.of(new ItemCost(Items.COMPASS)),map,1,15,.2f);
    };

    private static List<List<VillagerTrades.ItemListing>> menu(String job) {
        return switch(job) {
            case "pyrotechnician" -> List.of(
                List.of(buy(Items.GUNPOWDER,6,16,2),buy(Items.PAPER,24,16,2),novelty(Novelty.Type.SENKO,4,1,1),novelty(Novelty.Type.SUSUKI,3,1,1)),
                List.of(novelty(Novelty.Type.FOUNTAIN,2,2,5),novelty(Novelty.Type.RAINBOW,3,2,5),novelty(Novelty.Type.MOUSE,4,1,5),shell(Caliber.THREE,2,2,5)),
                List.of(shell(Caliber.FIVE,2,3,10),novelty(Novelty.Type.TIGER_TAIL,2,3,10),novelty(Novelty.Type.STAR_BOUQUET,2,3,10),sell(new ItemStack(TUBE.get()),4,6,10)),
                List.of(shell(Caliber.SEVEN,2,5,15),shell(Caliber.TEN,1,6,15),sell(new ItemStack(SALVO_ITEM.get()),9,4,15),MAP),
                List.of(shell(Caliber.TWENTY,1,14,30),shell(Caliber.FORTY,1,34,30),sell("remote_igniter",1,12,3,30)));
            case "shaved_ice_seller" -> List.of(
                List.of(sell("shaved_ice_strawberry",2,1,16,1),sell("shaved_ice_melon",2,1,16,1),sell("shaved_ice_blue",2,1,16,1),buy(Items.ICE,16,16,2)),
                List.of(sell("ramune",3,1,16,5),sell("shaved_ice_lemon",2,1,16,5),buy(Items.SWEET_BERRIES,16,12,8)),
                List.of(sell("cotton_candy",2,1,16,10),buy(Items.SUGAR,24,12,12)),
                List.of(sell("ice_flag",1,2,8,15),sell("shaved_ice_noren",5,3,8,15),sell("ramune_tub",1,4,6,15)),
                List.of(sell("shaved_ice_machine",1,12,3,30),sell("cooler_box",1,4,6,30)));
            case "takoyaki_cook" -> List.of(
                List.of(sell("takoyaki",3,1,16,1),buy(Fair.item("octopus"),4,16,2),buy(Items.WHEAT,20,16,2)),
                List.of(sell("batter",4,1,16,5),sell("candy_apple",2,1,16,5),buy(Items.EGG,16,12,8)),
                List.of(sell("octopus",3,2,12,10),sell("ramune",3,1,16,10)),
                List.of(sell("takoyaki_noren",5,3,8,15),sell("red_canopy",4,4,8,15)),
                List.of(sell("takoyaki_griddle",1,12,3,30),sell("gas_cylinder",1,4,6,30)));
            case "yakisoba_cook" -> List.of(
                List.of(sell("yakisoba",2,1,16,1),buy(Items.CARROT,22,16,2),buy(Items.PORKCHOP,8,16,2)),
                List.of(sell("noodles",4,1,16,5),sell("frankfurter",2,1,16,5)),
                List.of(sell("ramune",3,1,16,10),buy(Items.WHEAT,20,12,12)),
                List.of(sell("yakisoba_noren",5,3,8,15),sell("yellow_canopy",4,4,8,15)),
                List.of(sell("yakisoba_griddle",1,12,3,30),sell("generator",1,8,3,30)));
            case "squid_griller" -> List.of(
                List.of(sell("ikayaki",2,1,16,1),buy(Fair.item("squid"),4,16,2),buy(Items.STICK,32,16,2)),
                List.of(sell("squid",3,1,12,5),sell("frankfurter",2,1,16,5)),
                List.of(sell("ramune",3,1,16,10),buy(Items.COAL,14,12,12)),
                List.of(sell("ikayaki_noren",5,3,8,15),sell("blue_canopy",4,4,8,15)),
                List.of(sell("squid_grill",1,12,3,30),sell("festival_bench",2,4,6,30)));
            case "karaage_cook" -> List.of(
                List.of(sell("karaage",3,1,16,1),buy(Items.CHICKEN,12,16,2),buy(Items.WHEAT,20,16,2)),
                List.of(sell("frankfurter",2,1,16,5),sell("batter",4,1,16,5)),
                List.of(sell("ramune",3,1,16,10),sell("candy_apple",2,1,16,10)),
                List.of(sell("karaage_noren",5,3,8,15),sell("green_canopy",4,4,8,15)),
                List.of(sell("karaage_fryer",1,12,3,30),sell("trash_bins",1,3,6,30)));
            case "goldfish_keeper" -> List.of(
                List.of(sell("poi",1,1,24,1),buy(Items.PAPER,24,16,2)),
                List.of(sell("goldfish_bowl",1,2,8,5),sell("festival_fan",1,1,8,5),buy(Items.STRING,16,12,8)),
                List.of(sell("goldfish_red",1,2,8,10),sell("goldfish_calico",1,3,8,10)),
                List.of(sell("goldfish_popeye",1,5,6,15),sell("goldfish_noren",5,3,8,15)),
                List.of(sell("goldfish_tank",2,8,4,30),sell("red_festival_lantern",3,3,8,30)));
            default -> List.of(
                List.of(sell("cork",6,1,24,1),sell("cork_rifle",1,2,6,2)),
                List.of(sell("pinwheel",1,1,8,5),sell("fox_mask",1,3,6,5),buy(Items.STICK,32,12,8)),
                List.of(sell("hyottoko_mask",1,3,6,10),sell("oni_mask",1,3,6,10)),
                List.of(sell("shooting_noren",5,3,8,15),sell("mask_rack",1,5,4,15),sell("pinwheel_rack",1,5,4,15)),
                List.of(sell("prize_shelf",1,8,4,30),sell("taiko",1,14,2,30)));
        };
    }
    private static List<VillagerTrades.ItemListing> treats(String goods) {
        return switch(goods) {
            case "candy_apple" -> List.of(sell("candy_apple",2,1,24,1),buy(Items.APPLE,12,16,2),buy(Items.SUGAR,24,12,2));
            case "cotton_candy" -> List.of(sell("cotton_candy",2,1,24,1),sell("pinwheel",1,1,8,1),buy(Items.SUGAR,24,16,2));
            case "frankfurter" -> List.of(sell("frankfurter",2,1,24,1),sell("ramune",3,1,16,1),buy(Items.PORKCHOP,8,16,2));
            case "dango" -> List.of(sell("mitarashi_dango",2,1,24,1),sell("green_tea",2,1,16,1),buy(Items.STICK,32,16,2));
            default -> List.of(sell("ramune",3,1,24,1),sell("shaved_ice_blue",2,1,16,1),buy(Items.GLASS_BOTTLE,10,16,2));
        };
    }
    @SubscribeEvent
    static void trades(VillagerTradesEvent event) {
        var key=BuiltInRegistries.VILLAGER_PROFESSION.getKey(event.getType());
        if(!key.getNamespace().equals(ID)) return;
        Int2ObjectMap<List<VillagerTrades.ItemListing>> trades=event.getTrades();
        var menu=menu(key.getPath());
        for(int i=0;i<menu.size();i++) trades.get(i+1).addAll(menu.get(i));
    }

    // ---- villagers who stay at their place ----

    /**
     * Looks of the villagers of every biome. Venues are built by many threads at once, and other mods hang things into
     * {@link VillagerType#byBiome} that only one thread may use at a time. So it is asked for all biomes before the first chunk is made,
     * which also fills what those mods remember, for the villages of the game.
     */
    private static volatile Map<ResourceKey<Biome>,VillagerType> looks=Map.of();
    @SubscribeEvent
    static void starting(ServerAboutToStartEvent event) {
        var all=new HashMap<ResourceKey<Biome>,VillagerType>();
        event.getServer().registryAccess().registryOrThrow(Registries.BIOME).holders().forEach(b->all.put(b.key(),VillagerType.byBiome(b)));
        looks=Map.copyOf(all);
    }
    static VillagerType type(Holder<Biome> biome) { return biome.unwrapKey().map(looks::get).orElse(VillagerType.PLAINS); }

    private static final String TAG="FestivalKeeper";
    /** Someone behind a counter, at a launch site or at the drum. They leave when the block they work at is gone. */
    static Villager hire(ServerLevelAccessor l,String job,Vec3 at,Direction face,BlockPos anchor) {
        var who=EntityType.VILLAGER.create(l.getLevel());
        if(who==null) return null;
        who.moveTo(at.x,at.y,at.z,face.toYRot(),0);
        who.setYHeadRot(face.toYRot());
        who.setYBodyRot(face.toYRot());
        // "trade:goods" is somebody of that trade with a small stall for nothing else.
        int colon=job.indexOf(':');
        String goods=colon<0?null:job.substring(colon+1);
        var profession=job.equals("drummer")?VillagerProfession.NONE:Fair.JOB.get(colon<0?job:job.substring(0,colon)).get();
        who.setVillagerData(new VillagerData(type(l.getBiome(BlockPos.containing(at))),profession,job.equals("drummer")?1:2));
        who.setPersistenceRequired();
        var tag=new CompoundTag();
        tag.putString("Job",job);
        tag.putDouble("X",at.x);
        tag.putDouble("Y",at.y);
        tag.putDouble("Z",at.z);
        tag.putFloat("Face",face.toYRot());
        tag.putLong("Anchor",anchor.asLong());
        who.getPersistentData().put(TAG,tag);
        who.setInvulnerable(true);
        if(!job.equals("drummer")) {
            who.setVillagerXp(VillagerData.getMinXpPerLevel(2));
            // A stall always has its own dish on the table, so nothing on the first two pages is left to chance.
            var offers=new MerchantOffers();
            for(var page:goods==null?menu(job).subList(0,2):List.of(treats(goods))) for(var listing:page) {
                var offer=listing.getOffer(who,who.getRandom());
                if(offer!=null) offers.add(offer);
            }
            who.setOffers(offers);
        }
        l.addFreshEntity(who);
        return who;
    }
    static boolean works(Entity e,String job) { return e.getPersistentData().getCompound(TAG).getString("Job").equals(job); }

    @SubscribeEvent
    static void stay(EntityTickEvent.Pre event) {
        if(!(event.getEntity() instanceof Villager who) || !(who.level() instanceof ServerLevel l) || !who.getPersistentData().contains(TAG)) return;
        var tag=who.getPersistentData().getCompound(TAG);
        var anchor=BlockPos.of(tag.getLong("Anchor"));
        if(who.tickCount%20==1) {
            if(l.isLoaded(anchor) && l.getBlockState(anchor).isAir()) {
                who.getPersistentData().remove(TAG);
                who.setInvulnerable(false);
                who.refreshBrain(l);
                return;
            }
            who.getBrain().stopAll(l,who);
            who.getBrain().removeAllBehaviors();
            if(!tag.getBoolean("Works")) who.getNavigation().stop();
            if(who.isSleeping()) who.stopSleeping();
            if(who.tickCount%2400==1 && who.getOffers().stream().anyMatch(MerchantOffer::needsRestock)) who.restock();
        }
        // The crew of a launch site walks about. Everybody else stays behind a counter.
        boolean works=tag.getString("Job").equals("pyrotechnician") && l.isLoaded(anchor) && Hands.work(l,who,anchor);
        if(works!=tag.getBoolean("Works")) tag.putBoolean("Works",works);
        if(works) return;
        var home=new Vec3(tag.getDouble("X"),tag.getDouble("Y"),tag.getDouble("Z"));
        if(who.position().distanceToSqr(home)>.09) who.teleportTo(home.x,home.y,home.z);
        float face=tag.getFloat("Face");
        if(tag.getString("Job").equals("drummer")) { drum(l,who,anchor);who.setYBodyRot(face);who.setYHeadRot(face);return; }
        // Watch whoever stands in front, without turning the back to the counter.
        var guest=l.getNearestPlayer(who,7);
        float look=face;
        if(guest!=null) look=face+Mth.clamp(Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(guest.getZ()-who.getZ(),guest.getX()-who.getX()))-90-face),-70,70);
        else look+=22*Mth.sin(who.tickCount*.021f+who.getId());
        who.setYHeadRot(Mth.approachDegrees(who.getYHeadRot(),look,7));
        who.setYBodyRot(face);
        who.setYRot(face);
        if(guest!=null) who.setXRot((float)Mth.clamp(-Math.toDegrees(Math.atan2(guest.getEyeY()-who.getEyeY(),guest.distanceTo(who))),-25,25));
    }

    /** Beats of one bar in eighth notes: 2 skin, 1 soft skin, 3 rim. */
    private static final int[][] BARS={{2,0,2,0,2,1,2,0},{2,0,1,1,2,0,3,3},{2,0,2,0,2,1,2,0},{2,2,0,2,2,0,3,0}};
    private static void drum(ServerLevel l,Villager who,BlockPos drum) {
        long day=l.getDayTime()%24000;
        if(day<11500 || day>21500 || l.getGameTime()%5!=0) return;
        long note=l.getGameTime()/5;
        // Eight bars of playing, then a rest.
        if(note/8%14>=8) return;
        int beat=BARS[(int)(note/8%BARS.length)][(int)(note%8)];
        if(beat==0) return;
        Decor.Taiko.beat(l,drum,beat==3,beat==1?.45f:.9f);
        who.swing(note%2==0?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND);
    }
}
