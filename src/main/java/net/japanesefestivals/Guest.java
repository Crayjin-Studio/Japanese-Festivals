package net.japanesefestivals;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

/**
 * Somebody who came to see the festival. They stroll past the stalls, stand in front of a counter, dance around the tower or sit and wait for the fireworks.
 * They are no mobs: where they are follows from the time of the game, so both sides know it without a word between them and a crowd costs next to nothing.
 * In the quiet hours most of them are at home. They stay in the world then, but nobody sees them.
 */
final class Guest extends Entity {
    enum Way { WALK, STAND, FLOOR, BENCH, DANCE }
    /**
     * What a plan of a festival says about one of them. The way is the middle of cells to walk through, there and back.
     * For somebody who walks the face is the room beside the middle of the way. For a dancer it is the part of the ring where they begin, in degrees, and the way holds the middle of the ring and one point on it.
     */
    record Visit(Way way,Vec3 at,float face,BlockPos anchor,List<BlockPos> path) {
        static Visit stand(Vec3 at,float face,BlockPos anchor) { return new Visit(Way.STAND,at,face,anchor,List.of()); }
        /** Wide is how far from the middle of the way they may be. */
        static Visit walk(List<BlockPos> path,float wide) { return new Visit(Way.WALK,Vec3.atBottomCenterOf(path.getFirst()),wide,path.getFirst(),path); }
    }
    private static final EntityDataAccessor<CompoundTag> PLAN=SynchedEntityData.defineId(Guest.class,EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Boolean> HERE=SynchedEntityData.defineId(Guest.class,EntityDataSerializers.BOOLEAN);
    /** What only matters to the eye. Set by the client. */
    static Consumer<Guest> live=g->{};

    private Route route;
    private boolean settled;
    /** For the picture: how far they have walked, where they look, and how far they stepped aside for a player. */
    float stride,strideOld,pace,paceOld,body,bodyOld,headYaw,headYawOld,pitch,pitchOld,excited,excitedOld;
    Vec3 aside=Vec3.ZERO,asideOld=Vec3.ZERO;

    Guest(EntityType<? extends Guest> type,Level l) { super(type,l);noPhysics=true;setNoGravity(true); }
    static void arrive(ServerLevelAccessor l,Visit visit,int look) {
        var who=new Guest(Fair.GUEST_ENTITY.get(),l.getLevel());
        var t=new CompoundTag();
        t.putByte("Way",(byte)visit.way.ordinal());
        t.putInt("Look",look);
        t.putFloat("Face",visit.face);
        t.putLong("Anchor",visit.anchor.asLong());
        t.putLongArray("Path",visit.path.stream().mapToLong(BlockPos::asLong).toArray());
        t.putDouble("X",visit.at.x);t.putDouble("Y",visit.at.y);t.putDouble("Z",visit.at.z);
        who.entityData.set(PLAN,t);
        who.setInvulnerable(true);
        who.moveTo(visit.at.x,visit.at.y,visit.at.z,visit.face,0);
        l.addFreshEntity(who);
    }
    private CompoundTag plan() { return entityData.get(PLAN); }
    Way way() { return Way.values()[Mth.clamp(plan().getByte("Way"),0,Way.values().length-1)]; }
    int look() { return plan().getInt("Look"); }
    float face() { return plan().getFloat("Face"); }
    boolean here() { return entityData.get(HERE); }
    /** A number between 0 and 1 that belongs to this guest, another one for every question. */
    float trait(int question) { return trait(look(),question); }
    static float trait(int look,int question) { return ((Mth.murmurHash3Mixer(look*31+question*0x9e3779b9)>>>8)&0xffff)/65536f; }
    boolean child() { return trait(1)<.17f; }

    // ---- where they are ----

    /** Corners of a way with the times at which somebody gets to them and goes on, there and back again. */
    private static final class Route {
        final double[] x,y,z;
        final int[] leave,arrive;
        final int period;
        Route(long[] path,int look) {
            int n=path.length,legs=2*(n-1);
            x=new double[legs+1];y=new double[legs+1];z=new double[legs+1];
            leave=new int[legs];arrive=new int[legs];
            for(int i=0;i<=legs;i++) {
                var p=BlockPos.of(path[i<n?i:legs-i]);
                x[i]=p.getX()+.5;y[i]=p.getY();z[i]=p.getZ()+.5;
            }
            double speed=.05+.028*trait(look,2);
            int t=0;
            for(int i=0;i<legs;i++) {
                // They stop here and there to look at the stalls.
                float rest=trait(look,40+i);
                t+=rest<.45f?30+(int)(rest*420):0;
                leave[i]=t;
                t+=Math.max(1,(int)(Math.hypot(x[i+1]-x[i],z[i+1]-z[i])/speed));
                arrive[i]=t;
            }
            period=Math.max(1,t);
        }
        /** Keeps to the left, like everybody in Japan. */
        Vec3 at(long time,double lane) {
            int t=(int)Math.floorMod(time,(long)period),i=0;
            while(i<arrive.length-1 && t>=arrive[i]) i++;
            double f=Mth.clamp((t-leave[i])/(double)(arrive[i]-leave[i]),0,1),dx=x[i+1]-x[i],dz=z[i+1]-z[i],way=Math.max(.01,Math.hypot(dx,dz));
            return new Vec3(x[i]+f*dx+lane*dz/way,Mth.lerp(f,y[i],y[i+1]),z[i]+f*dz-lane*dx/way);
        }
    }
    /** Ticks of one round of steps in the dance, and how far it takes them, in blocks. */
    static final int ROUND=80;
    private static final double STEPS=2.2;
    /** How far the steps of a dance have gone: three forward, one back, then a clap on the spot. */
    private static double steps(double beat) {
        double[] goal={0,.3,.6,.9,.72,.72,.86,1,1};
        int i=(int)beat;
        double f=Mth.clamp((beat-i)*1.6,0,1);
        return Mth.lerp(f*f*(3-2*f),goal[i],goal[i+1]);
    }
    /** Where somebody is who moves about, as if the ground were flat. */
    private Vec3 goal(long time) {
        var t=plan();
        long[] path=t.getLongArray("Path");
        if(path.length<2) return new Vec3(t.getDouble("X"),t.getDouble("Y"),t.getDouble("Z"));
        if(way()==Way.DANCE) {
            BlockPos middle=BlockPos.of(path[0]),edge=BlockPos.of(path[1]);
            double r=Math.hypot(edge.getX()-middle.getX(),edge.getZ()-middle.getZ());
            double round=Math.floorDiv(time,(long)ROUND)%100000+steps(Math.floorMod(time,(long)ROUND)/10.);
            double a=Math.toRadians(face())-round*STEPS/r;
            return new Vec3(middle.getX()+.5+r*Math.cos(a),middle.getY(),middle.getZ()+.5+r*Math.sin(a));
        }
        if(route==null) route=new Route(path,look());
        return route.at(time+(long)(trait(3)*route.period),.15+(face()-.15)*trait(4));
    }
    /** Top of whatever they can step on from a height. Nobody climbs poles, fences or strings of lanterns. */
    private double ground(double x,double from,double z) {
        var p=new BlockPos.MutableBlockPos();
        for(int y=Mth.floor(from+1.1);y>from-4;y--) {
            var shape=level().getBlockState(p.set(Mth.floor(x),y,Mth.floor(z))).getCollisionShape(level(),p);
            if(shape.isEmpty() || Math.min(shape.max(Direction.Axis.X)-shape.min(Direction.Axis.X),shape.max(Direction.Axis.Z)-shape.min(Direction.Axis.Z))<.7) continue;
            double top=y+shape.max(Direction.Axis.Y);
            if(top<=from+1.15) return top;
        }
        return from;
    }

    @Override public void tick() {
        boolean moves=way()==Way.WALK || way()==Way.DANCE;
        if(level().isClientSide) {
            if(moves) {
                var goal=goal(level().getGameTime());
                double dx=goal.x-getX(),dz=goal.z-getZ();
                if(!settled || dx*dx+dz*dz>16) { setPos(goal.x,ground(goal.x,goal.y,goal.z),goal.z);setOldPosAndRot();settled=true; }
                else {
                    // Corners are cut a little.
                    double x=getX()+dx*.22,z=getZ()+dz*.22,y=ground(x,Math.min(getY(),goal.y+.9),z);
                    setPos(x,Mth.lerp(.45,getY(),goal.y-y>3?ground(x,goal.y,z):y),z);
                }
            }
            live.accept(this);
            return;
        }
        int n=tickCount+getId();
        if(moves && n%10==0) { var goal=goal(level().getGameTime());setPos(goal.x,goal.y,goal.z); }
        if(n%20==0) come();
        if(n%100==0 && !moves) {
            // The bench is gone, or the stall they looked at.
            var anchor=BlockPos.of(plan().getLong("Anchor"));
            if(level().isLoaded(anchor) && level().getBlockState(anchor).isAir()) discard();
        }
    }

    /** The middle of the dance. */
    long ring() { long[] path=plan().getLongArray("Path");return path.length==0?blockPosition().asLong():path[0]; }
    /** Where somebody turns who stops on the way: to one side of the street, another one each time. */
    float rest(float face) {
        long time=level().getGameTime();
        if(rested<time-3) turn=face+(random.nextBoolean()?80:-80);
        rested=time;
        return turn;
    }
    private long rested;
    private float turn;

    // ---- when they come ----

    /** Share of the guests who are out at a time of the day. */
    static float crowd(Level l) {
        long day=l.getDayTime()%24000;
        float most=l.getMoonPhase()==0?1:.8f,quiet=.28f,late=.06f;
        float share=day<8500?Mth.clampedLerp(late,quiet,day/1500f):day<12000?Mth.lerp((day-8500)/3500f,quiet,most):day<21500?most:Mth.clampedLerp(most,late,(day-21500)/1800f);
        return l.isRaining()?share*.35f:share;
    }
    private void come() {
        boolean want=trait(5)<crowd(level())*Festivities.guests();
        long day=level().getDayTime()%24000;
        if(way()==Way.DANCE && (day<11500 || day>21500)) want=false;
        if(want==here()) return;
        // Nobody appears or vanishes before the eyes of a player.
        if(tickCount>60) for(var p:level().players()) {
            var to=position().add(0,1,0).subtract(p.getEyePosition());
            double far=to.length();
            if(far<5 || far<72 && to.dot(p.getViewVector(1))>.35*far) return;
        }
        entityData.set(HERE,want);
    }

    // ---- the rest ----

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(PLAN,new CompoundTag()).define(HERE,false); }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> what) { super.onSyncedDataUpdated(what);if(PLAN.equals(what)) { route=null;settled=false;body=bodyOld=headYaw=headYawOld=face(); } }
    @Override protected void readAdditionalSaveData(CompoundTag t) { entityData.set(PLAN,t.getCompound("Plan"));entityData.set(HERE,t.getBoolean("Here")); }
    @Override protected void addAdditionalSaveData(CompoundTag t) { t.put("Plan",plan());t.putBoolean("Here",here()); }
    /** The client knows better than the rare word of the server. */
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps) {}
    @Override public boolean shouldRenderAtSqrDistance(double d) { double far=104*getViewScale();return d<far*far; }
    @Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
}
