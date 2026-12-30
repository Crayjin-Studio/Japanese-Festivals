package net.japanesefestivals;

import java.util.*;
import net.japanesefestivals.Festivals.Shell;
import static net.japanesefestivals.Festivals.Shell.*;
import static net.japanesefestivals.Festivals.Cue.*;
import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.japanesefestivals.acoustics.SpatialAudioClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;

import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.*;

@EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT)
public final class Sky {
    static final Minecraft MC=Minecraft.getInstance();
    static final List<Bloom> shells=new ArrayList<>();
    static final ResourceLocation GLOW=ResourceLocation.fromNamespaceAndPath(Festivals.ID,"textures/glow.png");
    static final int GOLD=0xffbc64, WHITE=0xfff4e1;
    static long ticks;
    static Object world;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (world!=MC.level) {
            shells.clear();
            Smoke.clear();
            SparkShow.clear();
            Reports.clear();
            if(MC.level!=null) Reports.prepare();
            world=MC.level;
            Festivals.settings=pos -> { StandScreen.open(pos);SalvoScreen.open(pos); };
            Festivals.receive=shot -> {
                if(MC.level==null) return;
                if(shot.kind()<0) SparkShow.start(shot);
                else if(Caliber.valid(shot.kind())) {
                    // A slow battery keeps shells waiting for their turn. They cost nothing yet, so drop burning ones first.
                    if (shells.size()>=48) {
                        var lit=shells.stream().filter(b -> b.start<=ticks).toList();
                        if (lit.size()>=48 || shells.size()>=240) shells.remove(lit.isEmpty()?shells.getFirst():lit.getFirst());
                    }
                    shells.add(new Bloom(shot));
                }
            };
        }
        if(MC.level==null) return;
        if(MC.isPaused()) { SpatialAudioClient.tick();return; }
        ticks++;
        Smoke.tick();
        SparkShow.tick();
        shells.removeIf(b -> b.tick());
        Reports.tick();
        SpatialAudioClient.tick();
    }

    @EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    static final class Device {
        @SubscribeEvent
        static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
            if(net.neoforged.fml.ModList.get().isLoaded("ponder")) event.enqueueWork(PonderScenes::register);
        }
        // The output device changed or resources were reloaded.
        @SubscribeEvent
        static void sound(net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent event) {
            SpatialAudioClient.output().onSoundEngineReload();
            if(MC.level!=null) Reports.prepare();
        }
    }

    @SubscribeEvent
    public static void adopt(net.neoforged.neoforge.client.event.sound.PlaySoundEvent event) {
        if(event.getSound()!=null && Reports.adopt(event.getSound())) event.setSound(null);
    }

    @SubscribeEvent
    public static void shock(ViewportEvent.ComputeCameraAngles e) {
        double strength=MC.options.damageTiltStrength().get();
        float kick=Reports.kick(e.getPartialTick(),strength);
        if(kick!=0) {
            e.setPitch(e.getPitch()+kick);
            e.setRoll(e.getRoll()+kick*.32f);
        }
    }

    static class Bloom {
        final long start;
        final Caliber caliber;
        final Vec3 base,center;
        final Shell kind;
        final long seed;
        // Large shells use bigger stars that burn longer. One clock stretches the whole flower.
        final double pace;
        int hue;
        final List<Star> stars=new ArrayList<>(),fire=new ArrayList<>();
        final List<Floret> florets=new ArrayList<>();
        final Reports reports;
        private final Vec3 across,upright,toward;
        private double duration=1;

        /** A small flower with its own break. Negative delays open during the climb. */
        record Floret(Vec3 origin,double delay,int color,double flash,List<Star> petals) {
            void draw(double t) {
                if(t<delay) return;
                double local=t-delay;
                if(local<.42) {
                    spark(origin,flash,color,Math.exp(-15*local));
                    spark(origin,flash*.34,WHITE,Math.exp(-11*local));
                    spark(origin,flash*3.4,color,.13*Math.exp(-10*local));
                }
                for(Star star:petals) star.draw(origin,local);
            }
        }

        Bloom(Festivals.Shot shot) {
            base=Vec3.atBottomCenterOf(shot.pos().above());
            start=ticks+shot.delay()+Reports.LEAD;
            caliber=Caliber.of(shot.kind());
            reports=new Reports(caliber.scale);
            pace=Math.pow(caliber.scale,.2);
            kind=Shell.values()[shot.kind()%32];
            seed=shot.seed();
            Random rng=new Random(shot.seed());
            center=base.add(shot.dx()+rng.nextDouble()*2-1,caliber.height,shot.dz()+rng.nextDouble()*2-1);
            // Outline shells are only readable face-on, so the launch crew aims them at the audience.
            Vec3 view=MC.gameRenderer.getMainCamera().getPosition().subtract(center);
            double yaw=view.horizontalDistanceSqr()<4?0:Math.atan2(view.x,view.z);
            double lean=.42*Math.atan2(view.y,Math.max(1,view.horizontalDistance())),roll=rng.nextGaussian()*.09;
            toward=new Vec3(Math.sin(yaw)*Math.cos(lean),Math.sin(lean),Math.cos(yaw)*Math.cos(lean));
            Vec3 side=new Vec3(Math.cos(yaw),0,-Math.sin(yaw)),top=toward.cross(side);
            across=side.scale(Math.cos(roll)).add(top.scale(Math.sin(roll)));
            upright=toward.cross(across);

            new Patterns(this,rng).build();
            breakFire(rng);
            double k=caliber.scale;
            stars.forEach(s->s.scale(k));
            fire.forEach(s->s.scale(Math.pow(k,.85)));
            // Threads that would reach the ground go out just above it.
            if(kind==GOLDEN_WEEP) for(var s:stars) {
                double floor=base.y+3+9*rng.nextDouble()*k;
                while(s.life>2 && s.at(center,s.life).y<floor) s.life-=.1;
            }
            florets.replaceAll(f->{
                f.petals.forEach(s->s.scale(k));
                return new Floret(f.delay<0?f.origin:center.lerp(f.origin,k),f.delay,f.color,f.flash*Math.pow(k,.8),f.petals);
            });
            for(var s:stars) duration=Math.max(duration,s.expires());
            for(var f:florets) for(var s:f.petals) duration=Math.max(duration,f.delay+s.expires());
        }

        Vec3 facing(double x,double y,double z) {
            return across.scale(x).add(upright.scale(y)).add(toward.scale(z));
        }

        // Flame first escapes through the seam between the two hemispheres, then everywhere.
        private void breakFire(Random rng) {
            Vec3 pole=direction(rng.nextInt(9),9,rng.nextDouble()*Math.TAU);
            for(int i=0;i<44;i++) {
                Vec3 d=direction(i,44,i*2.399963+rng.nextGaussian()*.4);
                if(i%2==0) d=d.subtract(pole.scale(d.dot(pole)*.9)).normalize();
                double life=.13+.2*rng.nextDouble(),reach=(i%2==0?6.5:4.2)*(.5+.8*rng.nextDouble());
                fire.add(new Star(d.scale(Star.muzzle(reach,11,life)),life,0xffd092,rng.nextInt()).snap(11)
                    .size(1.6+rng.nextDouble()*1.6).wane(.85).tail(.11,0xffa040,2.4));
            }
        }

        static Vec3 direction(int i,int count,double a) {
            double y=1-(2*i+1.)/count, r=Math.sqrt(1-y*y);
            return new Vec3(Math.cos(a)*r,y,Math.sin(a)*r);
        }

        private boolean at(int age,double seconds) {
            return age==caliber.riseTicks+(int)Math.round(seconds*20*pace);
        }

        boolean tick() {
            int age=(int)(ticks-start)-1;
            if(age==0 && base.distanceToSqr(MC.gameRenderer.getMainCamera().getPosition())<256*256) Smoke.muzzle(base,caliber.scale);
            if(age==caliber.riseTicks) Smoke.burst(this);
            // Sounds are prepared a moment before the event.
            int cue=age+Reports.LEAD;
            if(cue==0) {
                reports.emit(LAUNCH,base);
                Reports.whistle(this);
            }
            if(cue==caliber.riseTicks) reports.emit(BURST,center);
            switch(kind) {
                case NISHIKI -> { if(at(cue,1.7)) reports.emit(SIZZLE,center); }
                case WILLOW,SILVER_FALLS,PALM -> { if(at(cue,1.1)) reports.emit(SIZZLE,center); }
                case GOLDEN_WEEP -> { if(at(cue,1.4) || at(cue,4) || at(cue,6.4)) reports.emit(SIZZLE,center.add(0,-2.5*(cue-caliber.riseTicks)/20.,0)); }
                case SENRIN -> { if(at(cue,1)) reports.emit(VOLLEY,center); }
                case BEES,WANDERERS -> { if(at(cue,.3)) reports.emit(SWARM,center); }
                case GIANT_SPARKLER -> { if(at(cue,.25) || at(cue,1.5)) reports.emit(CRACKLE,center); }
                case THUNDER -> { for(var f:florets) if(at(cue,f.delay)) reports.emit(POP,f.origin); }
                case RISING_FLOWERS -> {
                    for(var f:florets) if(cue-caliber.riseTicks==Math.round(f.delay*20)) reports.emit(POP,f.origin);
                }
                default -> {}
            }
            return age>caliber.riseTicks+20*(duration*pace+.2);
        }

        // Drag and gravity bring the shell to rest at the top, where it should open.
        Vec3 rise(double t) {
            double r=kind==DRAGON?Math.sin(Math.PI*Math.min(1,t*1.05))*2.3:0;
            double sway=.16*Math.sin(t*5+(seed&7));
            // The silver rising tail of a finale shell wavers: its comet burns unevenly and is pushed aside.
            if(kind==GOLDEN_WEEP) sway+=Math.min(1,t*4)*Math.sqrt(caliber.scale)*(.5*Math.sin(t*19+(seed&15))+.34*Math.sin(t*43+(seed>>4&15)));
            return base.lerp(center,t*(2-t)).add(sway+r*Math.cos(27*t),0,sway*.6+r*Math.sin(27*t));
        }

        private void climb(double age,double flight) {
            // A rising comet for the shells that have one, a thread of sparks for the others.
            boolean comet=kind==GOLDEN_WEEP || kind==PALM || kind==DRAGON || kind==RISING_FLOWERS;
            int ember=kind==DRAGON || kind==GOLDEN_WEEP?0xe9f1ff:kind==SILVER_FALLS || kind==BEES?0xdfe6f2:0xffb26a;
            double span=kind==DRAGON?1.5:comet?1.25:.62,wide=(kind==GOLDEN_WEEP?.62:comet?.34:.115)*Math.sqrt(caliber.scale);
            if(age>flight+span) return;
            int parts=kind==DRAGON || kind==GOLDEN_WEEP?44:22;
            double step=span/parts;
            Vec3 q=null;
            double before=0;
            int tone=0;
            for(int i=(int)(Math.min(age,flight)/step)+1;i>=0;i--) {
                double release=Math.min(Math.min(age,flight),i*step),lag=age-release,f=lag/span;
                if(f>1) break;
                double noise=hash(i*7),energy=Math.pow(1-f,1.8)*(.3+.7*noise)*Math.min(1,.2+(flight-release)*2.6);
                Vec3 p=rise(release/flight).add(.5*lag*lag,-.9*lag*lag,0);
                int c=Star.cool(ember,f);
                if(q!=null) ribbon(p,q,wide*(.5+3.2*f),c,energy*.42/(1+f),tone,before*.42/(1+f));
                q=p;before=energy;tone=c;
            }
            double interval=(comet?.0032:.007)/detail;
            int last=(int)(Math.min(age,flight)/interval);
            for(int i=Math.max(0,(int)((age-span)/interval));i<=last;i++) {
                double release=(i+hash(i))*interval,lag=age-release,life=span*(.2+.8*hash(i+5000));
                if(lag<0 || lag>life || release>flight) continue;
                double f=lag/life,out=(comet?2.7:1.2)*Math.pow(lag,.8);
                Vec3 p=rise(release/flight).add((hash(i+9)-.5)*out+.4*lag,-1.7*lag*lag-.6*lag*hash(i+3),(hash(i+13)-.5)*out);
                mote(p.x,p.y,p.z,(comet?.12:.08)*(.5+hash(i+17)),Star.cool(ember,f),(1-f)*(.5+.5*hash(i+(int)(age*30))));
            }
            if(age<flight) {
                double bright=comet?1:.55*(1.15-age/flight);
                spark(rise(age/flight),.24,WHITE,bright);
                spark(rise(age/flight),.9,ember,bright*.32);
            }
        }

        private double hash(int i) {
            long x=(seed^i)*0x9e3779b97f4a7c15L;
            x=(x^(x>>>29))*0xbf58476d1ce4e5b9L;
            return ((x^(x>>>32))>>>11)*0x1.0p-53;
        }

        private void muzzle(double age) {
            if(age>.5) return;
            double k=Math.sqrt(caliber.scale);
            spark(base.add(0,1.2*k,0),2.6*k,0xffc27a,Math.exp(-19*age));
            spark(base.add(0,1.5*k,0),11*k,0xff9a4a,.2*Math.exp(-13*age));
            for(int i=0;i<46;i++) {
                double life=.14+.34*hash(i+300);
                if(age>life) continue;
                double run=-Math.expm1(-7*age)/7,speed=k*(16+30*hash(i+400)),a=hash(i+500)*Math.TAU,s=.03+.2*hash(i+600);
                Vec3 p=base.add(Math.cos(a)*s*speed*run,speed*run-4*age*age,Math.sin(a)*s*speed*run);
                spark(p,.1+.1*hash(i),Star.cool(0xffa050,age/life),1-age/life);
            }
        }

        void render(double age) {
            double flight=caliber.riseTicks/20.;
            if(age<0) return;
            muzzle(age);
            climb(age,flight);
            double t=age-flight,warped=t/pace;
            for(var f:florets) f.draw(f.delay<0?t:warped);
            if(t<0) return;
            double power=kind==WILLOW || kind==SILVER_FALLS?.55:1,k=Math.pow(caliber.scale,.85);
            if(t<.7) {
                spark(center,k*(2.6+34*t),0xffe3bd,power*Math.exp(-17*t));
                spark(center,k*(9+20*t),0xffb877,power*.42*Math.exp(-13*t));
                spark(center,k*46,0xffcf9c,power*.10*Math.exp(-9*t));
                for(var star:fire) star.draw(center,t);
            }
            for(var star:stars) star.draw(center,warped);
        }
    }

    static Vec3 eye,right,up;
    static BufferBuilder buffer;
    // Share of loose sparks to draw. It falls when many large shells burn at once.
    static double detail=1;
    // Time spent on the shells in the last frame, in nanoseconds.
    static long cost;
    /**
     * Dims something thinner than a pixel. Up to about 400 blocks every point stays visible. A flower farther away covers so few pixels
     * that its light would add up to a white blot, so it fades with the distance.
     */
    private static double thin(double size,double limit,double floor) {
        double far=Math.min(1,.7/limit);
        return Math.max(floor*far*far,size/limit)*far;
    }
    static void spark(Vec3 p,double radius,int color,double alpha) {
        if(alpha<.01) return;
        // Below about a pixel, keep the size and dim the point, as a lens would.
        double limit=p.distanceTo(eye)*.0019;
        if(radius<limit) {
            alpha*=thin(radius,limit,.25);
            radius=limit;
        }
        var r=right.scale(radius);
        quad(p.subtract(r),p.add(r),up.scale(radius),color,alpha,0,1);
    }
    /** The same as a spark, without creating objects: tails are made of thousands of these. */
    static void mote(double x,double y,double z,double radius,int color,double alpha) {
        double dx=x-eye.x,dy=y-eye.y,dz=z-eye.z,limit=Math.sqrt(dx*dx+dy*dy+dz*dz)*.0019;
        if(radius<limit) {
            alpha*=thin(radius,limit,.25);
            radius=limit;
        }
        if(alpha<.01) return;
        int c=lit(color,alpha);
        double rx=right.x*radius,ry=right.y*radius,rz=right.z*radius,ux=up.x*radius,uy=up.y*radius,uz=up.z*radius;
        buffer.addVertex((float)(dx-rx-ux),(float)(dy-ry-uy),(float)(dz-rz-uz)).setUv(0,0).setColor(c);
        buffer.addVertex((float)(dx+rx-ux),(float)(dy+ry-uy),(float)(dz+rz-uz)).setUv(1,0).setColor(c);
        buffer.addVertex((float)(dx+rx+ux),(float)(dy+ry+uy),(float)(dz+rz+uz)).setUv(1,1).setColor(c);
        buffer.addVertex((float)(dx-rx+ux),(float)(dy-ry+uy),(float)(dz-rz+uz)).setUv(0,1).setColor(c);
    }
    /** A spark smeared along its own motion. */
    static void stroke(Vec3 from,Vec3 to,double radius,int color,double alpha) {
        if(alpha<.01) return;
        Vec3 move=to.subtract(from),sight=to.subtract(eye).normalize();
        Vec3 along=move.subtract(sight.scale(move.dot(sight)));
        double length=along.length();
        if(length<radius*.35) { spark(to,radius,color,alpha);return; }
        radius=Math.max(radius,to.distanceTo(eye)*.0019);
        Vec3 end=along.scale(radius/length);
        quad(from.subtract(end),to.add(end),end.cross(sight),color,alpha,0,1);
    }
    /** Part of a continuous trail, with its own colour at each end. */
    static void ribbon(Vec3 p,Vec3 q,double width,int c0,double a0,int c1,double a1) {
        if(a0<.01 && a1<.01) return;
        Vec3 sight=p.subtract(eye),w=q.subtract(p).cross(sight);
        double length=w.length();
        if(length<1e-7) return;
        double limit=sight.length()*.0016;
        if(width<limit) {
            double dim=thin(width,limit,.3);
            a0*=dim;a1*=dim;width=limit;
        }
        w=w.scale(width/length);
        int start=lit(c0,a0),stop=lit(c1,a1);
        vertex(p,w,-1,start,.5f,0);vertex(q,w,-1,stop,.5f,0);
        vertex(q,w,1,stop,.5f,1);vertex(p,w,1,start,.5f,1);
    }
    private static int lit(int rgb,double a) {
        a=Math.clamp(a,0,1);
        return 0xff000000 | (int)((rgb>>16&255)*a)<<16 | (int)((rgb>>8&255)*a)<<8 | (int)((rgb&255)*a);
    }
    static void quad(Vec3 p,Vec3 q,Vec3 w,int rgb,double alpha,float a,float b) {
        if(alpha>=.01) texturedQuad(p,q,w,lit(rgb,alpha),a,b);
    }
    static void texturedQuad(Vec3 p,Vec3 q,Vec3 w,int c,float a,float b) {
        vertex(p,w,-1,c,a,0);vertex(q,w,-1,c,b,0);
        vertex(q,w,1,c,b,1);vertex(p,w,1,c,a,1);
    }
    static void vertex(Vec3 p,Vec3 w,int sign,int c,float u,float v) {
        buffer.addVertex((float)(p.x-eye.x+sign*w.x),(float)(p.y-eye.y+sign*w.y),(float)(p.z-eye.z+sign*w.z)).setUv(u,v).setColor(c);
    }
    @SubscribeEvent
    public static void draw(RenderLevelStageEvent e) {
        // A shader pack replaces the programs used inside the level and blends in its own colour space,
        // so with one active the fire goes over the finished picture, against the depth the level left.
        // Fabulous graphics sort whole layers, which would cut holes in the shape of clouds into the fire.
        boolean packs=ShaderPacks.active(),late=packs || MC.levelRenderer.getWeatherTarget()!=null;
        if(e.getStage()==RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            masked=!packs && !idle();
            if(masked) mask();
        } else if(e.getStage()==RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            if(!late) shade(e);
            else {
                view=new Matrix4f(RenderSystem.getModelViewMatrix());
                lens=new Matrix4f(RenderSystem.getProjectionMatrix());
            }
        } else if(e.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL && view!=null) {
            var stack=RenderSystem.getModelViewStack();
            RenderSystem.backupProjectionMatrix();
            stack.pushMatrix();
            stack.set(view);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(lens,VertexSorting.DISTANCE_TO_ORIGIN);
            MC.getMainRenderTarget().bindWrite(true);
            try { shade(e); }
            finally {
                view=lens=null;
                stack.popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.restoreProjectionMatrix();
            }
        }
    }
    private static Matrix4f view,lens;
    private static boolean idle() { return shells.isEmpty() && Smoke.empty() && SparkShow.empty(); }

    // Depth of everything solid, kept before water, stained glass and clouds add theirs. Fire shines through those.
    private static RenderTarget solid;
    private static boolean masked;
    private static void mask() {
        var main=MC.getMainRenderTarget();
        if(solid==null) solid=new TextureTarget(main.width,main.height,true,Minecraft.ON_OSX);
        else if(solid.width!=main.width || solid.height!=main.height) solid.resize(main.width,main.height,Minecraft.ON_OSX);
        // The two depth formats have to match.
        if(main.isStencilEnabled() && !solid.isStencilEnabled()) solid.enableStencil();
        solid.copyDepthFrom(main);
        main.bindWrite(false);
    }
    /** Paints into the picture, hidden by solid things. Clouds leave the depth test switched off, so never rely on it. */
    private static void shade(RenderLevelStageEvent e) {
        if(idle()) return;
        var main=MC.getMainRenderTarget();
        boolean tested=GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        if(masked) {
            solid.bindWrite(false);
            GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,GL30.GL_COLOR_ATTACHMENT0,GL11.GL_TEXTURE_2D,main.getColorTextureId(),0);
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        // The far plane follows the render distance. Fire beyond it is drawn at the depth of the empty sky instead of being cut off.
        GL11.glEnable(GL32.GL_DEPTH_CLAMP);
        try { paint(e); }
        finally {
            GL11.glDisable(GL32.GL_DEPTH_CLAMP);
            if(masked) main.bindWrite(false);
            masked=false;
            if(!tested) RenderSystem.disableDepthTest();
        }
    }

    private static void paint(RenderLevelStageEvent e) {
        eye=e.getCamera().getPosition();
        right=new Vec3(new Vector3f(1,0,0).rotate(e.getCamera().rotation()));
        up=new Vec3(new Vector3f(0,1,0).rotate(e.getCamera().rotation()));
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            Smoke.draw(ticks+partial,partial);
            RenderSystem.blendFunc(1,769); // screen blend to roll off overlapping highlights
            RenderSystem.setShaderTexture(0,GLOW);
            begin();
            int burning=0;
            for(var shell:shells) if(ticks-shell.start>=shell.caliber.riseTicks) burning+=shell.stars.size();
            detail=Math.clamp(1500./Math.max(1,burning),.26,1);
            long began=System.nanoTime();
            for (var shell:shells) shell.render((ticks-shell.start+partial)/20.);
            cost=System.nanoTime()-began;
            SparkShow.draw(partial);
            flush();
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    /** Draws bursts and fountains outside the world, for the miniature stage of a Ponder scene. */
    static void miniature(Vec3 from,Vec3 across,Vec3 above,Runnable fire) {
        eye=from;right=across;up=above;
        detail=SparkShow.share=Volley.keep=Volley.loose=Volley.flare=1;
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.blendFunc(1,769);
            RenderSystem.setShaderTexture(0,GLOW);
            begin();
            fire.run();
            flush();
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
        }
    }

    static void begin() {
        buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
    }
    static void flush() {
        var mesh=buffer.build();
        if(mesh!=null) BufferUploader.drawWithShader(mesh);
    }
}
