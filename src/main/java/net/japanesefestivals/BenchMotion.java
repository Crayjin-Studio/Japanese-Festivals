package net.japanesefestivals;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import net.japanesefestivals.Festivals.Cue;
import static java.lang.Math.*;
import static net.japanesefestivals.BenchWork.Stage.*;
import static net.japanesefestivals.Festivals.Cue.*;

/**
 * Hands, tools and materials of one gesture, in sixteenths of a block with +Z facing the worker.
 * Everything follows from the time since the gesture began, so hands never leave what they hold.
 */
final class BenchMotion {
    /** A sound at a fixed moment of the gesture. */
    record Beat(int tick,Cue cue,float gain,float pitch) {
        Beat(int tick,Cue cue,double gain) { this(tick,cue,(float)gain,1); }
    }
    private static final int[] PACK_TAPS={27,32,37},SEAM_TAPS={19,23,27};
    static final int STRIPS=8;

    static List<Beat> beats(BenchWork.Stage stage) {
        return switch(stage) {
            case EMPTY -> List.of();
            case TINT -> List.of(new Beat(2,SCOOP,.5));
            case MIX -> List.of(new Beat(1,SCOOP,.6),new Beat(10,BRUSH,.3f,.72f));
            case ROLLED -> List.of(new Beat(1,ROLL,.75),new Beat(14,ROLL,.75));
            case READY -> List.of(new Beat(1,ROLL,1),new Beat(14,ROLL,1));
            case SCOOP_ONE,SCOOP_TWO,SCOOP_THREE -> List.of(new Beat(3,SCOOP,1),new Beat(13,PACK,.45));
            case SHEET -> List.of(new Beat(1,Cue.PAPER,.9));
            case PRESSED -> List.of(new Beat(7,PRESS,1),new Beat(14,Cue.PAPER,.45),new Beat(21,JOIN,.35f,1.2f));
            case CASE -> List.of(new Beat(6,JOIN,.5));
            case FIRST,SECOND -> List.of(new Beat(4,SCOOP,.35),new Beat(11,SCOOP,.35),new Beat(18,SCOOP,.35));
            case PACKED -> List.of(new Beat(2,SCOOP,.7),new Beat(12,PACK,1),new Beat(PACK_TAPS[0],MALLET,.6),
                new Beat(PACK_TAPS[1],MALLET,.7),new Beat(PACK_TAPS[2],MALLET,.65));
            case OPEN,MOUNTED -> List.of(new Beat(6,JOIN,.4));
            case JOINED -> List.of(new Beat(13,JOIN,1),new Beat(SEAM_TAPS[0],MALLET,.6),new Beat(SEAM_TAPS[1],MALLET,.7),
                new Beat(SEAM_TAPS[2],MALLET,.65),new Beat(29,TAPE,.7));
            case PAPER -> List.of(new Beat(2,Cue.PAPER,1));
            case HALF -> List.of(new Beat(1,BRUSH,1),new Beat(8,BRUSH,1),new Beat(16,BRUSH,1),new Beat(23,BRUSH,1));
            case FINISHED -> List.of(new Beat(1,BRUSH,1),new Beat(8,BRUSH,1),new Beat(16,BRUSH,1),new Beat(23,BRUSH,1),
                new Beat(33,Cue.PAPER,.6),new Beat(39,JOIN,.35f,1.3f));
        };
    }

    final BenchWork.Stage stage;
    final double t,age;
    /** How far the hands have moved from rest to the work. */
    final double reach;
    /** Resting place of the hand that carries the tool, then both hands during the gesture. */
    Vec3 hold=new Vec3(-5.1,1.65,1.4),left=new Vec3(-4.3,2.1,1.55),right=new Vec3(3.4,5.4,2.2);
    /** The implement in the right hand. */
    Vec3 tool=new Vec3(3.4,5.4,2.2);

    // Star pan
    Vec3 pan=Vec3.ZERO;
    double tiltX,tiltZ,swirl,orbit,growth,powder,blend;
    // Paper half shell
    double form,press;
    // Packing and closing
    double close=1,charge,cover,turn,tape;
    // Pasting
    double wrap,finish;

