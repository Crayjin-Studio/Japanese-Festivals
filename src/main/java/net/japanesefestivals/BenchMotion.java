package net.japanesefestivals;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** Positions in sixteenths of a block. +Z faces the worker. Hands and props use the same clock. */
final class BenchMotion {
    final int step;
    final double t,roll,shake,slide,lift,move,close,wrap,reach;
    final double tray,bowl;
    final Vec3 scoop,left,right;

    static double ease(double x) { x=clamp(x,0,1); return x*x*(3-2*x); }

    BenchMotion(BenchWork work,float partial) {
        step=work.count-1;
        double age=work.getLevel().getGameTime()-work.start+partial;
        t=clamp(age/work.action().ticks,0,1);
        reach=ease(age/3)*ease((work.action().ticks+4-age)/5);
        roll=clamp((step-1+t)/2,0,1);
        double wave=sin(PI*t);
        boolean rolling=step==1 || step==2;
        shake=rolling?.69*wave*sin(2*TAU*t):0;
        slide=rolling?.48*wave*cos(2*TAU*t):0;
        lift=rolling?.65*wave:0;
        move=step==8?ease((t-.69)/.31):step>8?1:0;
        tray=-3.55+shake-4*move;
        bowl=3.55*(1-move);
        close=step==9?ease(t):step>9?1:0;
        wrap=clamp((step-10+ease(t))/2,0,1);
        int batch=clamp((step-3)/2,0,2);
        double pick=step%2==1?ease(t):1;
        double pour=step%2==0?ease((t-.12)/.68):0;
        scoop=new Vec3(-3.55+7.1*pour,.74+.43*sin(PI*pick)+3.54*pour+2.36*sin(PI*pour),
                (batch-1)*1.82*(1-pour)+.8*sin(PI*pick));
        Vec3 l=new Vec3(-7.34+shake,1.15+lift,slide+2.85);
        Vec3 r=new Vec3(6,2.2,1.7);
        if (rolling) r=new Vec3(.45+shake,.93+lift,slide+2.9);
        if (step>=3 && step<=8) {
            l=scoop.add(-1.34,.16,3.36);
            r=new Vec3(7.05-3.5*move,2.66,1.82);
        }
        if(step==9) {
            l=new Vec3(-4.68*(1-close)-2.36,1.17+3.36*close+3.5*sin(PI*close),1.3);
            r=new Vec3(2.75,3.28,1.42);
        }
        if(step>=10) {
            double a=PI*(wrap-.5);
            l=new Vec3(-2.98,3.42-.86*sin(a),1.27);
            r=new Vec3(1.1+2.8*cos(a),3.86+2.84*sin(a),1.62);
        }
        left=l;
        right=r;
    }
}
