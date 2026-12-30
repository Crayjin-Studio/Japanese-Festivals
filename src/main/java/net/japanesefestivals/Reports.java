package net.japanesefestivals;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.client.sounds.JOrbisAudioStream;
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
import net.japanesefestivals.acoustics.*;
import net.japanesefestivals.acoustics.SpatialAudio.*;
import static net.japanesefestivals.Festivals.Cue.*;
import static net.japanesefestivals.Sky.MC;

/**
 * Decides what is heard, when and how loud. The spatial engine of Media Systems renders it: walls, doorways,
 * absorption by air, nearby reflections and the reverberation of rooms all happen there.
 */
final class Reports {
    private static final TagKey<Block> PAPER_SCREEN=TagKey.create(Registries.BLOCK,
        ResourceLocation.fromNamespaceAndPath(Festivals.ID,"shoji"));
    // The engine fades new voices in over about 100 ms. Start two ticks early with silence, so that the front
    // of a report meets a voice that is already open.
    static final int LEAD=2;
    private static final int PREROLL=4800;
    /** A big report carries for kilometres. Cliffs only answer, and the ground only shakes, near the launch site. */
    private static final float RANGE=3400,NEAR=432;
    private static final Directivity AIR=Directivity.OMNI,SUBMERGED=new Directivity(5,5,.34f,420);

    private record Arrival(long tick,Vec3 point,Cue cue,float gain,float pitch,double reach) {}
    private record Shock(long tick,double pressure) {}
    private static final Queue<Arrival> pending=new PriorityQueue<>(Comparator.comparingLong(Arrival::tick));
    private static final Queue<Shock> shocks=new PriorityQueue<>(Comparator.comparingLong(Shock::tick));
    private static final List<Voice> voices=new ArrayList<>();
    private static final List<Whistle> whistles=new ArrayList<>();
    private static final Map<ResourceLocation,Clip> clips=new ConcurrentHashMap<>();
    static Consumer<Cue> monitor=cue->{};
    private static long lastShock=-100,lastRattle=-100;
    private static double amplitude;
    private final float pitch;
    private final double scale;

    Reports(double scale) {
        pitch=(float)Math.pow(scale,-.16);
        this.scale=scale;
    }

    static void clear() {
        pending.clear();
        shocks.clear();
        voices.forEach(Voice::close);
        voices.clear();
        whistles.clear();
        lastShock=lastRattle=-100;
        amplitude=0;
        SpatialAudioClient.levelChanged();
    }

    static int travel(double length) { return (int)Math.round(length*20/343); }
    private static Vec3 ear() { return MC.gameRenderer.getMainCamera().getPosition(); }
    private static boolean submerged() { return MC.gameRenderer.getMainCamera().getFluidInCamera()==FogType.WATER; }

    /** Loudness over distance. "Reach" is the distance at which a source has clearly dropped back. */
    static float loudness(double distance,double reach) {
        double edge=Math.clamp((RANGE-distance)/900,0,1);
        return (float)(edge*edge*(3-2*edge)/(1+Math.max(0,distance-reach*.3)/reach));
    }

    /** The event itself happens LEAD ticks from now. Its sound needs time to cross the distance on top. */
    private static void schedule(Vec3 origin,Cue cue,double gain,double pitch,double reach) {
        double d=ear().distanceTo(origin);
        if(d>=RANGE || d>NEAR && gain*loudness(d,reach)<.012) return;
        // Air lets the deep part of a distant report through and swallows the rest.
        pitch*=1-.16*Math.clamp((d-NEAR)/1600,0,1);
        pending.add(new Arrival(Sky.ticks+travel(d),origin,cue,(float)gain,(float)pitch,reach));
    }

