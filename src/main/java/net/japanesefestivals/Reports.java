package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.japanesefestivals.Festivals.Cue;
import static net.japanesefestivals.Festivals.Cue.*;
import static net.japanesefestivals.Sky.MC;

/** One client-side clock and voice budget for all fireworks, including overlapping batteries. */
final class Reports {
    private static final TagKey<Block> PAPER_SCREEN=TagKey.create(Registries.BLOCK,
        ResourceLocation.fromNamespaceAndPath(Festivals.ID,"shoji"));
    record Arrival(long tick,Vec3 point,Cue cue,float gain,float pitch,double pressure) {}
    private static final Queue<Arrival> pending=new PriorityQueue<>(Comparator.comparingLong(Arrival::tick));
    private record Voice(SimpleSoundInstance sound,long start,boolean foreground) {}
    private static final List<Voice> voices=new ArrayList<>();
    private static long lastShock=-100,lastRattle=-100;
    private static double amplitude,load;
    private final float pitch;
    private final double scale;

    Reports(double scale) {
        pitch=(float)Math.pow(scale,-.24);
        this.scale=scale;
    }

    static void clear() {
        pending.clear();
        for(var v:voices) MC.getSoundManager().stop(v.sound);
        voices.clear();
        lastShock=lastRattle=-100;
        amplitude=load=0;
    }

    static int travel(double length) { return (int)Math.round(length*20/343); }

    static void sparks(Vec3 origin,float gain,float pitch) {
        double d=MC.gameRenderer.getMainCamera().getPosition().distanceTo(origin);
        if(d<432) pending.add(new Arrival(Sky.ticks+travel(d),origin,CRACKLE,gain,pitch,0));
    }

    void emit(Cue cue,Vec3 source) {
        if(cue==CRACKLE) { sparks(source,.43f,1);return; }
        Vec3 ear=MC.gameRenderer.getMainCamera().getPosition();
        double distance=ear.distanceTo(source);
        if(distance>=432) return;
        boolean burst=cue==BURST;
        long direct=Sky.ticks+travel(distance);
        double pressure=burst && scale>=Caliber.TEN.scale
                ? Math.pow(scale/Caliber.FORTY.scale,1.5)*Math.min(1,205/Math.max(1,distance))*(1-distance/432):0;
        pending.add(new Arrival(direct,source,cue,burst?1f:.77f,pitch,pressure));
        var paths=Echoes.paths(ear,source,burst);
        double sum=paths.stream().mapToDouble(Echoes.Path::gain).sum();
        double strength=(burst?Math.pow(scale,.35):.32)*Math.min(1,.95/Math.max(.01,sum));
        for(var path:paths) {
            Cue sound=path.order()>1?REVERB:path.diffuse()?ECHO:FACADE;
            long due=Math.max(direct+path.order(),Sky.ticks+travel(path.length()));
            pending.add(new Arrival(due,path.point(),sound,(float)(path.gain()*strength),pitch,0));
        }
    }

    enum Space { OPEN, EDGE, ROOM, WATER }

    // A post or the edge of a roof should not sound like a closed room.
    // Only test the sides when the centre ray actually hit an obstacle.
    static Space outdoorPath(Vec3 ear,Vec3 point) {
        if(!Echoes.blocked(ear,point)) return Space.OPEN;
        Vec3 ray=point.subtract(ear);
        Vec3 side=ray.horizontalDistanceSqr()<1e-6 ? new Vec3(.85,0,0)
                : new Vec3(-ray.z,0,ray.x).normalize().scale(.85);
        if(!Echoes.blocked(ear.add(side),point.add(side)) ||
                !Echoes.blocked(ear.subtract(side),point.subtract(side))) return Space.EDGE;
        return Space.ROOM;
    }

    static Space space(Vec3 ear) {
        if(MC.gameRenderer.getMainCamera().getFluidInCamera()==FogType.WATER) return Space.WATER;
        if(!Echoes.blocked(ear,ear.add(0,12,0))) return Space.OPEN;
        int enclosed=0;
        for(int i=0;i<8;i++) {
            double a=i*Math.TAU/8;
            if(Echoes.blocked(ear,ear.add(10*Math.cos(a),.6,10*Math.sin(a)))) enclosed++;
        }
        return enclosed>=4?Space.ROOM:Space.OPEN;
    }

    static Cue timbre(Cue cue,Space space,double distance) {
        boolean room=space==Space.ROOM,wet=space==Space.WATER;
        return switch(cue) {
            case BURST -> wet?BURST_WATER:room?BURST_INSIDE:
                    distance<75?BURST:distance<145?BURST_MID:distance<225?BURST_SOFT:DISTANT;
            case LAUNCH -> wet?LAUNCH_WATER:room?LAUNCH_INSIDE:
                    distance<70?LAUNCH:distance<170?LAUNCH_MID:LAUNCH_FAR;
            case CRACKLE -> wet?CRACKLE_WATER:room?CRACKLE_INSIDE:
                    distance<75?CRACKLE:distance<155?CRACKLE_MID:CRACKLE_FAR;
            default -> room?REVERB:cue;
        };
    }

    private static boolean reflected(Cue cue) { return cue==ECHO || cue==FACADE || cue==REVERB; }

    private static int priority(Arrival a) {
        return a.cue==BURST?0:a.cue==LAUNCH?1:a.cue==CRACKLE?2:3;
    }

