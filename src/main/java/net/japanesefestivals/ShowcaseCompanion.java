package net.japanesefestivals;

import java.util.Collections;
import net.japanesefestivals.acoustics.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import static net.japanesefestivals.Festivals.Cue.*;

/** Test with Media Systems installed: a battery of shells during its music, and acoustics that both mods share. */
final class ShowcaseCompanion {
    private static final String API="org.haruyq.mediasystems.api.audio.client.";
    private static final BlockPos WALL=new BlockPos(20,-59,-30);
    private static AutoCloseable music,zone;
    private static float before;

    private static void verify(boolean test,String name) throws Exception {
        String state=name+" ours="+SpatialAudioClient.stats()+" theirs="+theirs();
        if(!test) throw new IllegalStateException(state+" failed: "+Showcase.heard);
        System.out.println("Companion test OK "+state);
    }
    private static Object theirs() throws Exception { return Class.forName(API+"SpatialAudio").getMethod("stats").invoke(null); }
    private static int count(String field) throws Exception {
        var stats=theirs();
        return (int)stats.getClass().getMethod(field).invoke(stats);
    }
    private static AcousticProbe.PathResult path() {
        Vec3 p=Vec3.atCenterOf(WALL);
        return AcousticProbe.tracePath(new AcousticProbe.LevelVoxelWorld(Minecraft.getInstance().level),p.add(0,0,-6),p.add(0,0,6));
    }

    /** Returns true when done. */
    static boolean tick(Minecraft mc,int t) {
        try {
            var ear=mc.gameRenderer.getMainCamera().getPosition();
            if(t==0) {
                Showcase.heard.clear();
                verify(MediaSystems.linked(),"linked");
                // A loud chord that plays through their engine all the time, as a festival's music would.
                float[] chord=new float[48000];
                for(int i=0;i<chord.length;i++) for(int f:new int[]{220,277,330}) chord[i]+=(float)(.3*Math.sin(2*Math.PI*f*i/48000));
                var audio=Class.forName(API+"SpatialAudio");
                var source=audio.getMethod("fromClip",float[].class,int.class,boolean.class).invoke(null,chord,1,true);
                var spec=Class.forName(API+"SpatialAudio$SpeakerSpec");
                var omni=spec.getMethod("omni",Class.forName(API+"SpatialAudio$Source"),Vec3.class,float.class,float.class)
                    .invoke(null,source,ear.add(4,0,-4),1f,64f);
                music=(AutoCloseable)audio.getMethod("addSpeaker",Level.class,spec).invoke(null,mc.level,omni);
                mc.player.connection.sendCommand("fill 14 -60 -30 26 -52 -30 stone");
            }
            if(t==40) for(int i=0;i<24;i++) Festivals.receive.accept(new Festivals.Shot(new BlockPos(2*i-24,-61,-90),i,0));
            if(t>40 && t<220 && t%10==0 && (count("activeSources")!=1 || count("virtualizedSources")!=0)) verify(false,"music plays on");
            if(t==42+Caliber.FIVE.riseTicks) verify(Collections.frequency(Showcase.heard,WHISTLE)==24,"24 whistles over music");
            if(t==150) verify(Showcase.heard.contains(BURST) && SpatialAudioClient.stats().virtualizedSources()==0,"bursts over music");
            if(t==220) {
                verify(theirs().toString().contains("activeVoices=1"),"music after the battery");
                before=path().directLow();
                // Use the item on the server, as a player would.
                var sheet=BuiltInRegistries.ITEM.get(ResourceLocation.parse("media_systems:sound_insulation_sheet"));
                var server=mc.getSingleplayerServer();
                server.execute(()->{
                    var hit=new BlockHitResult(Vec3.atCenterOf(WALL),Direction.SOUTH,WALL,false);
                    sheet.useOn(new UseOnContext(server.overworld(),server.getPlayerList().getPlayers().getFirst(),
                        InteractionHand.MAIN_HAND,new ItemStack(sheet),hit));
                });
            }
            if(t==240) {
                float after=path().directLow();
                verify(after<before*.5,"insulation sheet "+before+" -> "+after);
                mc.player.connection.sendCommand("fill 14 -60 -30 26 -52 -30 air");
                mc.player.connection.sendCommand("setblock 20 -59 -30 media_systems:acoustic_panel");
                var profile=Class.forName(API+"AcousticZones$RoomProfile");
                zone=(AutoCloseable)Class.forName(API+"AcousticZones").getMethod("addOverride",Level.class,AABB.class,profile,float.class)
                    .invoke(null,mc.level,new AABB(ear,ear).inflate(8),profile.getField("CATHEDRAL").get(null),1f);
            }
            if(t==244) verify(Math.abs(SpatialAudioClient.stats().rt60Mid()-4.6)<.01,"zone of another mod");
            if(t==260) {
                var world=new AcousticProbe.LevelVoxelWorld(mc.level);
                verify(!world.isOpaque(20,-59,-30) && world.materialAt(20,-59,-30).equals(AcousticMaterials.Material.SOUNDPROOF),"foam panel");
                zone.close();
            }
            if(t==400) {
                verify(SpatialAudioClient.stats().rt60Mid()<4,"zone closed");
                verify(SpatialAudioClient.stats().registeredSpeakers()==0 && count("registeredSpeakers")==1,"released voices");
                music.close();
            }
            return t>410;
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
