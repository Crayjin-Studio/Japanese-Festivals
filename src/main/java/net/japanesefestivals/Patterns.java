package net.japanesefestivals;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;
import net.japanesefestivals.Star.*;
import static net.japanesefestivals.Sky.*;
import static net.japanesefestivals.Festivals.Shell.*;

/** How each shell is packed: where its stars sit, how hard it breaks and what each star is made of. */
final class Patterns {
    static final int RED=0xff2f38,GREEN=0x46ff78,BLUE=0x4a86ff,VIOLET=0xb05cff,YELLOW=0xffd23c,PINK=0xff4f94,
        SILVER=0xe4edff,BROCADE=0xffc061;
    private static final int[] COLORS={RED,GREEN,BLUE,PINK,YELLOW,VIOLET};
    private final Bloom b;
    private final Random r;
    Patterns(Bloom b,Random random) { this.b=b;r=random; }

    private double wobble(double amount) { return 1+r.nextGaussian()*amount; }
    private int pick(int... colors) { return colors[r.nextInt(colors.length)]; }

    private Star star(Vec3 direction,double reach,double snap,double life,int color) {
        // Burn times of real stars from one batch vary by about five percent.
        double burn=life*wobble(.035);
        var star=new Star(direction.scale(Star.muzzle(reach,snap,life)),burn,color,r.nextInt())
            .snap(snap).size(.85+.3*r.nextDouble()).drift(r.nextGaussian()*.3).bend(1).sink(4.4);
        b.stars.add(star);
        return star;
    }

    private void sphere(int count,double reach,double snap,double life,int color,Consumer<Star> style) {
        double turn=r.nextDouble()*Math.TAU;
        for(int i=0;i<count;i++) {
            Vec3 d=Bloom.direction(i,count,i*2.399963+turn+r.nextGaussian()*.05);
            style.accept(star(d,reach*wobble(.026),snap,life,color));
        }
    }

    // Chrysanthemum: a dim charcoal line to the edge, where every tip lights together.
    private void chrysanthemum(int count,double reach,int tip,int ember) {
        double when=1.32;
        sphere(count,reach,5.2,2.35,Star.CHARCOAL,s->s.hiki(when*wobble(.02),tip).tail(1.2,ember,1.15));
    }

    // Peony: points of pure colour, no line behind them.
    private void peony(int count,double reach,int color,double life) {
        sphere(count,reach,5.6,life,color,s->s.size(1.12+.2*r.nextDouble()));
    }

