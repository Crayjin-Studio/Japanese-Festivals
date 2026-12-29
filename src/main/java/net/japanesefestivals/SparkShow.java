package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import static net.japanesefestivals.Sky.*;
import static net.japanesefestivals.Novelty.Type.*;

/** Local, deterministic emitters. Time in seconds, distances in blocks. */
final class SparkShow {
    static final List<SparkShow> active=new ArrayList<>();
    static final int[] RAIN={0xff3344,0xffae39,0x66ff94,0x66beff,0xff70eb};
    private static final String[] FESTIVAL={
        "..###..#####.",".#..#......#.","#.##....#.#..",".##.#....#...","..##...#..#..",
        ".#..#####..#.","#...........#","..#########..","......#......",".##...#..##..",
        "#.....#....#.","....###.....#"};
    private static final String[] FISH={
        "......##.........",".....####........","...########....##",".###..#####...###",
        "####..######.###.","###############..",".###########.###.","...#######....###","......###......##"};
    final Novelty.Type type;
    final long start=ticks,seed;
    final Vec3 origin,axis;
    final int duration;
    Vec3 mouse;
    double heading;

    private SparkShow(Festivals.Shot shot,Vec3 pos,Novelty.Type type) {
        this.type=type;
        seed=shot.seed();
        axis=Vec3.atLowerCornerOf(Direction.from2DDataValue(shot.axis()).getClockWise().getNormal());
        origin=mouse=pos;
        heading=unit(19)*Math.TAU;
        duration=type==SENKO?16:type==MOUSE?95:type==JET?130:235;
    }
    static void clear() { active.clear(); }
    static void start(Festivals.Shot shot) {
        int n=-shot.kind()-1;
        SparkShow show;
        if(shot.kind()==-100) {
            if(!(MC.level.getEntity((int)shot.seed()) instanceof Player p)) return;
            show=new SparkShow(shot,tip(p,shot.axis()==0,true,1),SENKO);
        } else {
            if(n<0 || n>=SENKO.ordinal()) return;
            show=new SparkShow(shot,Vec3.atBottomCenterOf(shot.pos().above()).add(0,.08,0),Novelty.Type.values()[n]);
        }
        if(active.size()>=32) active.removeFirst();
        active.add(show);
    }
    static boolean empty() {
        if(!active.isEmpty()) return false;
        for(var p:MC.level.players()) if(p.isUsingItem() && p.getUseItem().getItem() instanceof Novelty) return false;
        return true;
    }
    static void tick() {
        active.removeIf(s->ticks-s.start>=s.duration);
        for(var s:active) {
            int t=(int)(ticks-s.start);
            if(s.type==MOUSE) {
                s.heading+=.36*Math.sin(t*.4)+.19+(s.unit(t)-.5)*.32;
                Vec3 next=s.mouse.add(.24*Math.cos(s.heading),0,.24*Math.sin(s.heading));
                BlockPos p=BlockPos.containing(next);
                if(MC.level.hasChunkAt(p) && MC.level.isEmptyBlock(p) &&
                    MC.level.getBlockState(p.below()).isFaceSturdy(MC.level,p.below(),Direction.UP)) s.mouse=next;
                else s.heading+=Math.PI*.88;
            }
            if(s.type==SENKO || t>=s.duration-20) continue;
            float tone=.92f+(float)s.unit(t)*.2f;
            // Overlap long recordings instead of looping a short one.
            if(t%46==2) Reports.ground(Festivals.Cue.SIZZLE,s.mouse.add(0,s.type==NIAGARA?6:1,0),s.type==NIAGARA?.62f:s.type==MOUSE?.34f:.44f,tone*(s.type==NIAGARA?.84f:1.1f));
            if(t%51==25) Reports.ground(Festivals.Cue.CRACKLE,s.mouse,s.type==NIAGARA?.3f:.2f,tone*1.15f);
        }
    }
    private double unit(int i) {
        long x=seed+i*0x9e3779b97f4a7c15L;
        x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;
        x=(x^(x>>>27))*0x94d049bb133111ebL;
        return ((x^(x>>>31))>>>11)*0x1.0p-53;
    }
    private Vec3 plane(double x,double y) { return origin.add(axis.scale(x)).add(0,y,0); }
    private static void glow(Vec3 p,double size,int color,double power) {
        spark(p,size,color,power);
        spark(p,size*2.8,color,power*.21);
    }
    static void draw(float partial) {
        for(var show:active) if(show.origin.distanceToSqr(eye)<164*164) show.render((ticks-show.start+partial)/20.);
        for(var p:MC.level.players()) {
            if(!p.isUsingItem() || !(p.getUseItem().getItem() instanceof Novelty item) || p.position().distanceToSqr(eye)>64*64) continue;
            boolean main=p.getUsedItemHand()==InteractionHand.MAIN_HAND;
            Vec3 point=tip(p,main,item.type==SENKO,partial);
            Vec3 handle=grip(p,main,partial);
            Vec3 w=point.subtract(handle).cross(point.subtract(eye)).normalize().scale(item.type==SENKO?.014:.024);
            Vec3 joint=handle.lerp(point,.58);
            quad(handle.lerp(point,-.56),joint,w,0xbc8964,.76,.48f,.52f);
            quad(joint,point,w,item.type==SENKO?0xf1b562:0xff8255,.95,.48f,.52f);
            double age=(p.getTicksUsingItem()+partial)/20.;
            if(item.type==SENKO) senko(point,age,p.getId());
            else stream(point,point.subtract(handle).normalize(),age,item.type==RAINBOW);
        }
    }
    private static Vec3 handPoint(Player p,boolean main,float partial,double reach,double offset,double down) {
        Vec3 front=p.getViewVector(partial);
        double side=(p.getMainArm()==HumanoidArm.RIGHT)==main?1:-1;
        Vec3 horizontal=Vec3.directionFromRotation(0,p.getViewYRot(partial)+90);
        Vec3 vertical=horizontal.cross(front);
        return p.getEyePosition(partial).add(front.scale(reach)).add(horizontal.scale(offset*side)).add(vertical.scale(-down));
    }
    static Vec3 grip(Player p,boolean main,float partial) {
        return handPoint(p,main,partial,.51,.31,.11);
    }
    private static Vec3 tip(Player p,boolean main,boolean senko,float partial) {
        return handPoint(p,main,partial,.81,.18,senko?.29:.065);
    }

