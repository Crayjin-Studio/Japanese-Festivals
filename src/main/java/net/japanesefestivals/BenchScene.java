package net.japanesefestivals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import java.util.HashMap;
import java.util.Map;
import static java.lang.Math.*;

/** Shared, depth-tested workshop miniature. One model unit is a sixteenth of a block. */
@EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT)
public final class BenchScene {
    private record Work(int design,int step,long started) {}
    private static final Map<BlockPos,Work> work=new HashMap<>();
    private static Level world;

    static void event(Level level,BlockPos pos,int id,int active) {
        if(world!=level) { work.clear(); world=level; }
        if(active==0) work.remove(pos);
        else work.put(pos.immutable(),new Work(id/3,id%3,level.getGameTime()));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var level=Minecraft.getInstance().level;
        if(world!=level) { work.clear(); world=level; }
        if(level==null) return;
        work.entrySet().removeIf(entry -> {
            Work w=entry.getValue();
            return level.getGameTime()-w.started>BenchMenu.duration(w.step)+(w.step==2?42:160)
                    || !level.hasChunkAt(entry.getKey()) || !level.getBlockState(entry.getKey()).is(Festivals.BENCH.get());
        });
    }

    @SubscribeEvent
    public static void renderWorld(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER || work.isEmpty()) return;
        var eye=e.getCamera().getPosition();
        double now=world.getGameTime()+e.getPartialTick().getGameTimeDeltaPartialTick(false);
        work.forEach((pos,w)->{
            Vec3 origin=Vec3.atBottomCenterOf(pos.above()).subtract(eye);
            if(origin.lengthSqr()>32*32 || !world.getBlockState(pos.above()).isAir()) return;
            var transform=new Matrix4f().translation((float)origin.x,(float)origin.y,(float)origin.z).scale(.0625f);
            float light=.38f+.62f*world.getMaxLocalRawBrightness(pos.above())/15f;
            new BenchScene(transform,light).draw(w.design,w.step,(now-w.started)/BenchMenu.duration(w.step),false);
        });
    }

    static void preview(GuiGraphics gui,int x,int y,int design,int step,double progress,float yaw,float pitch) {
        gui.flush();
        gui.enableScissor(x-74,y-44,x+74,y+44);
        try {
            var transform=new Matrix4f(gui.pose().last().pose()).translate(x,y+11,70)
                    .scale(6.95f,-6.95f,6.95f).rotateX(pitch).rotateY(yaw);
            new BenchScene(transform,1).draw(design,step,progress,true);
        } finally {
            gui.disableScissor();
        }
    }

    private final Matrix4f matrix;
    private final float light;
    private BufferBuilder mesh;
    private static final int WOOD=0xb56939, DARK=0x613126, LIP=0xffbf6c, INK=0x28395c;
    private static final int[] PALETTE={0xfffaf1,0xff4557,0xffbd42,0xbf81ff,0xff6aba,0xff9030,
            0xd3e7ff,0x64d7ff,0x76f795,0xff6695};

    private BenchScene(Matrix4f matrix,float light) {
        this.matrix=matrix;
        this.light=light;
    }

    private void draw(int design,int step,double progress,boolean preview) {
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            mesh=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            if(preview) {
                box(0,-.62,0,16,.64,10,DARK);
                box(0,-.15,0,16,.3,10,WOOD);
                box(0,0,0,15,.06,9,INK);
                for(int sign:new int[]{-1,1}) box(0,.04,sign*4.1,14.6,.05,.1,LIP);
            }
            animate(design,step,clamp(progress,0,1));
            BufferUploader.drawWithShader(mesh.buildOrThrow());
        } finally {
            RenderSystem.enableCull();
        }
    }

    private void vertex(double x,double y,double z,int rgb,float shade) {
        float f=shade*light;
        mesh.addVertex(matrix,(float)x,(float)y,(float)z)
                .setColor((int)((rgb>>16&255)*f),(int)((rgb>>8&255)*f),(int)((rgb&255)*f),255);
    }

    private void box(double x,double y,double z,double width,double height,double depth,int rgb) {
        double l=x-width/2,r=x+width/2,b=y-height/2,t=y+height/2,f=z+depth/2,n=z-depth/2;
        for(int i=0;i<2;i++) {
            double v=i==0?l:r;
            float s=i==0?.88f:.62f;
            vertex(v,b,f,rgb,s);vertex(v,t,f,rgb,s);vertex(v,t,n,rgb,s);vertex(v,b,n,rgb,s);
            v=i==0?b:t; s=i==0?.46f:1;
            vertex(l,v,n,rgb,s);vertex(r,v,n,rgb,s);vertex(r,v,f,rgb,s);vertex(l,v,f,rgb,s);
            v=i==0?n:f; s=i==0?.55f:.81f;
            vertex(l,b,v,rgb,s);vertex(r,b,v,rgb,s);vertex(r,t,v,rgb,s);vertex(l,t,v,rgb,s);
        }
    }

    // Bands of latitude, with independent inner and outer faces on open hemispheres.
    private void band(double x,double y,double z,double r,double lo,double hi,
                      double angle,int segments,int color,boolean inside) {
        double r0=r*cos(lo),r1=r*cos(hi),y0=y+r*sin(lo),y1=y+r*sin(hi);
        for(int i=0;i<segments;i++) {
            double a=angle+TAU*i/segments,b=angle+TAU*(i+1)/segments;
            double mid=(hi+lo)/2;
            double diffuse=.78*sin(mid)+cos(mid)*(.36*sin((a+b)/2)-.48*cos((a+b)/2));
            float s=(float)clamp(.68+.35*(inside?-diffuse:diffuse),.34,1);
            vertex(x+r0*cos(a),y0,z+r0*sin(a),color,s);
            vertex(x+r0*cos(b),y0,z+r0*sin(b),color,s);
            vertex(x+r1*cos(b),y1,z+r1*sin(b),color,s);
            vertex(x+r1*cos(a),y1,z+r1*sin(a),color,s);
        }
    }

    private void bead(double x,double y,double z,double size,int color) {
        for(int i=-2;i<2;i++) band(x,y,z,size,i*PI/4,(i+1)*PI/4,0,7,color,false);
        box(x-size*.34,y+size*.74,z+size*.44,size*.38,size*.28,size*.36,0xfff1c6);
    }

    private void bowl(double x,double y,boolean lid,double angle) {
        for(int i=0;i<6;i++) {
            double lo=(lid?i:-i-1)*PI/12,hi=lo+PI/12;
            band(x,y,0,3.12,lo,hi,angle,24,0xd68d4f,false);
            if(!lid) band(x,y,0,2.89,lo,hi,angle,24,0xffdd9c,true);
        }
        if(!lid) for(int i=0;i<24;i++) {
            double a=i*TAU/24+angle,b=a+TAU/24;
            vertex(x+3.12*cos(a),y,3.12*sin(a),LIP,1);
            vertex(x+3.12*cos(b),y,3.12*sin(b),LIP,1);
            vertex(x+2.89*cos(b),y,2.89*sin(b),LIP,1);
            vertex(x+2.89*cos(a),y,2.89*sin(a),LIP,1);
        }
    }

    private static double ease(double p) {
        double v=clamp(p,0,1);
        return v*v*(3-2*v);
    }

    // Short indigo sleeves and split mitts, kept on the far side of the work surface.
    private void grip(double x,double y,double z,int sign) {
        box(x+sign*1.49,y+.55,z-.36,1.9,1.66,1.68,INK);
        box(x+sign*.8,y+.55,z-.36,.18,1.71,1.72,LIP);
        box(x,y+.35,z-.17,1.32,1.25,1.44,0xffedd2);
        box(x-sign*.5,y+.13,z+.48,.64,.65,.72,0xe6b68a);
    }

    private static int starColor(int design,int i) {
        return switch(BenchMenu.TYPES[design]) {
            case SENRIN -> PALETTE[1+i%9];
            case SATURN, NISHIKI -> i<16?0xffbe54:PALETTE[design];
            case CHANGING, PEONY -> i<16?0xff445b:0x6effa7;
            default -> PALETTE[design];
        };
    }

    private void animate(int design,int step,double p) {
        double roll=step==0?p:1, fill=step==1?p:step>1?1:0, wrap=step==2?p:0;
        double move=ease((fill-.86)/.14);
        double x=3.55*(1-move),y=3.46;
        double wave=sin(PI*roll),shake=wave*sin(roll*TAU*3);
        double tray=-3.55+.38*shake-5*move, z=.52*wave*cos(roll*TAU*3);
        double lift=wave*.44, shrink=1-move;
        if(shrink>.01) {
            box(tray,.39+lift,z,6.46*shrink,.54,6.46*shrink,DARK);
            box(tray,.68+lift,z,6*shrink,.08,6*shrink,0x9e5931);
            for(int sign:new int[]{-1,1}) {
                box(tray+sign*3.05*shrink,.94+lift,z,.36*shrink,.68,6.46*shrink,WOOD);
                box(tray,.94+lift,z+sign*3.05*shrink,5.76*shrink,.68,.36*shrink,LIP);
            }
            if(wave>.01) grip(tray-2.9-4*(1-ease(wave*3)),1.02+lift,z,-1);
        }
        box(x,.32,0,3.7,.58,3.7,DARK);
        box(x,.64,0,3.86,.18,3.86,LIP);
        double angle=ease((wrap-.28)/.65)*TAU*1.5;
        bowl(x,y,false,angle);
        if(wrap<.3) {
            // Three passes of the scoop. Each star moves continuously from its tray
            // position to a place on one of the curved tiers of the open casing.
            for(int i=0;i<24;i++) {
                int batch=i/8;
                double cycle=fill*3.4-batch;
                double t=ease(cycle/.63), release=ease((cycle-.55)/.22);
                double a=(i%16)*TAU/(i<16?16:8);
                double r=i<16?2.34:1.34;
                double sx=tray+(i%4-1.5)*1.21-shake*.29;
                double sz=z+(i/4-2.5)*.91+.16*wave*cos(roll*TAU*5+i);
                double size=.155+.275*ease(roll*1.42-i*.014);
                double tx=x+r*cos(a),tz=r*sin(a);
                double gather=ease(cycle/.17);
                double px=sx+(tray+7.1*t+(i%4-1.5)*.85-sx)*gather;
                double pz=sz+((batch-1)*1.82*(1-t)+(i/4%2-.5)*.85-sz)*gather;
                double py=.74+size+lift+3.5*t+1.6*sin(PI*t);
                bead(px+(tx-px)*release,py+((i<16?3.28:1.65)-py)*release,
                        pz+(tz-pz)*release,size,starColor(design,i));
            }
            if(fill>0 && fill<.88) {
                int batch=(int)(fill*3.4);
                double cycle=fill*3.4-batch;
                double t=ease(cycle/.63),back=ease((cycle-.73)/.27);
                double xx=-3.55+7.10*(t-back),yy=.64+3.5*t+1.6*sin(PI*t)-3.5*back+1.42*sin(PI*back);
                double zz=(batch-1)*1.82*(1-t)+batch*1.82*back;
                if(batch==2) { xx+=14*back; yy+=3*back; }
                box(xx,yy,zz,3.74,.19,1.96,LIP);
                box(xx,yy+.17,zz-.92,3.74,.29,.18,WOOD);
                box(xx,yy+.21,zz-1.75,.48,.43,1.76,WOOD);
                grip(xx,yy+.35,zz-2.48,1);
            }
        }
        if(step!=2 || p<=0) return;
        double close=ease(p/.30);
        double lidY=y+(1-close)*1.28+.7*sin(close*PI);
        if(close<1) {
            double lidX=-(1-close)*6;
            bowl(lidX,lidY,true,0);
            grip(lidX-2.45,lidY+1.62,0,-1);
            return;
        }
        bowl(0,y,true,angle);
        // Strips wind around the turning shell, revealing lighter paper and its dyed sash.
        for(int i=0;i<12;i++) {
            double lo=(i-6)*PI/12;
            double f=ease((p-.30)*24-i);
            if(f==0) continue;
            int paper=i==5||i==6?PALETTE[design]:i%2==0?0xffd597:0xf1b975;
            band(0,y,0,3.17,lo,lo+f*PI/12,angle,24,paper,false);
        }
        if(p<.89) {
            double a=-PI/2+clamp((p-.30)/.52,0,1)*PI;
            double h=y+sin(a)*2.94;
            double xx=3.1*cos(a)+7*(1-ease((p-.30)/.065)+ease((p-.80)/.09));
            box(xx+.42,h,0,.94,.72,1.74,0xfff2c9);
            box(xx+1.5,h,0,1.36,.52,1.26,WOOD);
            grip(xx+2.5,h,0,1);
        }
        double finish=ease((p-.84)/.16);
        if(finish>0) {
            box(0,y+3.16,0,1.25,.46*finish,1.25,DARK);
            for(int i=0;i<7;i++) box(.025*i*i,y+3.31+.19*i*finish,0,.34,.27,.29,0x78441f);
            box(0,y,3.18,1.44,1.54*finish,.12,0xb73429);
            box(0,y,3.26,.74,.72*finish,.1,0xffce64);
        }
    }
}