    void build() {
        b.hue=switch(b.kind) {
            case PEONY,CHANGING -> RED;
            case SATURN -> BLUE;
            case HEART,BUTTERFLY -> PINK;
            case DRAGON -> GREEN;
            case SILVER_FALLS,SHIRAGIKU,BEES,THUNDER -> SILVER;
            default -> BROCADE;
        };
        switch(b.kind) {
            case SHIRAGIKU -> {
                chrysanthemum(264,27,0xf3f6ff,0xffb676);
                peony(40,7,0xf3f6ff,1.9);
            }
            case PEONY -> {
                peony(236,26,RED,2.15);
                peony(84,12,GREEN,2.1);
            }
            case WILLOW -> willow();
            case GOLDEN_WEEP -> weep();
            case NISHIKI -> {
                // A softer break, then two or three normal lifetimes of gold hanging in the air.
                sphere(214,29,4.4,5.2,BROCADE,s->s.sink(5.4).tail(2.1,0xffb052,1.4).size(.8+.25*r.nextDouble())
                    .end(End.FLASH).wane(.2));
                peony(84,12.5,VIOLET,2);
            }
            case SENRIN -> thousand();
            case PALM -> palm();
            case BEES -> bees();
            case SATURN -> {
                peony(170,13.5,BLUE,2.2);
                double tilt=.32+r.nextDouble()*.24,turn=r.nextDouble()*Math.TAU;
                for(int i=0;i<96;i++) {
                    double a=Math.TAU*i/96;
                    Vec3 d=new Vec3(Math.cos(a)*Math.cos(tilt),Math.cos(a)*Math.sin(tilt),Math.sin(a)).yRot((float)turn);
                    star(d.add(0,.012*r.nextGaussian(),0),29*wobble(.012),5.2,2.3,YELLOW).size(1.2).bend(.2).scatter(.7).tail(.24,0xffb84f,.8);
                }
            }
            case CHANGING -> {
                // Every star has three shells of composition. The petals and pistil trade colours.
                sphere(246,27,5.2,2.75,RED,s->s.turn(1.45*wobble(.015),GREEN).size(1.12).tail(.85,0xff8a45,.9).tailEnd=1.1);
                sphere(92,12.5,5.2,2.7,GREEN,s->s.turn(1.45*wobble(.015),RED).size(1.05));
            }
            case HEART -> heart();
            case DOUBLE_CORE,TRIPLE_CORE,QUAD_CORE -> cores(b.kind==DOUBLE_CORE?2:b.kind==TRIPLE_CORE?3:4);
            case WANDERERS -> wanderers();
            case THUNDER -> {
                for(int i=0;i<22;i++) {
                    Vec3 d=Bloom.direction(i,22,i*2.399963+r.nextDouble());
                    double delay=.34+1.15*Math.pow(r.nextDouble(),.8);
                    var carrier=star(d,22*(.7+.4*r.nextDouble()),4.5,2.2,Star.CHARCOAL);
                    carrier.life=delay;
                    carrier.glow=.3;
                    flower(carrier.at(b.center,delay),delay,SILVER,15,30,7.5,.62,
                        s->s.tail(.24,0xf2f0ff,.9).wane(.4).end(End.CRACKLE));
                }
            }
            case GIANT_SPARKLER -> sparkler();
            case SILVER_FALLS -> cascade();
            case DRAGON -> {
                for(int i=0;i<22;i++) {
                    double f=.12+.78*i/22;
                    flower(b.rise(f),(f-1)*b.caliber.riseTicks/20.,SILVER,2.4,9,2.6,.5,s->s.tail(.2,SILVER,.7));
                }
                chrysanthemum(236,27,GREEN,0xffa95e);
                peony(80,12,PINK,2.2);
            }
            case RISING_FLOWERS -> {
                for(int i=0;i<5;i++) {
                    double f=.3+.52*i/4.;
                    flower(b.rise(f),(f-1)*b.caliber.riseTicks/20.,COLORS[i],3.4,44,8.5,1.05,s->s.tail(.12,Star.CHARCOAL,.6));
                }
                chrysanthemum(248,27,YELLOW,0xffa95e);
                peony(80,12,RED,2.2);
            }
            case KALEIDOSCOPE -> kaleidoscope();
            case SUNFLOWER -> sunflower();
            case BUTTERFLY -> butterfly();
            case CAT -> cat();
            case SMILE -> {
                oval(0,0,24,24,YELLOW,52);
                for(int s:new int[]{-1,1}) oval(8.5*s,7,1.3,3.2,SILVER,9);
                for(int i=-9;i<=9;i++) dot(14*Math.sin(i*.13),-13.5*Math.cos(i*.13)+.4,RED);
            }
        }
    }

    // Concentric spheres must share one centre and go out at one moment.
    private void cores(int n) {
        int[] colors={SILVER,RED,BLUE,GREEN};
        chrysanthemum(300,30,b.kind==TRIPLE_CORE?GREEN:SILVER,0xffa95e);
        for(int layer=0;layer<n;layer++) {
            double f=(layer+1.)/(n+1);
            int color=colors[(layer+(n==3?1:0))%4];
            sphere(26+(int)(130*f*f),30*f*.97,5.2,2.3,color,s->s.size(1.02));
        }
    }

    // Willow: a weak break drops one cluster of long-burning stars, which hang as separate threads.
    private void willow() {
        for(int i=0;i<104;i++) {
            double a=i*2.399963+r.nextGaussian()*.2,out=Math.sqrt((i+.5)/104);
            Vec3 d=new Vec3(Math.cos(a)*out,.62*Math.sqrt(1-.8*out*out)+.12*r.nextGaussian(),Math.sin(a)*out);
            star(d,27*wobble(.1),2.6,6.6+.5*r.nextGaussian(),0xffa650).sink(7.2+.6*r.nextGaussian())
                .size(.86+.2*r.nextDouble()).wane(.4).ignite(.03+.1*r.nextDouble()).tail(3.8,0xff9c45,1.7).bend(.7).scatter(.6).glow=.8;
        }
    }

