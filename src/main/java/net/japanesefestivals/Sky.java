package net.japanesefestivals;

import java.util.*;
import net.japanesefestivals.Festivals.Shell;
import static net.japanesefestivals.Festivals.Shell.*;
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
            SparkShow.clear();
            Reports.clear();
            world=MC.level;
            Festivals.receive=shot -> {
                if(MC.level==null) return;
                if(shot.kind()<0) SparkShow.start(shot);
                else if(Caliber.valid(shot.kind())) {
                    if (shells.size()>=48) shells.removeFirst();
                    shells.add(new Bloom(shot));
                }
            };
        }
        if (MC.level==null || MC.isPaused()) return;
        ticks++;
        Smoke.tick();
        SparkShow.tick();
        shells.removeIf(b -> b.tick());
        Reports.mix();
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

    // A spinning bee advances while its thrust turns in a plane perpendicular to its flight.
    record Spin(Vec3 u, Vec3 w, double phase, double rate) {
        Vec3 offset(double t) {
            double a=phase+rate*t+1.35*Math.sin(4*t+phase);
            double r=(1-Math.exp(-4*t))*(1.65+.63*Math.cos(5*t+phase));
            return u.scale(Math.cos(a)*r).add(w.scale(Math.sin(a)*r));
        }
    }

    static int tint(int from,int to,double t) {
        if (from==to || t<.93) return from;
        if (t>1.19) return to;
        return net.minecraft.util.FastColor.ARGB32.lerp((float)((t-.93)/.26),from,to);
    }

    record Star(Vec3 v,double life,int color,double size,double drag,double ignition,
                double drift,double persistence,int salt,int endColor,Spin spin) {
        Vec3 at(Vec3 center,double t) {
            double travel=-Math.expm1(-drag*t)/drag;
            double fall=t-travel;
            Vec3 origin=spin==null?center:center.add(spin.offset(t));
            return origin.add(v.scale(travel)).add((1.25+drift)*fall,2.6*travel-6.9*fall/drag,drift*.72*fall);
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
                int color=tint(this.color,endColor,t);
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
                if(spin!=null) {
                    Vec3 tangent=spin.offset(release+.01).subtract(spin.offset(release));
                    pos=pos.add(tangent.scale(coast*27));
                }
                int grain=tint(color,endColor,release);
                spark(pos,radius,f<.35 || spin!=null ? grain:0xffad62,energy*.65);
            }
        }
    }

    static class Bloom {
        final long start;
        final Caliber caliber;
        final Vec3 base,center;
        final Shell kind;
        final int hue, outerCount;
        final List<Floret> florets=new ArrayList<>();
        record Floret(Vec3 origin,double delay,int color,List<Star> petals) {
            void draw(double t) {
                double local=t-delay;
                if (local<0 || local>1.9) return;
                if (local<.28) spark(origin,5,color,Math.exp(-13*local));
                for (Star star:petals) star.draw(origin,local);
            }
        }
        final long seed;
        final List<Star> stars=new ArrayList<>();
        Bloom(Festivals.Shot shot) {
            base=Vec3.atBottomCenterOf(shot.pos().above());
            start=ticks+shot.delay();
            caliber=Caliber.of(shot.kind());
            reports=new Reports(caliber.scale);
            kind=Shell.values()[shot.kind()%32];
            seed=shot.seed();
            Random rng=new Random(shot.seed());
            center=base.add(shot.dx()+rng.nextDouble()*2-1,caliber.height,shot.dz()+rng.nextDouble()*2-1);
            hue=switch(kind) {
                case PEONY -> 0xff4251;
                case WILLOW, PALM -> GOLD;
                case NISHIKI -> 0xff9d49;
                case SATURN -> 0x56cdff;
                case CHANGING -> 0xff3861;
                case HEART,BUTTERFLY -> 0xff4184;
                case DRAGON -> 0x69ffd7;
                case GIANT_SPARKLER,CAT,SUNFLOWER,SMILE,DOUBLE_CORE,TRIPLE_CORE,QUAD_CORE,RISING_FLOWERS -> GOLD;
                case SILVER_FALLS -> 0xc9e4ff;
                default -> WHITE;
            };
            switch(kind) {
                case SENRIN -> flowers(rng);
                case PALM -> palm(rng);
                case BEES -> bees(rng);
                case SATURN -> saturn(rng);
                case HEART -> heart(rng);
                case CHANGING -> {
                    sphere(rng,256,35,hue,0x54ffad,2.62,.45);
                    sphere(rng,98,17,0x54ffad,hue,2.48,.21);
                }
                default -> new Patterns(this,rng).build();
                case SHIRAGIKU,PEONY,WILLOW,NISHIKI -> {
                    boolean longBurn=kind==WILLOW || kind==NISHIKI;
                    double tail=switch(kind) {
                        case SHIRAGIKU -> .6;
                        case WILLOW -> 1.62;
                        case NISHIKI -> .98;
                        default -> 0;
                    };
                    sphere(rng,kind==WILLOW?275:234,kind==WILLOW?28:34,hue,hue,longBurn?3.85:2.5,tail);
                    if(kind==PEONY || kind==NISHIKI) {
                        int core=kind==PEONY?0x50ff94:0x967aff;
                        sphere(rng,88,16,core,core,2.3,0);
                    }
                }
            }
            outerCount=stars.size();
            sphere(rng,48,9,WHITE,WHITE,.38,0);
            if(caliber.scale!=1) {
                stars.replaceAll(this::scaled);
                florets.replaceAll(f->{
                    var petals=new ArrayList<>(f.petals);
                    petals.replaceAll(this::scaled);
                    var origin=f.delay<0?f.origin:center.lerp(f.origin,caliber.scale);
                    return new Floret(origin,f.delay,f.color,petals);
                });
            }
        }
        private Star scaled(Star s) {
            return new Star(s.v.scale(caliber.scale),s.life,s.color,s.size*Math.sqrt(caliber.scale),
                s.drag,s.ignition,s.drift,s.persistence,s.salt,s.endColor,s.spin);
        }

        static Vec3 direction(int i,int count,double a) {
            double y=1-(2*i+1.)/count, r=Math.sqrt(1-y*y);
            return new Vec3(Math.cos(a)*r,y,Math.sin(a)*r);
        }

        void sphere(Random rng,int count,double speed,int color,int endColor,double life,double trail) {
            double rotation=rng.nextDouble()*6.28;
            for(int i=0;i<count;i++) {
                double a=i*2.399963+rotation+rng.nextGaussian()*.043;
                var v=direction(i,count,a).scale(speed*(1+rng.nextGaussian()*.064));
                double tail=trail;
                if (kind==NISHIKI && rng.nextDouble()<.22) tail=0;
                double duration=life*(.76+rng.nextDouble()*.39);
                stars.add(new Star(v,duration,color,.68+rng.nextDouble()*.65,
                    1.33+rng.nextDouble()*.24,rng.nextDouble()*.105,
                    rng.nextGaussian()*.68,tail*(.56+.58*rng.nextDouble()),rng.nextInt(),endColor,null));
            }
        }

        // Dark carriers continue outwards after the first flash. Their small flowers
        // inherit a little of the carrier velocity and open within a few ticks.
        void flowers(Random rng) {
            int[] palette={0xff3656,0x5eff98,0x65baff,0xffba49,0xf478ff};
            double rotation=rng.nextDouble()*Math.TAU;
            for(int i=0;i<23;i++) {
                Vec3 v=direction(i,23,rotation+i*2.399963+rng.nextGaussian()*.1).scale(26+12*rng.nextDouble());
                double delay=.82+.19*rng.nextDouble();
                Star carrier=new Star(v,.35,GOLD,.73,1.24,0,.35,.21,rng.nextInt(),GOLD,null);
                stars.add(carrier);
                int c=palette[i%palette.length];
                List<Star> petals=new ArrayList<>();
                double speed=6.3+3.2*rng.nextDouble();
                double angle=rng.nextDouble()*Math.TAU;
                for(int j=0;j<31;j++) {
                    Vec3 out=direction(j,31,angle+j*2.399963).scale(speed*(1+.06*rng.nextGaussian()));
                    petals.add(new Star(out.add(v.scale(.14)).add(0,-4,0),1.12+.36*rng.nextDouble(),
                        c,.64+.4*rng.nextDouble(),1.63,.025,.2,.14,rng.nextInt(),c,null));
                }
                florets.add(new Floret(carrier.at(center,delay),delay,c,petals));
            }
        }

        // A few heavy stars with broad, granular fronds, not a full spherical shell.
        void palm(Random rng) {
            double rotation=rng.nextDouble()*Math.TAU;
            for(int i=0;i<13;i++) {
                double a=rotation+i*2.399963;
                Vec3 axis=new Vec3(Math.cos(a),.98-i*.116,Math.sin(a)).normalize().scale(28+6*rng.nextDouble());
                for(int n=0;n<7;n++) {
                    Vec3 v=axis.add(rng.nextGaussian()*.94,rng.nextGaussian()*.94,rng.nextGaussian()*.94);
                    stars.add(new Star(v,3.05+rng.nextDouble()*.62,GOLD,n==0?2.2:1.05,
                        1.04+rng.nextDouble()*.1,.04,.25,1.72+rng.nextDouble()*.52,rng.nextInt(),GOLD,null));
                }
            }
        }

        void bees(Random rng) {
            for(int i=0;i<52;i++) {
                Vec3 dir=direction(i,52,rng.nextDouble()*Math.TAU);
                Vec3 u=dir.cross(new Vec3(0,1,0)).normalize();
                Spin spin=new Spin(u,dir.cross(u),rng.nextDouble()*Math.TAU,(rng.nextBoolean()?1:-1)*(8+rng.nextDouble()*9));
                stars.add(new Star(dir.scale(12+15*rng.nextDouble()),1.8+rng.nextDouble()*1.28,
                    WHITE,1.1+rng.nextDouble()*.6,.86,.07+rng.nextDouble()*.31,rng.nextGaussian()*1.7,
                    .38+rng.nextDouble()*.24,rng.nextInt(),0xcbeaff,spin));
            }
        }

        void saturn(Random rng) {
            // The tilted ring stays in world space, including from the side.
            double tilt=.35+rng.nextDouble()*.22;
            for(int i=0;i<126;i++) {
                double a=Math.TAU*i/126;
                Vec3 axis=new Vec3(Math.cos(a)*Math.cos(tilt),Math.cos(a)*Math.sin(tilt),Math.sin(a));
                Vec3 v=axis.scale(35+.78*rng.nextGaussian()).add(0,.48*rng.nextGaussian(),0);
                stars.add(new Star(v,2.22+.24*rng.nextDouble(),GOLD,1.23,1.38,.035,.23,0,rng.nextInt(),GOLD,null));
            }
            sphere(rng,154,13,hue,hue,2.34,0);
        }

        void heart(Random rng) {
            // Equal flight drag preserves the notch and the pointed lower tip.
            for(int i=0;i<106;i++) {
                double a=Math.TAU*(i+.12*rng.nextDouble())/106;
                double x=16*Math.pow(Math.sin(a),3);
                double y=13*Math.cos(a)-5*Math.cos(2*a)-2*Math.cos(3*a)-Math.cos(4*a)+2;
                Vec3 v=new Vec3(2.06*x+.38*rng.nextGaussian(),2.18*y+.36*rng.nextGaussian(),rng.nextGaussian()*.86);
                stars.add(new Star(v,2.23+rng.nextDouble()*.24,hue,1.22+rng.nextDouble()*.37,
                    1.38,.08,.23,0,rng.nextInt(),hue,null));
            }
        }
        final Reports reports;
        boolean tick() {
            int age=(int)(ticks-start)-1;
            if (age==0) reports.emit(Festivals.Cue.LAUNCH,base);
            if (age==caliber.riseTicks) {
                reports.emit(Festivals.Cue.BURST,center);
                Smoke.burst(this);
            }
            if ((age==caliber.riseTicks+12 && (kind==WILLOW || kind==NISHIKI)) || (age==caliber.riseTicks+17 && kind==SENRIN)) reports.emit(Festivals.Cue.CRACKLE,center);
            if(kind==THUNDER && age>=caliber.riseTicks) {
                for(var f:florets) if(age-caliber.riseTicks==Math.round(f.delay*20))
                    reports.emit(Festivals.Cue.CRACKLE,f.origin);
            }
            if(kind==RISING_FLOWERS && age<caliber.riseTicks)
                for(var f:florets) if(age-caliber.riseTicks==Math.round(f.delay*20)) reports.emit(Festivals.Cue.CRACKLE,f.origin);
            return age>caliber.riseTicks+143;
        }
        Vec3 rise(double t) {
            double r=kind==DRAGON?Math.sin(Math.PI*t)*3.8:0;
            return base.lerp(center,t*(1.58-.58*t)).add(Math.sin(t*14)*.09+r*Math.cos(32*t),0,r*Math.sin(32*t));
        }
        void render(double age) {
            double flight=caliber.riseTicks/20.;
            if(age<0 || age>flight+7) return;
            double t=age-flight;
            if(age<.16) spark(base,3,GOLD,1-age/.16);
            for(int i=0;i<92;i++) {
                double a=age-i*.012;
                if(a<0 || a>flight) continue;
                double f=1-i/92.;
                spark(rise(a/flight).add(.09*Math.sin(41*a),-.009*i,.06*Math.cos(61*a)),.42*f+.12,GOLD,.56*f*f);
            }
            for(var flower:florets) flower.draw(t);
            if(t<0) { spark(rise(age/flight),.92,WHITE,1);return; }
            if(t<.5) spark(center,caliber.scale*(14+t*22),WHITE,Math.exp(-10*t));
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
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER || (shells.isEmpty() && Smoke.empty() && SparkShow.empty())) return;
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
            SparkShow.draw(partial);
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