    private void render(double t) {
        double remaining=duration/20.-t;
        if(type==SENKO) {
            glow(origin.add(0,-4.9*t*t,0),.057,0xff6332,Math.max(0,1-t*1.7));
            return;
        }
        if(type==PICTURE || type==LETTERS) {
            String[] rows=type==PICTURE?FISH:FESTIVAL;
            for(int y=0;y<rows.length;y++) for(int x=0;x<rows[y].length();x++) {
                if(rows[y].charAt(x)!='#' || t<x*.045) continue;
                Vec3 pos=plane((x-(rows[y].length()-1)*.5)*.59,2+(rows.length-y)*.59);
                int color=type==LETTERS?GOLD:y<4?0xff5129:WHITE;
                // Each lance is a small paper tube tied on by hand, burning almost white at its mouth.
                pos=pos.add(0,.07*(unit(x*17+y*3)-.5),0).add(axis.scale(.07*(unit(x*5+y*23)-.5)));
                double flame=(.78+.22*unit(31*x+y+(int)(t*22)))*Math.min(1,remaining*2);
                spark(pos,.3,color,flame);
                spark(pos,1.25,color,flame*.24);
                spark(pos,.15,WHITE,flame*.85);
                double f=(t*2+unit(x*79+y))%1;
                spark(pos.add(.17*f,-.69*f*f,0),.16,color,1-f);
            }
            return;
        }
        if(type==MOUSE) {
            glow(mouse,.26,RAIN[(int)(t*2)%5],Math.min(1,remaining*4));
            for(int i=0;i<42;i++) {
                double a=heading+2.3+1.7*unit(i),f=(t*4+unit(i+81))%1;
                spark(mouse.add(f*Math.cos(a),.16*Math.sin(f*Math.PI),f*Math.sin(a)),.09,GOLD,1-f);
            }
            return;
        }
        if(type==NIAGARA) { curtain(t,remaining);return; }
        int count=type==JET?300:760;
        double lifetime=type==ARCH?1.55:type==WHEEL?.85:type==JET?1.18:2.1;
        for(int i=0;i<count;i++) {
            double age=(t+lifetime*unit(i))%lifetime, born=t-age;
            if(born<0 || remaining+age<lifetime*.65) continue;
            int k=i*7+(int)Math.floor(born/lifetime+.00001)*257;
            double f=age/lifetime;
            Vec3 p=flight(i,k,age,born);
            if(p.y<origin.y) continue;
            // The eye joins about a thirtieth of a second of motion into a short streak.
            Vec3 before=flight(i,k,Math.max(0,age-.034),born);
            int color=type==JET?RAIN[(int)(born*1.4)%5]:type==WHEEL?(i%2==0?0xff6945:WHITE):unit(k)<.29?WHITE:GOLD;
            double alpha=(1-f*f)*Math.min(1,remaining*2),size=.05+.07*unit(k+3);
            stroke(before,p,size,Star.blend(color,0xffa04a,f*f*(type==JET?.1:.6)),alpha);
            if(i%3==0) spark(p,size*3.2,color,alpha*.2);
        }
        if(type==WHEEL) for(int i=0;i<4;i++) {
            double a=t*8+Math.sin(t)+i*Math.PI/2;
            glow(plane(2*Math.cos(a),6+2*Math.sin(a)),.3,i%2==0?0xffa080:WHITE,Math.min(1,remaining*2));
        }
        else if(type!=ARCH) {
            glow(origin.add(0,.12,0),.34,type==JET?RAIN[(int)(t*1.4)%5]:0xffe2a8,(.8+.2*unit((int)(t*25)))*Math.min(1,remaining*2));
        }
    }