    // The long brocade of a finale: a full round break of charcoal stars with little oxidiser. They burn two to three
    // times as long as other stars, so the sphere bends over, and its threads come down almost to the ground.
    private void weep() {
        double turn=r.nextDouble()*Math.TAU;
        for(int i=0;i<264;i++) {
            Vec3 d=Bloom.direction(i,264,i*2.399963+turn+r.nextGaussian()*.09);
            star(d,47*wobble(.045),5,10.6*wobble(.05),0xffcf94).sink(5.3*wobble(.07)).size(.56+.18*r.nextDouble()).drift(.16*r.nextGaussian())
                .wane(.3).tail(4.4,0xffb974,3).bend(.45).scatter(.3).end(i%3==0?End.BLINK:End.PLAIN).glow=.8;
        }
    }

    // Cascade: a flat, wide break. Once their speed is spent the stars fall side by side, like a blind let down.
    private void cascade() {
        for(int i=0;i<172;i++) {
            double a=i*2.399963,out=.28+.72*Math.sqrt((i+.5)/172);
            Vec3 d=new Vec3(Math.cos(a)*out,.17+.07*r.nextGaussian(),Math.sin(a)*out);
            star(d,29,3.6,6.4,SILVER).sink(6.6+.25*r.nextGaussian()).size(.72+.2*r.nextDouble()).drift(.12*r.nextGaussian())
                .wane(.25).tail(3.1,0xd9e4ff,1.5).bend(.6).scatter(.6).end(i%3==0?End.BLINK:End.PLAIN);
        }
    }

    // Small shells ride out dark. They were lit by the same flash, so they open as one field.
    private void thousand() {
        int[] palette={RED,GREEN,BLUE,YELLOW,PINK,VIOLET};
        double turn=r.nextDouble()*Math.TAU;
        for(int i=0;i<29;i++) {
            Vec3 d=Bloom.direction(i,29,turn+i*2.399963+r.nextGaussian()*.12);
            double delay=1+.055*r.nextGaussian();
            var carrier=star(d,25*(.62+.42*Math.cbrt(r.nextDouble())),4,2.2,Star.CHARCOAL).size(.6);
            carrier.life=delay;
            carrier.glow=.16;
            double kick=1/(1+4*delay);
            Vec3 drift=carrier.v.scale(kick*.35);
            int color=palette[i%6];
            flower(carrier.at(b.center,delay),delay,color,3.6,34,7.4*wobble(.06),1.3,s->{
                s.v=s.v.add(drift);
                s.tail(.34,0xffa04c,.65).tailEnd=.55;
                s.size*=.8;
            });
        }
    }

    // Coconut palm: a dozen heavy comets instead of a sphere. Each frond is one thick brush stroke.
    private void palm() {
        double turn=r.nextDouble()*Math.TAU;
        for(int i=0;i<12;i++) {
            double a=turn+i*2.399963;
            Vec3 axis=new Vec3(Math.cos(a),.92-i*.115,Math.sin(a)).normalize();
            double reach=25*wobble(.07);
            star(axis,reach,3.4,3.8,BROCADE).size(1.9).sink(4.6).tail(2.7,0xffb04a,3.4).wane(.3);
            for(int n=0;n<5;n++) {
                Vec3 d=axis.add(r.nextGaussian()*.036,r.nextGaussian()*.036,r.nextGaussian()*.036);
                star(d,reach*(.8+.2*r.nextDouble()),3.4,3.5,BROCADE).size(.85).sink(4.8).tail(2.4,0xffa642,2).wane(.45);
            }
        }
    }

