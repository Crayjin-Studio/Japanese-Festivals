package net.japanesefestivals;

import java.util.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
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
    static final int GOLD=0xffac45, WHITE=0xfff4e1;
    static long ticks;
    static Object world;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (world!=MC.level) {
            shells.clear();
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
        shells.removeIf(b -> b.tick());
    }

    record Star(Vec3 v,double life,int color,double phase) {
        Vec3 at(Vec3 center,double t) {
            double drag=(1-Math.exp(-1.45*t))/1.45;
            return center.add(v.scale(drag)).add(.42*t*t,2.6*drag-3.2*(t-drag),0);
        }
    }

    static class Bloom {
        final long start=ticks;
        final Vec3 base,center;
        final int kind;
        final List<Star> stars=new ArrayList<>();
        Bloom(Festivals.Shot shot) {
            base=Vec3.atBottomCenterOf(shot.pos().above());
            kind=shot.kind();
            Random rng=new Random(shot.seed());
            center=base.add(rng.nextDouble()*2-1,60,rng.nextDouble()*2-1);
            int hue=switch(kind) {case 1 -> 0xff1d43;case 2 -> GOLD;case 3 -> 0xff8d35;default -> WHITE;};
            ring(rng,kind==2?275:234,kind==2?28:34,hue,kind>=2?3.85:2.5);
            if(kind==1 || kind==3) ring(rng,88,16,kind==1?0x50ff94:0x967aff,2.3);
            ring(rng,48,9,WHITE,.38);
        }
        void ring(Random rng,int count,double speed,int color,double life) {
            double rotation=rng.nextDouble()*6.28;
            for(int i=0;i<count;i++) {
                double y=1-(2*i+1.)/count, r=Math.sqrt(1-y*y), a=i*2.399963+rotation+rng.nextGaussian()*.019;
                var v=new Vec3(Math.cos(a)*r,y,Math.sin(a)*r).scale(speed*(1+rng.nextGaussian()*.046));
                stars.add(new Star(v,life*(.82+rng.nextDouble()*.36),color,rng.nextDouble()*100));
            }
        }
        void sound(int index,Vec3 pos,int age,int offset) {
            double distance=MC.gameRenderer.getMainCamera().getPosition().distanceTo(pos);
            if (age==offset) delay[index]=offset+(int)Math.round(distance*20/343);
            if (age==delay[index])
                MC.level.playLocalSound(pos.x,pos.y,pos.z,Festivals.AUDIO.get(index).get(),SoundSource.BLOCKS,
                    index==1?2f:index==0?1f:.65f,.94f+MC.level.random.nextFloat()*.12f,false);
        }
        final int[] delay={-1,-1,-1};
        boolean tick() {
            int age=(int)(ticks-start)-1;
            sound(0,base,age,0);
            sound(1,center,age,52);
            if(kind>=2) sound(2,center,age,64);
            return age>150;
        }
        Vec3 rise(double t) {
            return base.lerp(center,t*(1.58-.58*t)).add(Math.sin(t*14)*.09,0,0);
        }
        void render(double age) {
            if(age<0) return;
            double t=age-2.6;
            if(age<.16) spark(base,3,GOLD,1-age/.16);
            for(int i=0;i<92;i++) {
                double a=age-i*.012;
                if(a<0 || a>2.6) continue;
                double f=1-i/92.;
                spark(rise(a/2.6).add(.09*Math.sin(41*a),-.009*i,.06*Math.cos(61*a)),.42*f+.12,GOLD,f*f);
            }
            if(t<0) { spark(rise(age/2.6),.92,WHITE,1);return; }
            if(t<.5) spark(center,14+t*22,WHITE,Math.exp(-10*t));
            // Backscatter from the expanding cloud of illuminated smoke.
            for(int i=0;i<16;i++) {
                double a=i*2.4, r=Math.sqrt(i)*Math.min(t,1.5)*2.2;
                Vec3 haze=center.add(r*Math.sin(a)+t*t,.55*r*Math.cos(a)+t,0);
                spark(haze,8+7*t,kind==1?0xff6868:kind==0?0xffe9dc:GOLD,.092*Math.exp(-1.45*t));
            }
            for(var s:stars) {
                if(t>s.life) continue;
                double fade=Math.min(1,(s.life-t)*2.4);
                var head=s.at(center,t);
                int color=t<.12?WHITE:s.color;
                spark(head,.37,WHITE,fade*.85);
                spark(head,1.12,color,fade*.29);
                spark(head,3.9,color,fade*.065);
                double tail=Math.min(t,kind==1?.78:kind==0?1.95:2.75);
                int steps=kind==1?12:kind==0?22:34;
                Vec3 last=head;
                for(int i=1;i<=steps;i++) {
                    double fraction=(double)i/steps, a=t-tail*(1-Math.pow(1-fraction,1.85));
                    var p=s.at(center,a).add(0,-.55*(t-a)*(t-a),0);
                    double light=fade*(1-Math.pow(fraction,kind==1?1.4:3));
                    if(kind>=2) light*=.72+.28*Math.cos(s.phase+Math.floor(a*23)*16+t*12);
                    strip(last,p,.105+light*.036,color,light*.94);
                    strip(last,p,.55,color,light*.15);
                    if(kind>=2 && light>.52) spark(p,.24,WHITE,light);
                    last=p;
                }
            }
        }
    }

    static Vec3 eye,right,up;
    static BufferBuilder buffer;
    static void spark(Vec3 p,double radius,int color,double alpha) {
        var r=right.scale(radius);
        quad(p.subtract(r),p.add(r),up.scale(radius),color,alpha,0,1);
    }
    static void strip(Vec3 p,Vec3 q,double width,int color,double alpha) {
        Vec3 normal=q.subtract(p).cross(p.subtract(eye)).normalize().scale(width);
        quad(p,q,normal,color,alpha,.49f,.51f);
    }
    static void quad(Vec3 p,Vec3 q,Vec3 w,int rgb,double alpha,float a,float b) {
        if(alpha<.01) return;
        int c=0xff000000 | (int)((rgb>>16&255)*alpha)<<16 | (int)((rgb>>8&255)*alpha)<<8 | (int)((rgb&255)*alpha);
        vertex(p,w,-1,c,a,0);vertex(q,w,-1,c,b,0);
        vertex(q,w,1,c,b,1);vertex(p,w,1,c,a,1);
    }
    static void vertex(Vec3 p,Vec3 w,int sign,int c,float u,float v) {
        buffer.addVertex((float)(p.x-eye.x+sign*w.x),(float)(p.y-eye.y+sign*w.y),(float)(p.z-eye.z+sign*w.z)).setUv(u,v).setColor(c);
    }
    @SubscribeEvent
    public static void draw(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER || shells.isEmpty()) return;
        eye=e.getCamera().getPosition();
        right=new Vec3(new Vector3f(1,0,0).rotate(e.getCamera().rotation()));
        up=new Vec3(new Vector3f(0,1,0).rotate(e.getCamera().rotation()));
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(1,1);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0,GLOW);
        buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        for(var shell:shells) shell.render((ticks-shell.start+e.getPartialTick().getGameTimeDeltaPartialTick(false))/20.);
        var mesh=buffer.build();
        if(mesh!=null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
