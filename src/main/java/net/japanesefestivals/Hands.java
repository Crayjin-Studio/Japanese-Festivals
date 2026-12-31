package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import static net.japanesefestivals.Festivals.*;

/** The crew of a launch site at work: they fetch shells from the stores, carry them to the mortars and batteries, load them, and look after everything else on the way. */
final class Hands {
    private Hands() {}
    private enum Sort { STORE, TUBE, CARE }
    /** Free cells of the ground, so that nobody climbs over the mortars or wanders off through the gate. */
    private record Site(long until,Map<Sort,List<BlockPos>> places,int x0,int y,int z0,int wide,int deep,boolean[] free) {
        int cell(int x,int z) { return x<x0 || z<z0 || x>=x0+wide || z>=z0+deep?-1:(z-z0)*wide+x-x0; }
        /** From every cell that can be reached to the one before it on the way. */
        int[] reach(int start) {
            var from=new int[free.length];
            Arrays.fill(from,-1);
            var queue=new ArrayDeque<Integer>();
            from[start]=start;
            queue.add(start);
            while(!queue.isEmpty()) {
                int a=queue.remove(),x=a%wide,z=a/wide;
                for(var d:Direction.Plane.HORIZONTAL) {
                    int bx=x+d.getStepX(),bz=z+d.getStepZ(),b=bz*wide+bx;
                    if(bx<0 || bz<0 || bx>=wide || bz>=deep || !free[b] || from[b]>=0) continue;
                    from[b]=a;
                    queue.add(b);
                }
            }
            return from;
        }
        Vec3 middle(int cell) { return new Vec3(x0+cell%wide+.5,y,z0+cell/wide+.5); }
        /** Whether somebody can walk straight from one place to the other. */
        private boolean straight(Vec3 a,Vec3 b) {
            double way=a.distanceTo(b);
            for(double t=0;t<=way;t+=.25) for(int side=0;side<4;side++) {
                var q=a.lerp(b,t/Math.max(way,.01));
                int c=cell(Mth.floor(q.x+(side%2==0?-.36:.36)),Mth.floor(q.z+(side<2?-.36:.36)));
                if(c<0 || !free[c]) return false;
            }
            return true;
        }
        /** Corners of the way to a cell. */
        List<Vec3> way(int[] from,int goal) {
            var cells=new ArrayList<Vec3>();
            for(int c=goal;;c=from[c]) { cells.addFirst(middle(c));if(from[c]==c) break; }
            var out=new ArrayList<Vec3>();
            for(int i=0;i<cells.size()-1;) {
                int next=i+1;
                while(next+1<cells.size() && next-i<14 && straight(cells.get(i),cells.get(next+1))) next++;
                out.add(cells.get(next));
                i=next;
            }
            return out;
        }
    }
    /** Where somebody is going, or what they do there since "began". */
    private static final class Chore {
        final Sort sort;
        final BlockPos goal;
        final Vec3 stand;
        final List<Vec3> way;
        int leg;
        Vec3 seen=Vec3.ZERO;
        long began=-1;
        int length;
        Chore(Sort sort,BlockPos goal,Vec3 stand,List<Vec3> way) { this.sort=sort;this.goal=goal;this.stand=stand;this.way=way; }
    }
    private static final Map<Villager,Chore> CHORES=new WeakHashMap<>();
    private static final Map<BlockPos,Site> SITES=new HashMap<>();
    /** Farthest place of a site from the bench at its side. */
    private static final int WIDE=2*Grounds.WIDE;

    private static Sort sort(BlockState s) {
        if(s.is(RACK.get()) || s.is(Blocks.BARREL) || s.is(Fair.block("tube_rack"))) return Sort.STORE;
        if(s.is(MORTAR.get()) || s.is(SALVO.get()) || s.is(STAND.get()) || s.is(GROUND.get())) return Sort.TUBE;
        if(s.is(BENCH.get()) || s.is(Fair.block("fire_buckets")) || s.is(Fair.block("generator")) || s.is(Fair.block("wooden_stall_counter"))) return Sort.CARE;
        return null;
    }
    private static boolean empty(ServerLevel l,BlockPos p) { return l.getBlockState(p).getCollisionShape(l,p).isEmpty(); }
    private static Site site(ServerLevel l,BlockPos bench) {
        long now=l.getGameTime();
        var known=SITES.get(bench);
        if(known!=null && known.until>now && known.until-now<=1200) return known;
        var places=new EnumMap<Sort,List<BlockPos>>(Sort.class);
        for(var s:Sort.values()) places.put(s,new ArrayList<>());
        var box=new int[]{bench.getX(),bench.getZ(),bench.getX(),bench.getZ()};
        for(int cx=bench.getX()-WIDE>>4;cx<=bench.getX()+WIDE>>4;cx++) for(int cz=bench.getZ()-WIDE>>4;cz<=bench.getZ()+WIDE>>4;cz++) {
            var chunk=l.getChunkSource().getChunkNow(cx,cz);
            if(chunk==null) continue;
            for(int i=0;i<256;i++) {
                var p=new BlockPos((cx<<4)+(i&15),bench.getY(),(cz<<4)+(i>>4));
                var sort=sort(chunk.getBlockState(p));
                if(sort==null) continue;
                places.get(sort).add(p);
                box[0]=Math.min(box[0],p.getX());box[1]=Math.min(box[1],p.getZ());box[2]=Math.max(box[2],p.getX());box[3]=Math.max(box[3],p.getZ());
            }
        }
        int x0=box[0]-1,z0=box[1]-1,wide=box[2]-x0+2,deep=box[3]-z0+2,y=bench.getY();
        var free=new boolean[wide*deep];
        var p=new BlockPos.MutableBlockPos();
        for(int i=0;i<free.length;i++) {
            p.set(x0+i%wide,y,z0+i/wide);
            free[i]=l.isLoaded(p) && empty(l,p) && empty(l,p.setY(y+1)) && !empty(l,p.setY(y-1));
        }
        var site=new Site(now+1200,places,x0,y,z0,wide,deep,free);
        SITES.values().removeIf(s->s.until<now || s.until-now>1200);
        SITES.put(bench,site);
        return site;
    }