    // Side-vented tubes: each one whirls on its own thrust and throws a ring of silver sparks.
    private void bees() {
        for(int i=0;i<58;i++) {
            Vec3 d=Bloom.direction(i,58,r.nextDouble()*Math.TAU);
            Vec3 u=d.cross(new Vec3(.1,1,.2)).normalize();
            var spin=new Spin(u,d.cross(u),r.nextDouble()*Math.TAU,(r.nextBoolean()?1:-1)*(15+r.nextDouble()*13),1.0+.8*r.nextDouble());
            star(d,8+17*r.nextDouble(),4.4,2.1+.8*r.nextDouble(),SILVER).ignite(.05+.32*r.nextDouble()).spin(spin)
                .push(new Vec3(r.nextGaussian(),r.nextGaussian()*.8+.5,r.nextGaussian()).scale(3.3),.35+.6*r.nextDouble())
                .size(1.05).sink(1.6).tail(.42,0xe9edff,1.6).wane(.12);
        }
    }

    // Flying stars burn from one end only: a short coast, then a nearly straight run on their own jet.
    private void wanderers() {
        for(int i=0;i<44;i++) {
            Vec3 d=Bloom.direction(i,44,i*2.399963+r.nextGaussian()*.3);
            Vec3 run=new Vec3(r.nextGaussian(),r.nextGaussian()*.75+.15,r.nextGaussian()).normalize().scale(10+7*r.nextDouble());
            Vec3 u=run.cross(new Vec3(.2,1,.1)).normalize();
            int color=COLORS[i%6];
            star(d,8+7*r.nextDouble(),6,2.15+.35*r.nextDouble(),color).ignite(.14+.16*r.nextDouble())
                .push(run,.3+.22*r.nextDouble()).spin(new Spin(u,run.cross(u).normalize(),r.nextDouble()*Math.TAU,3+3*r.nextDouble(),.4))
                .size(1.15).sink(1).tail(.42,Star.blend(color,0xffe0b8,.5),.9);
        }
    }

    // Branching sparks, each generation finer than the last, around a hanging red bead.
    private void sparkler() {
        for(int i=0;i<96;i++) {
            Vec3 d=Bloom.direction(i,96,i*2.399963);
            double launch=Math.pow(r.nextDouble(),1.4)*2.5,life=.32+.2*r.nextDouble(),reach=12+10*r.nextDouble();
            var twig=new Star(d.scale(Star.muzzle(reach,6,life)),life,0xffb35c,r.nextInt()).snap(6).size(.75).bend(1).scatter(.6).tail(.6,0xffa24a,1.3);
            b.florets.add(new Bloom.Floret(b.center,launch,0xff9a45,.8,new ArrayList<>(List.of(twig))));
            Vec3 fork=twig.at(b.center,life);
            flower(fork,launch+life,0xffa851,1.1,8,7,.36,s->s.size(.62).tail(.4,0xff9640,1.05));
            Vec3 next=fork.add(d.scale(3.4)).add(r.nextGaussian()*2,r.nextGaussian()*2,r.nextGaussian()*2);
            flower(next,launch+life+.2,0xff9a45,.8,6,4,.28,s->s.size(.5).tail(.3,0xff8432,.9));
        }
        for(int i=0;i<30;i++) star(Bloom.direction(i,30,i*2.399963),2.1,4,3.1,0xff6a2c).size(1.5).sink(.7).tail(.2,0xff6a2c,.8);
    }

    // Stars of one colour are bagged together, so each bag opens as its own petal.
    private void kaleidoscope() {
        for(int i=0;i<13;i++) {
            Vec3 axis=Bloom.direction(i,13,i*2.399963+r.nextGaussian()*.1);
            int color=COLORS[i%6];
            for(int k=0;k<19;k++) {
                Vec3 d=axis.add(r.nextGaussian()*.115,r.nextGaussian()*.115,r.nextGaussian()*.115).normalize();
                star(d,27*(.66+.36*Math.sqrt(r.nextDouble())),5,2.3,color).size(1.02).tail(.75,Star.blend(color,Star.CHARCOAL,.45),.8);
            }
        }
        peony(34,6,SILVER,1.8);
    }

    // A ball of seeds and one flat ring of broad petals.
    private void sunflower() {
        sphere(108,10.5,5.2,2.35,0xff7a2a,s->s.size(.95).turn(1.5,0xff5a20));
        for(int i=0;i<23;i++) {
            double a=i*Math.TAU/23;
            for(int k=0;k<6;k++) {
                double aside=(k-2.5)*.024*(k%2==0?1:-1);
                star(b.facing(Math.cos(a+aside),Math.sin(a+aside),r.nextGaussian()*.035),28*(.79+.043*k),4.8,2.4,YELLOW)
                    .size(1.2).tail(1,0xffb23a,1.5);
            }
        }
    }

