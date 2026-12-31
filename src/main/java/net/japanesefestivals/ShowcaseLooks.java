package net.japanesefestivals;

import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.biome.Biome;

/** Many threads ask for the looks of villagers at once, as when chunks are made in parallel. Development only. */
final class ShowcaseLooks {
    static void tick(Minecraft mc,int k) {
        if(k!=5) return;
        try {
            var biomes=mc.getSingleplayerServer().registryAccess().registryOrThrow(Registries.BIOME).holders().toList();
            Map<?,?> cache=null;
            for(var f:VillagerType.class.getDeclaredFields()) if(f.getName().contains("TYPE_TO_TAG_CACHE")) { f.setAccessible(true);cache=(Map<?,?>)f.get(null); }
            System.out.println("Looks OK cache "+(cache==null?"missing":cache.size()+" of "+net.minecraft.core.registries.BuiltInRegistries.VILLAGER_TYPE.size()));
            int same=0;
            for(var b:biomes) if(VillagerType.byBiome(b)==Keepers.type(b)) same++;
            System.out.println("Looks OK same "+same+" of "+biomes.size());
            System.out.println("Looks OK broken, warm, game "+hammer(biomes,null,false)+", keepers "+hammer(biomes,null,true));
            if(cache!=null) System.out.println("Looks OK broken, cold, game "+hammer(biomes,cache,false)+", keepers "+hammer(biomes,cache,true));
        } catch(Exception e) { throw new IllegalStateException(e); }
        mc.stop();
    }
    private static int hammer(List<Holder.Reference<Biome>> biomes,Map<?,?> cache,boolean ours) throws Exception {
        int bad=0;
        try(var pool=Executors.newFixedThreadPool(4)) {
            for(int n=0;n<4000;n++) {
                if(cache!=null) cache.clear();
                var gate=new CyclicBarrier(4);
                var jobs=new ArrayList<Future<?>>();
                for(int i=0;i<4;i++) { int at=i;jobs.add(pool.submit(()->{ gate.await();for(int j=0;j<8;j++) { var b=biomes.get((at*7+j)%biomes.size());if(ours) Keepers.type(b);else VillagerType.byBiome(b); }return null; })); }
                for(var j:jobs) try { j.get(); } catch(ExecutionException e) { bad++; }
            }
        }
        return bad;
    }
}