    static double ease(double x) { x=clamp(x,0,1);return x*x*(3-2*x); }
    /** Eased progress between two fractions of the gesture. */
    double during(double from,double to) { return ease((t-from)/(to-from)); }
    /** Height of a mallet head that touches the work exactly on its beats. */
    private double strike(int[] taps) {
        double near=9;
        for(int tap:taps) near=min(near,abs(age-tap));
        return 2.3*ease(near/2.4);
    }

    BenchMotion(BenchWork work,float partial) {
        this(work.stage,work.getLevel().getGameTime()-work.start+partial);
    }

    BenchMotion(BenchWork.Stage stage,double age) {
        this.stage=stage;
        boolean idle=stage==EMPTY || age<0 || age>stage.ticks+4;
        this.age=idle?999:age;
        t=idle?1:clamp(age/stage.ticks,0,1);
        reach=idle?0:ease(age/3.5)*ease((stage.ticks+4-age)/5);
        double wave=sin(PI*t);
        switch(stage) {
            case TINT -> {
                // Colour composition runs from a paper chute held over the pan.
                powder=.5*during(.12,.9);
                tool=right=new Vec3(1.5-.8*wave,5.2+.5*wave,1.1);
            }
            case MIX -> {
                powder=.5+.5*during(.05,.42);
                blend=during(.42,1);
                double a=TAU*2.2*during(.4,1);
                tool=t<.4?new Vec3(1.1,5.3,1.1):new Vec3(2.3*cos(a),1.7,2.3*sin(a));
                right=t<.4?tool:tool.add(.7,3.4,1.2);
            }
            case ROLLED,READY -> {
                boolean second=stage==READY;
                blend=1;
                swirl=pow(wave,.7);
                double a=TAU*3*t;
                // The pan leads and the load follows a quarter turn behind.
                pan=new Vec3(.5*cos(a),.75+.12*sin(2*a),.42*sin(a)).scale(swirl);
                tiltX=.13*sin(a)*swirl;
                tiltZ=-.15*cos(a)*swirl;
                orbit=TAU*2*ease(t);
                growth=(second?.5:0)+.5*during(.12,.9);
                powder=(second?.5:1)*(1-(second?.86:.5)*during(.1,.9));
                left=hand(-5.3,1.75,1.4);
                right=hand(5.3,1.75,1.4);
            }
            case SCOOP_ONE,SCOOP_TWO,SCOOP_THREE -> {
                growth=1;powder=.07;blend=1;
                double in=during(0,.3),up=during(.46,1);
                tool=new Vec3(4.6-3.2*in+4.4*up,3.9-2.55*in+4.3*up,3.4-3*in+2*up);
                right=tool.add(1.1,1,3.3);
                left=hold;
            }
            case SHEET -> {
                hold=new Vec3(-4.6,2.6,1.6);
                left=hold;
                right=new Vec3(3.7,4.6+3.2*(1-during(0,.75)),1.9);
            }
            case PRESSED -> {
                hold=left=new Vec3(-4.6,2.6,1.6);
                // Down, rock to seat the pulp, then lift the plug away.
                press=during(.04,.3)*(1-during(.66,.92));
                form=during(.12,.32);
                double rock=during(.3,.38)*(1-during(.58,.66));
                tool=new Vec3(.28*rock*sin(age*1.15),9.6-5.3*press-.2*rock*abs(sin(age*1.15)),.28*rock*cos(age*1.15));
                right=tool.add(.4,3.3,.55);
            }
            case CASE -> {
                double down=during(0,.62);
                cover=1-down;
                left=new Vec3(-3.1,4.9+4*cover,1.5);
                right=new Vec3(3.1,4.9+4*cover,1.5);
                close=0;
            }
            case FIRST,SECOND -> {
                close=0;
                // The hand walks round the seam and leaves the stars side by side.
                double a=ring((stage==FIRST?0:8)+8*clamp((t-.08)/.8,0,1));
                tool=new Vec3(2.5*cos(a),5.9+.35*abs(sin(age*.95)),2.5*sin(a));
                right=tool.add(1.7,1.9,.7);
                left=new Vec3(-5.6,3.7,2);
            }
            case PACKED -> {
                close=0;
                charge=during(.26,.6);
                double tap=strike(PACK_TAPS);
                boolean pouring=t<.61;
                double a=age*.42;
                tool=pouring?new Vec3(.7*cos(a),7.5+.3*wave,.7*sin(a)):new Vec3(1.7*sin(age*.62),5.62+tap,.9);
                right=pouring?tool.add(1,.4,.9):tool.add(1.7,.95+.15*tap,2.6);
                left=new Vec3(-5.6,3.7,2);
            }
            case OPEN -> {
                close=0;charge=1;
                cover=1-during(0,.6);
                left=lid().add(-1.6,1.5+4*cover,1.4);
                right=new Vec3(3.1,4.8+4*cover,1.5);
            }
            case JOINED -> {
                charge=1;
                // Bring the other half over, seat it with one push, then work the seam while turning.
                close=during(0,.34);
                double tap=strike(SEAM_TAPS);
                tape=during(.74,.98);
                turn=PI*during(.4,.72)+TAU*tape;
                left=close<1?lid().add(-1.6,1.5,1.4):new Vec3(-3.4,4.9,1);
                tool=new Vec3(3.55+.75*tap,5.25+.45*tap,1.1);
                right=t<.36?new Vec3(3.2,4.7,1.5):t<.74?tool.add(1.7,.5,2.3):new Vec3(2.2,5.3,3);
            }
            case MOUNTED -> {
                tape=1;turn=PI;
                cover=1-during(0,.62);
                left=new Vec3(-2.9,5.3+4*cover,1.5);
                right=new Vec3(2.9,5.3+4*cover,1.5);
            }
            case PAPER -> {
                tape=1;turn=PI;
                right=new Vec3(5.2,3+4*(1-during(0,.7)),1.9);
                tool=right;
            }
            case HALF,FINISHED -> {
                tape=1;
                double work=stage==HALF?t:clamp(t/.7,0,1);
                wrap=(stage==HALF?0:.5)+.5*work;
                double k=wrap*STRIPS,step=min(floor(k),STRIPS-1),local=k-step;
                // Turn the ball between strokes, not under the brush.
                turn=PI+TAU*(step+ease((local-.72)/.28))/STRIPS;
                double stroke=ease(local/.72),back=ease((local-.72)/.28);
                double latitude=toRadians(74-150*(stroke-back));
                double lift=3.35+1.5*sin(PI*back);
                tool=new Vec3(.25,5.1+lift*sin(latitude),lift*cos(latitude));
                right=tool.add(1.2,1.1,2.9);
                left=new Vec3(-3.4,4.7,.9);
                if(stage==FINISHED) {
                    finish=during(.7,1);
                    if(t>.7) {
                        double f=during(.68,.8);
                        tool=new Vec3(1+2*(1-f),7.2+1.7*f,1.2);
                        right=right.lerp(tool.add(.5,.6,.8),f);
                    }
                }
            }
            default -> {}
        }
        // Leave room for the thickness of the forearm, so it does not cover the work it holds.
        if(stage!=ROLLED && stage!=READY) right=right.add(1.9,.1,1.4);
        if(stage.tool==FireworkBench.Tool.MOLD) hold=new Vec3(-4.6,2.6,1.6);
        if(stage.tool==FireworkBench.Tool.WHEEL) hold=new Vec3(-6,.9,2);
    }

    /** Centre of the upper half, from its place on the board to the seam. */
    Vec3 lid() { return new Vec3(-4.95*(1-close),.45+4.65*close+3.2*sin(PI*close),0); }

    /** A point fixed to the moving pan. */
    Vec3 hand(double x,double y,double z) {
        double y1=y*cos(tiltX)-z*sin(tiltX),z1=y*sin(tiltX)+z*cos(tiltX);
        return pan.add(x*cos(tiltZ)-y1*sin(tiltZ),x*sin(tiltZ)+y1*cos(tiltZ),z1);
    }

    /** Angle of a place on the outer ring of sixteen stars. */
    static double ring(double i) { return PI*.62+i*TAU/16; }
}
