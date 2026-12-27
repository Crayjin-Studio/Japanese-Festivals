package net.japanesefestivals;

import java.util.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;

import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.joml.Vector3f;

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
            world=MC.level;
            Festivals.receive=shot -> {
                if (MC.level!=null && shot.kind()>=0 && shot.kind()<4) {
                    if (shells.size()>=48) shells.removeFirst();
                    shells.add(new Bloom(shot));
                }
            };
        }
        if (MC.level==null || MC.isPaused()) return;
        ticks++;
        Smoke.tick();
        shells.removeIf(b -> b.tick());
    }

    record Star(Vec3 v,double life,int color,double size,double drag,double ignition,
                double drift,double persistence,int salt) {
        Vec3 at(Vec3 center,double t) {
            double travel=-Math.expm1(-drag*t)/drag;
            double fall=t-travel;
            return center.add(v.scale(travel)).add((1.25+drift)*fall,2.6*travel-6.9*fall/drag,drift*.72*fall);
        }

        // A speck has a fixed release time and velocity, independent of frame rate.
        private double random(int index) {
            int x=salt+index*0x9e3779b9;
            x=(x^(x>>>16))*0x7feb352d;
            x=(x^(x>>>15))*0x846ca68b;
            return ((x^(x>>>16))>>>8)*0x1.0p-24;
        }

        void draw(Vec3 center,double t) {
            if(t<ignition || t>life+persistence) return;
            if(t<life) {
                double fade=Math.min(1,(life-t)/(.31*life));
                double burn=fade*fade*(3-2*fade)*Math.min(1,(t-ignition)*23);
                Vec3 head=at(center,t);
                spark(head,.53*size,color,burn*.98);
                spark(head,1.32*size,color,burn*.29);
                spark(head,2.84*size,color,burn*.06);
            }
            if(persistence==0) return;
            double interval=(persistence<.75?.008:.023)/size;
            int first=Math.max(0,(int)((t-persistence-ignition)/interval));
            int last=(int)((Math.min(t,life)-ignition)/interval);
            for(int i=first;i<=last;i++) {
                int k=i*6;
                double release=ignition+(i+.85*random(k))*interval;
                double age=t-release;
                double lifetime=persistence*(.42+.58*random(k+1));
                if(age<0 || age>=lifetime || release>=life) continue;
                double f=age/lifetime;
                double energy=(1-f)*(1-f*f)*Math.min(1,(life-release)*3);
                if(energy<.04) continue;
                // Ejected grains lose momentum faster than the star and drift apart.
                double coast=-Math.expm1(-4*age)/4;
                double speed=Math.exp(-drag*release)*(.12+.4*random(k+2));
                Vec3 pos=at(center,release).add(v.scale(coast*speed)).add(
                    (random(k+3)-.5)*coast*3+1.8*(age-coast),
                    (random(k+4)-.5)*coast*3-2.45*(age-coast),
                    (random(k+5)-.5)*coast*3+drift*age);
                double radius=size*(.19+.25*random(k+1))*(1-.43*f);
                spark(pos,radius,f<.35?color:0xffad62,energy*.65);
            }
        }
    }

    static class Bloom {
        final long start=ticks;
        final Vec3 base,center;
        final int kind, hue, outerCount;
        final long seed;
        final List<Star> stars=new ArrayList<>();
        Bloom(Festivals.Shot shot) {
            base=Vec3.atBottomCenterOf(shot.pos().above());
            kind=shot.kind();
            seed=shot.seed();
            Random rng=new Random(shot.seed());
            center=base.add(rng.nextDouble()*2-1,60,rng.nextDouble()*2-1);
            hue=switch(kind) {case 1 -> 0xff4251;case 2 -> GOLD;case 3 -> 0xff9d49;default -> WHITE;};
            outerCount=kind==2?275:234;
            ring(rng,outerCount,kind==2?28:34,hue,kind>=2?3.85:2.5);
            if(kind==1 || kind==3) ring(rng,88,16,kind==1?0x50ff94:0x967aff,2.3);
            ring(rng,48,9,WHITE,.38);
        }
        void ring(Random rng,int count,double speed,int color,double life) {
            double rotation=rng.nextDouble()*6.28;
            for(int i=0;i<count;i++) {
                double y=1-(2*i+1.)/count, r=Math.sqrt(1-y*y), a=i*2.399963+rotation+rng.nextGaussian()*.043;
                var v=new Vec3(Math.cos(a)*r,y,Math.sin(a)*r).scale(speed*(1+rng.nextGaussian()*.064));
                // The peony and coloured cores burn as points. Only the outer
                // stars of chrysanthemums and willows shed incandescent grains.
                double tail=count!=outerCount || kind==1 ? 0 : switch(kind) {
                    case 0 -> .6;
                    case 2 -> 1.62;
                    default -> .98;
                };
                if (kind==3 && rng.nextDouble()<.22) tail=0;
                double duration=life*(.76+rng.nextDouble()*.39);
                stars.add(new Star(v,duration,color,.68+rng.nextDouble()*.65,
                    1.33+rng.nextDouble()*.24,rng.nextDouble()*.105,
                    rng.nextGaussian()*.68,tail*(.56+.58*rng.nextDouble()),rng.nextInt()));
            }
        }
        final Reports reports = new Reports();
        boolean tick() {
            int age=(int)(ticks-start)-1;
            if (age==0) reports.emit(0,base,age);
            if (age==52) {
                reports.emit(1,center,age);
                Smoke.burst(this);
            }
            if (age==64 && kind>=2) reports.emit(2,center,age);
            reports.tick(age);
            return age>185;
        }
        Vec3 rise(double t) {
            return base.lerp(center,t*(1.58-.58*t)).add(Math.sin(t*14)*.09,0,0);
        }
        void render(double age) {
            if(age<0 || age>9.1) return;
            double t=age-2.6;
            if(age<.16) spark(base,3,GOLD,1-age/.16);
            for(int i=0;i<92;i++) {
                double a=age-i*.012;
                if(a<0 || a>2.6) continue;
                double f=1-i/92.;
                spark(rise(a/2.6).add(.09*Math.sin(41*a),-.009*i,.06*Math.cos(61*a)),.42*f+.12,GOLD,.56*f*f);
            }
            if(t<0) { spark(rise(age/2.6),.92,WHITE,1);return; }
            if(t<.5) spark(center,14+t*22,WHITE,Math.exp(-10*t));
            for (var star:stars) star.draw(center,t);
        }
    }

    static Vec3 eye,right,up;
    static BufferBuilder buffer;
    static void spark(Vec3 p,double radius,int color,double alpha) {
        var r=right.scale(radius);
        quad(p.subtract(r),p.add(r),up.scale(radius),color,alpha,0,1);
    }
    static void quad(Vec3 p,Vec3 q,Vec3 w,int rgb,double alpha,float a,float b) {
        if(alpha<.01) return;
        int c=0xff000000 | (int)((rgb>>16&255)*alpha)<<16 | (int)((rgb>>8&255)*alpha)<<8 | (int)((rgb&255)*alpha);
        texturedQuad(p,q,w,c,a,b);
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
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER || (shells.isEmpty() && Smoke.empty())) return;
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
            for (var shell:shells) shell.render((ticks-shell.start+partial)/20.);
            flush();
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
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