    static void mix() {
        load*=.80;
        if(pending.isEmpty() || pending.peek().tick>Sky.ticks) return;
        var due=new ArrayList<Arrival>();
        while(!pending.isEmpty() && pending.peek().tick<=Sky.ticks) due.add(pending.remove());
        due.sort(Comparator.comparingInt(Reports::priority).thenComparingDouble(a->-a.gain));
        var ear=MC.gameRenderer.getMainCamera().getPosition();
        // Check cover at reception: the listener may have stepped indoors after the flash.
        Space listener=space(ear);
        voices.removeIf(s->!MC.getSoundManager().isActive(s.sound));
        double shock=0;
        int direct=0,sparks=0,returns=0,sectors=0;
        var mix=new ArrayList<Arrival>();
        double power=0;
        for(Arrival a:due) {
            boolean echo=reflected(a.cue);
            if(echo) {
                if(listener==Space.WATER || returns>=6) continue;
                // Keep the strongest simultaneous return in each 30 degree sector.
                Vec3 delta=a.point.subtract(ear);
                int bit=1<<Math.floorMod((int)Math.round(12*Math.atan2(delta.z,delta.x)/Math.TAU),12);
                if((sectors&bit)!=0) continue;
                sectors|=bit;
                returns++;
            }
            if(a.cue==CRACKLE && ++sparks>3) continue;
            if(!echo && a.cue!=CRACKLE) {
                shock=Math.max(shock,a.pressure);
                if(direct>=6) continue;
                direct++;
            }
            double d=a.point.distanceTo(ear);
            if(d>=432) continue;
            Space path=listener;
            if(path==Space.OPEN && !echo) path=outdoorPath(ear,a.point);
            float gain=a.gain*switch(path) {
                case OPEN -> 1f;
                case EDGE -> .86f;
                case ROOM -> echo?.30f:.66f;
                case WATER -> .43f;
            };
            if(gain<.009f) continue;
            Cue tone=timbre(a.cue,path,d);
            mix.add(new Arrival(a.tick,a.point,tone,gain,a.pitch,0));
            power+=gain*gain;
        }
        // Co-located attacks can add coherently. Leave extra headroom for a volley.
        double trim=1/Math.sqrt(Math.max(1,power+load*.55))/(1+.055*Math.max(0,direct-1));
        load=Math.min(5,load+power*trim*trim);
        for(var a:mix) {
            boolean foreground=switch(a.cue) {
                case CRACKLE, CRACKLE_MID, CRACKLE_FAR, CRACKLE_INSIDE, CRACKLE_WATER, ECHO, FACADE, REVERB -> false;
                default -> true;
            };
            if(foreground && voices.size()>=40) retireTail();
            int limit=foreground?40:reflected(a.cue)?24:28;
            if(voices.size()<limit) play(a.cue,a.point,(float)(a.gain*trim),a.pitch,foreground);
        }
        if(shock>0) {
            if(listener==Space.WATER) shock*=.38;
            amplitude=Math.min(1,shock+.35*amplitude*Math.exp(-(Sky.ticks-lastShock)));
            lastShock=Sky.ticks;
            if(listener!=Space.WATER && Sky.ticks-lastRattle>=5) rattle(ear,shock);
        }
    }

    // Reclaim a fading secondary voice before suppressing a fresh direct report.
    private static void retireTail() {
        for(var it=voices.iterator();it.hasNext();) {
            var v=it.next();
            if(Sky.ticks-v.start<(v.foreground?40:12)) continue;
            MC.getSoundManager().stop(v.sound);
            it.remove();
            return;
        }
    }

    private static void play(Cue cue,Vec3 p,float volume,float pitch,boolean foreground) {
        var rng=MC.level.random;
        var voice=new SimpleSoundInstance(Festivals.AUDIO.get(cue).get(),SoundSource.BLOCKS,volume,
            pitch*(.975f+rng.nextFloat()*.05f),rng,p.x,p.y,p.z);
        MC.getSoundManager().play(voice);
        voices.add(new Voice(voice,Sky.ticks,foreground));
    }

    private static void rattle(Vec3 ear,double strength) {
        lastRattle=Sky.ticks;
        BlockPos origin=BlockPos.containing(ear);
        // One physical emitter per material, not one voice per pane of a long window.
        Vec3 glass=null,screen=null;
        for(var p:BlockPos.betweenClosed(origin.offset(-6,-4,-6),origin.offset(6,4,6))) {
            if(!MC.level.hasChunkAt(p)) continue;
            var state=MC.level.getBlockState(p);
            if(state.isAir()) continue;
            Vec3 point=Vec3.atCenterOf(p);
            double d=ear.distanceToSqr(point);
            if(d>36) continue;
            if(state.is(PAPER_SCREEN)) {
                if(screen==null || d<ear.distanceToSqr(screen)) screen=point;
            } else if(state.is(Tags.Blocks.GLASS_PANES) || state.is(Tags.Blocks.GLASS_BLOCKS)) {
                if(glass==null || d<ear.distanceToSqr(glass)) glass=point;
            }
        }
        if(glass!=null) vibrate(GLASS,glass,ear,strength);
        if(screen!=null) vibrate(SHOJI,screen,ear,strength);
    }

    private static void vibrate(Cue cue,Vec3 point,Vec3 ear,double strength) {
        float volume=(float)(.84*Math.sqrt(strength)/(1+ear.distanceTo(point)*.42));
        if(voices.size()<42) play(cue,point,volume,1,false);
    }

    // Degrees only, no modification of player aim. Respect the vanilla tilt slider.
    static float kick(double partial,double preference) {
        double time=Sky.ticks-lastShock+partial;
        if(time>=6 || time<0 || preference<=0) return 0;
        return (float)(.42*amplitude*preference*Math.sin(time*2.84)*Math.exp(-time*.86));
    }
}