    private Vec3 flight(int i,int k,double age,double born) {
        double u=unit(k),v=unit(k+1),w=unit(k+2),x,y,z=(w-.5)*age;
        switch(type) {
            case WHEEL -> {
                double a=born*8+Math.sin(born)+(i%4)*Math.PI/2,r=2+age*v;
                x=r*Math.cos(a)-age*(4+u*3)*Math.sin(a);
                y=6+r*Math.sin(a)+age*(4+u*3)*Math.cos(a)-4.9*age*age;
            }
            case ARCH -> {
                x=(i%2==0?-1:1)*(6-age*(7.6+.55*u));
                y=age*(7.46+.6*v-4.9*age);
            }
            default -> {
                double a=v*Math.TAU,spread=type==JET?1.1:3+Math.sin(3*born),speed=type==JET?5.5+1.8*u:9+3*u;
                x=age*spread*Math.cos(a)*w;
                z=age*spread*Math.sin(a)*w;
                y=age*(speed-4.9*age);
            }
        }
        return plane(x,y).add(-axis.z*z,0,axis.x*z);
    }

    /**
     * Niagara: aluminium lances hang side by side from a sagging wire and light one after another.
     * Near the wire their showers merge into one sheet. Lower down it parts into streaks that fall at a steady speed.
     */
    private void curtain(double t,double remaining) {
        final int lances=57;
        for(int n=0;n<lances;n++) {
            double x=(n-(lances-1)*.5)*.5,lit=t-(x+14)*.035;
            if(lit<0) continue;
            double strength=Math.min(1,lit*2.5)*Math.clamp((remaining-1.2*unit(n+900))*1.4,0,1)*(.7+.3*unit(n*31+(int)(t*24)));
            if(strength<=0) continue;
            double top=12-.85*(1-x*x/196)-.05*unit(n+700);
            Vec3 mouth=plane(x,top);
            spark(mouth,.3,WHITE,strength);
            spark(mouth,1.3,0xffdca0,.42*strength);
            for(int h=0;h<2;h++) {
                double side=x+(h-.5)*.25+.06*Math.sin(t*3.1+n*1.7+h*2),reach=Math.min(1,lit/1.5);
                double sway=gust(t,x);
                Vec3 a=plane(side,top),b=plane(side+.5*sway,top-3.1*reach),c=plane(side+1.9*sway,top-7.2*reach),d=plane(side+3.6*sway,top-11*reach);
                double pulse=.75+.25*Math.sin(t*9.3+n*2.39+h);
                ribbon(a,b,.62,0xfff0d2,.50*strength,0xffdda4,.27*strength*pulse);
                ribbon(b,c,.72,0xffdda4,.27*strength*pulse,0xffbd70,.10*strength);
                ribbon(c,d,.80,0xffbd70,.10*strength,0xffa050,.015*strength);
            }
            for(int i=0;i<92;i++) {
                int id=n*96+i;
                double period=2.35,phase=(t+period*unit(id))%period,born=t-phase;
                if(born<(x+14)*.035 || remaining+phase<.35) continue;
                int k=id*5+(int)Math.floor(born/period+.00001)*7919+6000;
                double burn=period*(.45+.55*Math.sqrt(unit(k)));
                if(phase>burn) continue;
                Vec3 p=fall(x,top,k,phase,t);
                double f=phase/burn,power=strength*(1-f*f*f);
                if(p.y<origin.y+.05) {
                    // Sparks scatter briefly on the ground instead of vanishing in the air.
                    if(i%4==0) spark(new Vec3(p.x,origin.y+.06,p.z),.16+.2*unit(k+6),GOLD,power*.5);
                    continue;
                }
                stroke(fall(x,top,k,Math.max(0,phase-.05-.07*unit(k+7)),t),p,.045+.035*unit(k+3),f<.35?0xfff2da:Star.blend(0xffe0a4,0xff9a45,f),power);
            }
            if(n%4==0) {
                spark(plane(x,.1),1.6,0xffb45e,.12*strength);
                spark(plane(x,8.6),3.3,0xffcf92,.055*strength);
            }
        }
    }
    private double gust(double t,double x) { return .16*Math.sin(t*.9+x*.22)+.1*Math.sin(t*1.9+x*.51+unit(3)*6); }
    private Vec3 fall(double x,double top,int k,double age,double t) {
        // Light sparks reach terminal speed within half a second.
        double settle=.45*(1-Math.exp(-age/.45)),speed=6.6+1.8*unit(k+1);
        double y=top-speed*(age-settle)-(1+1.6*unit(k+2))*settle;
        double out=(unit(k+4)-.5)*1.5*settle+gust(t-age*.5,x)*age*age*.75+(unit(k+5)-.5)*.35*age;
        double deep=(unit(k+6)-.5)*(1.1*settle+.25*age);
        return plane(x+out,y).add(-axis.z*deep,0,axis.x*deep);
    }