    /** Workshop sounds arrive as ordinary game sounds and move into the same acoustic space. */
    static boolean adopt(SoundInstance sound) {
        if(MC.level==null || sound.isRelative() || !sound.getLocation().getNamespace().equals(Festivals.ID)) return false;
        for(Cue cue:Cue.values()) if(cue.range<=24 && Festivals.sound(cue).getLocation().equals(sound.getLocation())) {
            if(sound.resolve(MC.getSoundManager())==null) return false;
            voices.add(new Voice(cue,new Vec3(sound.getX(),sound.getY(),sound.getZ()),sound.getVolume(),sound.getPitch(),5,0,false));
            return true;
        }
        return false;
    }

    /** Enough sources play already. Ground fire gives way to the shells. */
    static boolean crowded() { return voices.size()>72; }
    static void ground(Cue cue,Vec3 origin,float gain,float pitch,double reach) { schedule(origin,cue,gain,pitch,reach); }

    void emit(Cue cue,Vec3 source) {
        boolean burst=cue==BURST,big=burst && scale>=Caliber.TEN.scale;
        switch(cue) {
            case BURST -> schedule(source,big?BIG_BURST:BURST,big?1.75:1.55,big?Math.pow(scale/2.72,-.2):pitch,big?250:165);
            case LAUNCH -> schedule(source,LAUNCH,1.15*Math.pow(scale,.15),pitch,95);
            case POP -> schedule(source,POP,1.05,pitch,120);
            case VOLLEY -> schedule(source,VOLLEY,1.3,pitch,130);
            case CRACKLE -> schedule(source,CRACKLE,1.15,pitch,95);
            default -> schedule(source,cue,1,pitch,95);
        }
        if(!burst && cue!=LAUNCH) return;
        Vec3 ear=ear();
        double distance=ear.distanceTo(source);
        if(distance>=NEAR) return;
        if(big) shocks.add(new Shock(Sky.ticks+LEAD+travel(distance),
            Math.pow(scale/Caliber.FORTY.scale,1.5)*Math.min(1,205/Math.max(1,distance))*(1-distance/NEAR)));
        // The engine covers reflections up to 28 blocks. Cliffs and distant buildings answer separately, later.
        double strength=burst?1.5*Math.pow(scale,.3):.6;
        for(var path:Echoes.paths(ear,source,burst)) {
            if(path.length()-distance<17) continue;
            pending.add(new Arrival(Sky.ticks+travel(path.length()),path.point(),path.diffuse() || path.order()>1?ECHO:FACADE,
                (float)(path.gain()*strength),pitch,0));
        }
    }

    /** Every shell carries a rising whistle. Nothing may drop it. */
    static void whistle(Sky.Bloom shell) { whistles.add(new Whistle(shell)); }