    // Two pairs of fans. Seen edge-on they close up, as the real pattern shell does.
    private void butterfly() {
        for(int side:new int[]{-1,1}) {
            for(int i=0;i<104;i++) {
                boolean upper=i<64;
                double f=upper?i/63.:(i-64)/39.,a=Math.toRadians(upper?12+58*f:-62+54*f);
                double edge=upper?.74+.26*Math.sin(Math.PI*Math.pow(f,.8)):.62+.1*Math.sin(Math.PI*f);
                double reach=28*edge*(i%3==0?.55:1);
                star(b.facing(side*Math.cos(a),Math.sin(a),.05*r.nextGaussian()),reach*wobble(.015),5,2.35,
                    i%3==0?PINK:BLUE).size(1.05).bend(.25).scatter(.7).tail(.48,i%3==0?0xff8a90:0x86a8ff,.85);
            }
            for(int k=0;k<6;k++) dot(side*(1.2+k*1.15),13+k*1.9-.12*k*k,YELLOW);
        }
        for(int k=0;k<13;k++) dot(0,-9+k*1.7,YELLOW);
    }

    private void cat() {
        for(int s:new int[]{-1,1}) {
            line(0,13,s*8,13,BROCADE);line(s*8,13,s*17,22,BROCADE);line(s*17,22,s*20,3,BROCADE);
            for(int i=0;i<=17;i++) dot(s*20*Math.cos(i*Math.PI/34),2-18*Math.sin(i*Math.PI/34),BROCADE);
            oval(s*8,3,1.4,2.8,GREEN,8);
            line(0,-4.5,s*4,-7.5,RED);
            for(int k=-1;k<=1;k++) line(11*s,-3.5+k*2.3,28*s,-3.5+k*5.2,SILVER);
        }
    }

    private void heart() {
        for(int i=0;i<72;i++) {
            double a=Math.TAU*i/72;
            dot(1.46*16*Math.pow(Math.sin(a),3),
                1.46*(13*Math.cos(a)-5*Math.cos(2*a)-2*Math.cos(3*a)-Math.cos(4*a)+2),PINK);
        }
    }

    private void flower(Vec3 center,double time,int color,double flash,int count,double reach,double life,Consumer<Star> style) {
        var petals=new ArrayList<Star>();
        double phase=r.nextDouble()*Math.TAU;
        for(int i=0;i<count;i++) {
            Vec3 v=Bloom.direction(i,count,phase+i*2.399963).scale(Star.muzzle(reach*wobble(.04),5.5,life));
            var petal=new Star(v,life*wobble(.04),color,r.nextInt()).snap(5.5).size(.85+.2*r.nextDouble()).sink(2).bend(.8).scatter(.6);
            style.accept(petal);
            petals.add(petal);
        }
        b.florets.add(new Bloom.Floret(center,time,color,flash,petals));
    }

    // Outline stars leave with matched weight and charge, which keeps the drawing true while it grows.
    private void dot(double x,double y,int color) {
        double reach=Math.hypot(x,y);
        Vec3 d=b.facing(x+.3*r.nextGaussian(),y+.3*r.nextGaussian(),.7*r.nextGaussian());
        star(d.scale(1/Math.max(.2,reach)),reach,5,2.4*wobble(.03),color).size(1.0+.3*r.nextDouble()).sink(2.6).drift(0).bend(0);
    }
    private void line(double x,double y,double u,double v,int color) {
        int count=(int)Math.ceil(Math.hypot(u-x,v-y)/1.9);
        for(int i=0;i<count;i++) dot(x+(u-x)*i/count,y+(v-y)*i/count,color);
    }
    private void oval(double x,double y,double rx,double ry,int color,int count) {
        for(int i=0;i<count;i++) dot(x+rx*Math.cos(Math.TAU*i/count),y+ry*Math.sin(Math.TAU*i/count),color);
    }
}