    private static void stream(Vec3 p,Vec3 dir,double t,boolean rainbow) {
        glow(p,.054,WHITE,.8);
        for(int i=0;i<128;i++) {
            double age=(t+i*.1573)%.56;
            double a=i*2.399963+Math.floor((t+i*.1573)/.56)*31.3;
            double speed=1.35+1.1*Math.sin(i*17.);
            int color=rainbow?RAIN[Math.floorMod((int)((t-age)*.7),5)]:i%5==1?WHITE:GOLD;
            if(t<age) continue;
            Vec3 velocity=dir.scale(1.5+speed).add(.86*Math.sin(a),.83*Math.cos(a),.75*Math.sin(a*13));
            Vec3 q=p.add(velocity.scale(age)).add(0,-2.92*age*age,0);
            double power=.74*(1-age/.56);
            glow(q,.011+.008*speed,color,power);
            if(age>.02) spark(q.subtract(velocity.scale(.009)).add(0,.052*age,0),.014,color,power*.66);
        }
    }
    private static void senko(Vec3 p,double t,int id) {
        int stage=Novelty.stage((int)(t*20));
        double heat=Math.min(1,t*.66)*Math.min(1,25-t);
        glow(p,.038+.017*heat,stage==3?0xffbf37:0xff6024,Math.min(.95,Math.max(0,25-t)*2));
        if(heat<=0) return;
        spark(p,.033,WHITE,heat);
        int count=switch(stage) { case 0 -> 1+(int)(t*.7);case 1 -> 21;case 2 -> 13;default -> Math.max(1,(int)(25-t)); };
        for(int i=0;i<count;i++) {
            double period=stage==3?1.1:.53;
            double age=(t+i*.27183)%period;
            if(age>period*.76 || t<age || t<1.1) continue;
            double a=i*2.39996+Math.floor((t+i*.27183)/period)*47+id;
            Vec3 v=new Vec3(Math.cos(a),Math.sin(a)-(stage==2?.92:.24),Math.sin(a*12)*.6)
                .scale(stage==1?.86:stage==2?.72:.39);
            double f=age/period;
            for(int k=0;k<7;k++) {
                double h=age-k*.008;
                if(h>0) spark(p.add(v.scale(h)).add(0,-h*h*.9,0),.012,GOLD,(1-f)*heat*(1-k*.12));
            }
            if(stage==1 && age>.105) {
                Vec3 fork=p.add(v.scale(.105));
                for(int k=-1;k<=1;k++) {
                    for(int n=0;n<5;n++) {
                        double h=age-.105-n*.009;
                        if(h>0) spark(fork.add(v.zRot(k*.7f).scale(h)).add(0,-h*h,0),.012,0xff9a32,(1-f)*heat*(1-.17*n));
                    }
                }
            }
        }
    }
}