    /** Decoded samples, shared by all voices that play them. */
    private record Clip(short[] pcm,int channels) {
        int frames() { return pcm.length/channels; }
        static Clip load(ResourceLocation path) {
            try(var stream=new JOrbisAudioStream(MC.getResourceManager().open(path))) {
                var samples=stream.readAll().asShortBuffer();
                var pcm=new short[samples.remaining()];
                samples.get(pcm);
                return new Clip(pcm,stream.getFormat().getChannels());
            } catch(java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
    }

    /** Decode ahead of the first shot, so that nothing waits for the disk. */
    static void prepare() {
        clips.clear();
        var files=MC.getResourceManager().listResources("sounds",id->id.getNamespace().equals(Festivals.ID) && id.getPath().endsWith(".ogg"));
        for(var id:files.keySet()) Util.backgroundExecutor().execute(()->clips.computeIfAbsent(id,Clip::load));
    }

    /** Reads a clip at a varying speed. Runs on the sound thread. */
    private static final class Take implements PcmProvider {
        private final Clip clip;
        private double cursor;
        private int wait;
        private double speed;
        volatile double target;
        volatile boolean done;
        Take(Clip clip,double speed,int wait) { this.clip=clip;this.speed=target=speed;this.wait=wait; }

        private float sample(int frame,int channel) {
            return frame<0 || frame>=clip.frames()?0:clip.pcm[frame*clip.channels+channel]/32768f;
        }
        private float between(int i,float f,int channel) {
            float a=sample(i-1,channel),b=sample(i,channel),c=sample(i+1,channel),d=sample(i+2,channel);
            return b+.5f*f*(c-a+f*(2*a-5*b+4*c-d+f*(3*(b-c)+d-a)));
        }
        @Override public int read(float[] out,int frames) {
            for(int n=0;n<frames;n++) {
                if(wait>0) { wait--;out[2*n]=out[2*n+1]=0;continue; }
                int i=(int)cursor;
                if(i>=clip.frames()) { done=true;return n; }
                float f=(float)(cursor-i);
                out[2*n]=between(i,f,0);
                out[2*n+1]=clip.channels==1?out[2*n]:between(i,f,1);
                speed+=(target-speed)*.0006;
                cursor+=speed;
            }
            return frames;
        }
    }

    /** One playing source with one or two virtual speakers. */
    private static final class Voice {
        final Take take;
        final AudioSourceNode node;
        final List<SpatialAudioMixer.VirtualSpeaker> speakers=new ArrayList<>();
        final double reach;
        Vec3 point;
        long over;
        private final long limit;

        Voice(Cue cue,Vec3 point,double gain,double speed,double reach,int wait,boolean surround) {
            this.point=point;
            this.reach=reach;
            var events=MC.getSoundManager().getSoundEvent(Festivals.sound(cue).getLocation());
            var file=events.getSound(MC.level.random).getPath();
            take=new Take(clips.computeIfAbsent(file,Clip::load),speed,wait);
            node=AudioSourceNode.callback(take);
            // Muted or distant sources are not read, so they need an end of their own.
            limit=Sky.ticks+60+(long)(20*take.clip.frames()/48000./speed*1.4);
            if(surround) {
                add(Speakers.Channel.LEFT,gain,false);
                add(Speakers.Channel.RIGHT,gain,false);
            } else add(Speakers.Channel.MIX,gain,true);
            follow();
            monitor.accept(cue);
            if(MC.options.showSubtitles().get()) MC.gui.subtitleOverlay.onPlaySound(
                new SimpleSoundInstance(Festivals.sound(cue),SoundSource.BLOCKS,1,1,MC.level.random,point.x,point.y,point.z),events,RANGE);
        }
        private void add(Speakers.Channel channel,double gain,boolean acoustics) {
            speakers.add(SpatialAudioClient.addInternalSpeaker(node,point,new Vec3(0,0,1),AIR,channel,SoundSource.BLOCKS,
                (float)Math.min(2,gain),RANGE,acoustics,false,true));
        }
        void follow() {
            Vec3 ear=ear();
            if(speakers.size()==2) {
                Vec3 right=new Vec3(MC.gameRenderer.getMainCamera().getLeftVector()).scale(-9);
                speakers.get(0).updateTransform(ear.subtract(right),right);
                speakers.get(1).updateTransform(ear.add(right),right);
            }
            for(var speaker:speakers) {
                if(speakers.size()==1) speaker.updateTransform(point,point.subtract(ear));
                speaker.setCustomDistanceGain(reach<=0?1:loudness(ear.distanceTo(point),reach));
                speaker.setDirectivity(submerged()?SUBMERGED:AIR);
                // Terrain beyond the render distance counts as open air instead of an unknown wall.
                speaker.setServerOcclusion(AcousticProbe.PathResult.CLEAR);
            }
        }
        boolean finished() {
            if(!take.done) return Sky.ticks>limit;
            if(over==0) over=Sky.ticks;
            return Sky.ticks-over>8;
        }
        void close() {
            speakers.forEach(SpatialAudioClient::removeInternalSpeaker);
            node.close();
        }
    }

    /**
     * The flute on the climbing shell. Its place, loudness and Doppler shift come from where the shell was
     * when the sound now arriving left it.
     */
    private static final class Whistle {
        private final Sky.Bloom shell;
        private final double tone,first=2+MC.level.random.nextInt(2);
        private Voice voice;
        private Vec3 last;

        Whistle(Sky.Bloom shell) {
            this.shell=shell;
            // Larger flutes are lower and burn for longer.
            tone=Math.pow(shell.caliber.scale,-.13)*(1+.045*MC.level.random.nextGaussian());
        }
        private Vec3 place(double age) { return shell.rise(Math.clamp(age/shell.caliber.riseTicks,0,1)); }

        boolean tick() {
            double age=Sky.ticks-shell.start-1,emitted=age;
            Vec3 ear=ear();
            for(int i=0;i<4;i++) emitted=age-20*ear.distanceTo(place(emitted))/343;
            double left=shell.caliber.riseTicks-emitted;
            if(voice!=null && (left<=0 || voice.take.done)) return true;
            if(voice==null) {
                if(emitted<first) return false;
                if(left<=0) return true;
                voice=new Voice(WHISTLE,place(emitted),.5,tone,120,0,false);
                voices.add(voice);
            }
            Vec3 point=place(emitted),step=last==null?Vec3.ZERO:point.subtract(last);
            last=point;
            voice.point=point;
            voice.take.target=tone*DopplerMath.ratio(point,step,ear,Vec3.ZERO);
            // A wide battery shares the headroom, but each flute stays audible.
            double share=Math.pow(Math.max(1,whistles.size()),-.36);
            voice.speakers.getFirst().setVolume((float)(.5*share*Math.min(1,left/4)));
            return false;
        }
        void end() { if(voice!=null) voice.take.done=true; }
    }

    static void tick() {
        whistles.removeIf(w->{
            boolean over=w.tick();
            if(over) w.end();
            return over;
        });
        int sparks=0;
        var due=new ArrayList<Arrival>();
        while(!pending.isEmpty() && pending.peek().tick<=Sky.ticks) due.add(pending.remove());
        due.sort(Comparator.comparingDouble(a->-a.gain));
        int echoes=0;
        for(var a:due) {
            if((a.cue==CRACKLE || a.cue==SIZZLE) && ++sparks>4) continue;
            if((a.cue==ECHO || a.cue==FACADE) && ++echoes>8) continue;
            // Two shells never sound the same, even from one recording.
            double vary=1+.05*(MC.level.random.nextDouble()-.5);
            voices.add(new Voice(a.cue,a.point,a.gain,a.pitch*vary,a.reach,PREROLL,false));
        }
        while(!shocks.isEmpty() && shocks.peek().tick<=Sky.ticks) strike(shocks.remove().pressure);
        for(var it=voices.iterator();it.hasNext();) {
            var v=it.next();
            if(v.finished()) {
                v.close();
                it.remove();
            } else v.follow();
        }
    }

    // The pressure wave of a large shell reaches the audience: ground, windows and view all move.
    private static void strike(double pressure) {
        if(submerged()) pressure*=.38;
        amplitude=Math.min(1,pressure+.35*amplitude*Math.exp(-(Sky.ticks-lastShock)));
        lastShock=Sky.ticks;
        Vec3 ear=ear();
        if(!submerged() && !Echoes.blocked(ear,ear.add(0,12,0)))
            voices.add(new Voice(RUMBLE,ear,.5+1.1*pressure,1,0,0,true));
        if(!submerged() && Sky.ticks-lastRattle>=5) rattle(ear,pressure);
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
        if(glass!=null) voices.add(new Voice(GLASS,glass,1.1*Math.sqrt(strength),1,5,0,false));
        if(screen!=null) voices.add(new Voice(SHOJI,screen,1.1*Math.sqrt(strength),1,5,0,false));
    }

    // Degrees only, no modification of player aim. Respect the vanilla tilt slider.
    static float kick(double partial,double preference) {
        double time=Sky.ticks-lastShock+partial;
        if(time>=6 || time<0 || preference<=0) return 0;
        return (float)(.42*amplitude*preference*Math.sin(time*2.84)*Math.exp(-time*.86));
    }
}