    /** Whether there is work at all. Without any, they wait at their place. */
    static boolean work(ServerLevel l,Villager who,BlockPos bench) {
        if(!l.getBlockState(bench).is(BENCH.get())) return false;
        long now=l.getGameTime();
        var chore=CHORES.get(who);
        if(who.isTrading()) {
            who.getNavigation().stop();
            if(chore!=null) CHORES.remove(who);
            return true;
        }
        // Somebody may have taken it away in the meantime, and a way may turn out to be blocked.
        if(chore!=null && (sort(l.getBlockState(chore.goal))!=chore.sort)) chore=null;
        if(chore==null) {
            if((who.tickCount+who.getId())%10!=0) return true;
            chore=choose(l,who,site(l,bench));
            if(chore==null) return !who.getNavigation().isDone();
            who.getNavigation().stop();
            CHORES.put(who,chore);
        }
        if(chore.began<0) {
            var next=chore.leg<chore.way.size()?chore.way.get(chore.leg):chore.stand;
            double dx=next.x-who.getX(),dz=next.z-who.getZ();
            if(dx*dx+dz*dz<.12) {
                if(++chore.leg<chore.way.size()) return true;
                chore.began=now;
                chore.length=(chore.sort==Sort.TUBE?90:50)+who.getRandom().nextInt(70);
                return true;
            }
            who.getMoveControl().setWantedPosition(next.x,who.getY(),next.z,.5);
            who.setYHeadRot(Mth.approachDegrees(who.getYHeadRot(),(float)Math.toDegrees(Math.atan2(dz,dx))-90,8));
            who.setXRot(Mth.approach(who.getXRot(),6,4));
            if((now+who.getId())%60==0) {
                // Somebody is in the way, or a new block is: look for something else to do.
                if(chore.seen.distanceToSqr(who.position())<.3) CHORES.remove(who);
                chore.seen=who.position();
            }
            return true;
        }
        long t=now-chore.began;
        var at=Vec3.atCenterOf(chore.goal);
        double dx=at.x-who.getX(),dz=at.z-who.getZ();
        float face=(float)Math.toDegrees(Math.atan2(dz,dx))-90;
        who.setYRot(Mth.approachDegrees(who.getYRot(),face,12));
        who.setYBodyRot(who.getYRot());
        // Head down over the work, up again for a look at the sky now and then
        boolean up=t%60>50;
        who.setYHeadRot(Mth.approachDegrees(who.getYHeadRot(),face+(up?35:7*Mth.sin(t*.21f)),9));
        who.setXRot(Mth.approach(who.getXRot(),up?-22:42+9*Mth.sin(t*.42f),6));
        if(t%22==9 && !up) sound(l,who,chore.sort,t);
        if(t<chore.length) return true;
        if(chore.sort==Sort.STORE) {
            who.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(SHELLS.get(who.getRandom().nextInt(SHELLS.size())).get()));
            who.setDropChance(EquipmentSlot.MAINHAND,0);
        } else if(chore.sort==Sort.TUBE) who.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        CHORES.remove(who);
        return true;
    }
    private static void sound(ServerLevel l,Villager who,Sort sort,long t) {
        var cue=switch(sort) { case STORE -> Cue.PAPER;case TUBE -> t<40?Cue.PACK:Cue.JOIN;case CARE -> t<30?Cue.PAPER:Cue.TAPE; };
        l.playSound(null,who.blockPosition(),Festivals.sound(cue),SoundSource.NEUTRAL,.35f,.9f+.2f*who.getRandom().nextFloat());
    }
    private static Chore choose(ServerLevel l,Villager who,Site site) {
        var r=who.getRandom();
        boolean carries=!who.getMainHandItem().isEmpty();
        var sort=carries?Sort.TUBE:r.nextInt(4)==0?Sort.CARE:Sort.STORE;
        var places=site.places.get(sort);
        if(places.isEmpty()) {
            for(var other:Sort.values()) if(!site.places.get(other).isEmpty()) { sort=other;places=site.places.get(other);break; }
            if(places.isEmpty()) return null;
        }
        int start=site.cell(who.getBlockX(),who.getBlockZ());
        if(start<0) {
            // Pushed out of the site: walk back first.
            var home=Vec3.atBottomCenterOf(new BlockPos(site.x0+site.wide/2,site.y,site.z0+site.deep/2));
            who.getNavigation().moveTo(home.x,home.y,home.z,.6);
            return null;
        }
        var from=site.reach(start);
        for(int i=0;i<12;i++) {
            var goal=places.get(r.nextInt(places.size()));
            int stand=-1;
            double least=Double.MAX_VALUE;
            for(var side:Direction.Plane.HORIZONTAL) {
                int cell=site.cell(goal.getX()+side.getStepX(),goal.getZ()+side.getStepZ());
                if(cell<0 || !site.free[cell] || from[cell]<0) continue;
                var spot=site.middle(cell);
                // Nobody works where a colleague is.
                boolean taken=CHORES.entrySet().stream().anyMatch(e->e.getKey()!=who && e.getKey()!=null && e.getValue().stand.distanceToSqr(spot)<2);
                double away=who.position().distanceToSqr(spot);
                if(taken || away>=least) continue;
                least=away;stand=cell;
            }
            if(stand>=0) return new Chore(sort,goal,site.middle(stand),site.way(from,stand));
        }
        return null;
    }
}
