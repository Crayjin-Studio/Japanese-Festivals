package net.japanesefestivals;

import java.util.*;
import net.minecraft.world.phys.Vec3;
import static net.japanesefestivals.Sky.*;
import static net.japanesefestivals.Festivals.Shell.*;

final class Patterns {
    private static final int[] COLORS={0xff3858,0x66ff9b,0x60caff,0xff65eb,0xffbf42,WHITE};
    private final Bloom b;
    private final Random r;
    Patterns(Bloom b,Random random) { this.b=b;r=random; }

    void build() {
        switch(b.kind) {
            case DOUBLE_CORE,TRIPLE_CORE,QUAD_CORE -> {
                int n=b.kind==DOUBLE_CORE?2:b.kind==TRIPLE_CORE?3:4;
                for(int layer=1;layer<=n;layer++) {
                    double f=layer/(n+1.);
                    int count=32+layer*25;
                    double turn=r.nextDouble()*Math.TAU;
                    for(int i=0;i<count;i++)
                        point(Bloom.direction(i,count,i*2.399963+turn).scale(36*f+.32*r.nextGaussian()),COLORS[layer-1],.95,.045*layer);
                }
                b.sphere(r,295,37,GOLD,WHITE,2.64,.49);
            }
            case WANDERERS -> {
                for(int i=0;i<39;i++) {
                    var axis=Bloom.direction(i,39,i*2.399963);
                    Vec3 u=axis.cross(new Vec3(0,1,0)).normalize();
                    var spin=new Spin(u.scale(2.6),axis.cross(u).scale(2.2),r.nextDouble()*Math.TAU,3+r.nextDouble()*4);
                    b.stars.add(new Star(axis.scale(18+r.nextDouble()*17),2+r.nextDouble(),COLORS[i%5],
                        1.54,1,.35+r.nextDouble()*.5,.7,.21,r.nextInt(),WHITE,spin));
                }
            }
            case THUNDER,GIANT_SPARKLER -> {
                boolean flash=b.kind==THUNDER;
                int count=flash?18:54;
                for(int i=0;i<count;i++) {
                    Vec3 direction=Bloom.direction(i,count,i*2.399963);
                    double launch=flash?0:r.nextDouble()*2.15;
                    double duration=flash?.54+r.nextDouble()*.74:.24+r.nextDouble()*.36;
                    var star=new Star(direction.scale(flash?37:25),launch+duration,GOLD,1.2,1.22,0,.32,
                        flash?.11:.34,r.nextInt(),GOLD,null);
                    if(flash) b.stars.add(star);
                    else b.florets.add(new Bloom.Floret(b.center,launch,GOLD,new ArrayList<>(List.of(star))));
                    flower(star.at(b.center,duration),launch+duration,flash?WHITE:0xff8136,flash?21:9,flash?13:8,flash?.28:.65);
                }
                if(!flash) b.sphere(r,26,4,0xff6227,GOLD,2.6,.23);
            }
            case SILVER_FALLS -> {
                for(int i=0;i<143;i++) {
                    double a=i*2.399963,d=6+r.nextDouble()*21;
                    b.stars.add(new Star(new Vec3(d*Math.cos(a),r.nextDouble()*15,d*Math.sin(a)),4.2+r.nextDouble(),
                        0xc9e4ff,1.07,1.17,.15,.3,1.24,r.nextInt(),WHITE,null));
                }
            }
            case DRAGON,RISING_FLOWERS -> {
                boolean dragon=b.kind==DRAGON;
                int count=dragon?26:5;
                for(int i=0;i<count;i++) {
                    double f=.16+.7*i/count;
                    Vec3 center=b.rise(f);
                    flower(center,(f-1)*b.caliber.riseTicks/20.,dragon?GOLD:COLORS[i],dragon?9:48,dragon?3:11,dragon?.56:1.22);
                }
                b.sphere(r,232,34,dragon?0x69ffd7:GOLD,WHITE,2.65,.36);
                b.sphere(r,85,15,dragon?GOLD:0xff4774,GOLD,2.1,0);
            }
            case KALEIDOSCOPE,SUNFLOWER,BUTTERFLY,CAT,SMILE -> picture();
            default -> throw new IllegalArgumentException("Missing pattern "+b.kind);
        }
    }
    private void flower(Vec3 center,double time,int color,int count,double speed,double life) {
        var petals=new ArrayList<Star>();
        double phase=r.nextDouble()*Math.TAU;
        for(int i=0;i<count;i++) {
            var v=Bloom.direction(i,count,phase+i*2.399963).scale(speed*(.8+.4*r.nextDouble()));
            petals.add(new Star(v,life*(.7+r.nextDouble()*.42),color,.96,1.32,0,.4,.15,r.nextInt(),color,null));
        }
        b.florets.add(new Bloom.Floret(center,time,color,petals));
    }
    private void point(Vec3 v,int color,double width,double delay) {
        b.stars.add(new Star(v,2.04+r.nextDouble()*.46,color,width,1.39,delay,.16,0,r.nextInt(),color,null));
    }
    private void dot(double x,double y,int color) {
        point(new Vec3(x+.26*r.nextGaussian(),y+.26*r.nextGaussian(),.63*r.nextGaussian()),color,1.38,.11);
    }
    private void line(double x,double y,double u,double v,int color) {
        int count=(int)Math.ceil(Math.hypot(u-x,v-y)/1.72);
        for(int i=0;i<count;i++) dot(x+(u-x)*i/count,y+(v-y)*i/count,color);
    }
    private void oval(double x,double y,double rx,double ry,int color) {
        int count=(int)(Math.PI*(rx+ry)/1.8);
        for(int i=0;i<count;i++) dot(x+rx*Math.cos(Math.TAU*i/count),y+ry*Math.sin(Math.TAU*i/count),color);
    }
    private void picture() {
        switch(b.kind) {
            case SMILE -> {
                oval(0,0,32,32,0xffdc36);
                for(int s:new int[]{-1,1}) oval(11*s,9,1.7,5,WHITE);
                for(int i=-13;i<=13;i++) dot(18*Math.sin(i*.1),-17*Math.cos(i*.1),0xff6573);
            }
            case CAT -> {
                for(int s:new int[]{-1,1}) {
                    line(0,16,s*11,16,GOLD);line(s*11,16,s*25,29,GOLD);line(s*25,29,s*28,2,GOLD);
                    for(int i=0;i<=24;i++) dot(s*28*Math.cos(i*Math.PI/48),2-24*Math.sin(i*Math.PI/48),GOLD);
                    oval(s*11,3,2,4,0x64ffb8);
                    line(0,-6,s*5,-10,0xff608b);
                    for(int k=-1;k<=1;k++) line(15*s,-5+k*3,37*s,-5+k*7,WHITE);
                }
            }
            case BUTTERFLY -> {
                line(0,-15,0,13,WHITE);
                for(int s:new int[]{-1,1}) {
                    line(0,12,s*8,22,WHITE);
                    for(int i=0;i<96;i++) {
                        double t=i*Math.TAU/96;
                        double vertical=Math.sin(t);
                        double x=2+(13+4*vertical)*(1-Math.cos(2*t));
                        double y=vertical*(15+11*Math.sin(2*t));
                        dot(s*x,y,i<48?0xff6abb:0x66cdff);
                    }
                    oval(s*17,12,5,4,GOLD);oval(s*11,-10,4,4,0x99ceff);
                }
            }
            case SUNFLOWER,KALEIDOSCOPE -> {
                boolean sunflower=b.kind==SUNFLOWER;
                int petals=sunflower?17:8;
                for(int i=0;i<petals;i++) {
                    double a=i*Math.TAU/petals;
                    for(int k=0;k<22;k++) {
                        double u=k*Math.TAU/22;
                        double x=22+11*Math.cos(u),y=(sunflower?3.4:7)*Math.sin(u);
                        dot(x*Math.cos(a)-y*Math.sin(a),x*Math.sin(a)+y*Math.cos(a),
                            sunflower?(k<11?0xffad16:0xffe352):COLORS[(i+k/6)%6]);
                    }
                }
                oval(0,0,10,10,sunflower?0xff6134:WHITE);
                oval(0,0,5,5,sunflower?GOLD:0x82ffef);
            }
            default -> throw new IllegalStateException();
        }
    }
}
