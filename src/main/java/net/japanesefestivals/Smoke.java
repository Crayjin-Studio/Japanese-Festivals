package net.japanesefestivals;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import static net.japanesefestivals.Sky.*;
import static net.japanesefestivals.Festivals.Shell.*;
import net.minecraft.core.particles.ParticleTypes;

/** Client-side smoke from a single break. Coordinates and light positions are in world space. */
final class Smoke {
    private static final ResourceLocation DENSITY = ResourceLocation.fromNamespaceAndPath(Festivals.ID,"textures/smoke.png");
    private static final List<Smoke> clouds = new ArrayList<>();
    private static final int LIMIT = 48;
    private static final double LIFETIME = 13;
    private final Vec3 center;
    private final long born;
    private final List<Puff> puffs = new ArrayList<>();
    private boolean low;
    private double reach;
    /** Share of its light that gets out from among the other clouds in the same part of the sky. */
    private double open=1;

    private record Puff(Vec3 offset, double size, double angle, double spin, double buoyancy) {}

    static void burst(Bloom shell) {
        if (clouds.size()>=LIMIT) clouds.removeFirst();
        clouds.add(new Smoke(shell));
    }

    private Smoke(Bloom shell) {
        center = shell.center;
        born = shell.start + shell.caliber.riseTicks;
        reach = 23*shell.caliber.scale;
        Random rng = new Random(shell.seed ^ 0x73cc107aL);
        // The residue from the casing stays near the break. Smaller streaks follow the stars.
        for (int i=0; i<34*Math.sqrt(shell.caliber.scale); i++) {
            Vec3 direction = Bloom.direction(rng.nextInt(64),64,rng.nextDouble()*Math.TAU);
            double radius = i<4 ? 5+rng.nextDouble()*7 : 11+rng.nextDouble()*19;
            double size = i<4 ? 6.6 : 5.4;
            for(int j=0;j<4;j++) {
                double spread = radius*shell.caliber.scale*(1-j*.084);
                Vec3 offset = direction.scale(spread).add(rng.nextGaussian(),rng.nextGaussian(),rng.nextGaussian());
                puffs.add(new Puff(offset,size*Math.pow(shell.caliber.scale,.77)*(.7+.6*rng.nextDouble()),rng.nextDouble()*6.28,
                        rng.nextGaussian()*.14, .29+rng.nextDouble()*.84));
            }
        }

    }

    /** Low smoke of a ground battery. It stays below the shells and takes the colour of the fire in it. */
    static void bank(Vec3 base,double power) {
        if(clouds.stream().filter(c->c.low).count()>=20 || clouds.size()>=LIMIT) return;
        // Every puff catches the light of the fire, so a pile of them in one place would turn into a white ball.
        if(clouds.stream().filter(c->c.low && c.center.distanceToSqr(base)<64).count()>=3) return;
        clouds.add(new Smoke(base,power));
    }
    private Smoke(Vec3 base,double power) {
        center=base;
        born=ticks;
        low=true;
        var rng=new Random(ticks*31+base.hashCode());
        for(int i=0;i<11;i++) puffs.add(new Puff(new Vec3(rng.nextGaussian()*power*.16,(.05+.5*rng.nextDouble())*power,rng.nextGaussian()*power*.13),
            power*(.17+.1*rng.nextDouble()),rng.nextDouble()*6.28,rng.nextGaussian()*.12,.3+.5*rng.nextDouble()));
    }

    /** Lift charge smoke rolls out of the tube and hangs around it. */
    static void muzzle(Vec3 base,double scale) {
        var rng=MC.level.random;
        for(int i=0;i<10+8*scale;i++) {
            double a=rng.nextDouble()*Math.TAU,s=rng.nextDouble()*.05*scale;
            MC.level.addAlwaysVisibleParticle(i%3==0?ParticleTypes.CAMPFIRE_COSY_SMOKE:ParticleTypes.LARGE_SMOKE,true,
                base.x+Math.cos(a)*.3,base.y+rng.nextDouble()*scale,base.z+Math.sin(a)*.3,
                Math.cos(a)*s,.02+rng.nextDouble()*.13*Math.sqrt(scale),Math.sin(a)*s);
        }
    }

    static void clear() { clouds.clear(); }
    static void tick() { clouds.removeIf(c -> ticks-c.born > LIFETIME*20); }
    static boolean empty() { return clouds.isEmpty(); }

    private record Light(Vec3 origin, double radius, double power, int rgb) {}

    /** "Solid" is the picture that has the depth of the level, or null if it cannot be read. */
    static void draw(double now, float partial, RenderTarget solid) {
        if (clouds.isEmpty()) return;
        long began=System.nanoTime();
        List<Light> lights = new ArrayList<>();
        for (var b : shells) {
            double age = (now-b.start-b.caliber.riseTicks)/20;
            if (age<0 || age>(b.kind==GOLDEN_WEEP?11:4)) continue;
            double flash = 2.6*Math.exp(-7*age);
            if (flash>.005) lights.add(new Light(b.center,0,flash,0xffd3a5));
            double power = .4*Math.exp((b.kind==GOLDEN_WEEP?-.22:-1.1)*age)*Math.min(1,age*12);
            if (b.kind==SENRIN) {
                // Sample a few local lights to limit the cost of simultaneous volleys.
                for (int i=0;i<b.florets.size();i+=4) {
                    var flower=b.florets.get(i);
                    double t=age-flower.delay();
                    if (t>=0 && t<1.45)
                        lights.add(new Light(flower.origin(),3,.92*Math.exp(-2.4*t),flower.color()));
                }
                continue;
            }
            // Two representative stars tint the smoke. They follow the colour change of the real ones.
            int count=b.stars.size();
            if(count==0) continue;
            for(int index:new int[]{0,count-1}) {
                var star=b.stars.get(index);
                double local=age/b.pace;
                double reach=b.stars.get(index).at(Vec3.ZERO,local).length();
                double part=index==0?power:power*.6;
                if(local<star.life) lights.add(new Light(b.center,reach,part,local<star.turn?star.color:star.tip));
                if(count==1) break;
            }
        }

        // Every station of a long row would cost too much, so a few of them light the whole bank.
        var firing=SparkShow.active.stream().filter(s->s.volley!=null && now>=s.start).toList();
        for(int i=0,step=Math.max(1,firing.size()/10);i<firing.size();i+=step) {
            var show=firing.get(i);
            var glare=show.volley.glare((now-show.start)/20);
            if(glare!=null && glare.getValue()>.01) lights.add(new Light(show.volley.middle(),0,glare.getValue(),glare.getKey()));
        }

        // A light too faint to change a single step of colour only costs time.
        lights.removeIf(l->l.power<.004);
        glare=lights.toArray(Light[]::new);

        // The density sprite has opaque alpha. Multiply the background by its transmission,
        // then add the scattered light. Both passes use the same depth test.
        double daylight = MC.level.getSkyDarken(partial);
        double time = (MC.level.getGameTime()+partial)/20.;
        double weather = 1 + .55*MC.level.getRainLevel(partial);
        // Night skies of shader packs glow far more than the vanilla one. Smoke that dims them as much would look like soot.
        double dim=ShaderPacks.active()?.3+.7*daylight:1;
        cover=0;
        lens=RenderSystem.getProjectionMatrix().m11();
        crowd(now);
        for (var cloud:clouds) cloud.collect((now-cloud.born)/20, time, weather, daylight, dim);
        cost=System.nanoTime()-began;
        // A few wisps are painted straight into the picture. Only when they cover it several times over is the way round worth it.
        if(solid==null || cover<3) { shade();glow(); }
        else Haze.draw(solid,Smoke::shade,Smoke::glow);
    }
    private static final Brush shades=new Brush(),glows=new Brush();
    /** How many times over the smoke covers the whole picture. */
    private static double cover,lens;
    private static Light[] glare={};
    /** Time spent on the puffs of the last frame, read by the development checks. */
    static long cost;
    private static void shade() {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0,DENSITY);
        RenderSystem.blendFunc(0,769); // ZERO, ONE_MINUS_SRC_COLOR
        shades.flush();
    }
    private static void glow() {
        RenderSystem.blendFunc(770,1); // SRC_ALPHA, ONE
        glows.flush();
    }

    private static double thickness(double t) {
        return t<=0 || t>=LIFETIME?0:.165*Math.min(1,t*2.3)*Math.pow(1-t/LIFETIME,1.25)/(1+.095*t);
    }
    /**
     * Smoke is not sorted, so the light of every puff is simply added. Within one cloud that looks right, but in a volley the clouds behind
     * each other would add up to a white ball. Real smoke hides what is behind it: the light grows no further once a pile is thick.
     */
    private static void crowd(double now) {
        var high=clouds.stream().filter(c->!c.low).toList();
        int n=high.size();
        var way=new Vec3[n];
        var wide=new double[n];
        var thick=new double[n];
        for(int i=0;i<n;i++) {
            var c=high.get(i);
            var to=c.center.subtract(eye);
            double far=Math.max(1,to.length());
            way[i]=to.scale(1/far);
            wide[i]=c.reach/Math.max(far,c.reach);
            thick[i]=9*thickness((now-c.born)/20);
        }
        for(int i=0;i<n;i++) {
            double own=Math.max(.05,thick[i]),all=own;
            for(int j=0;j<n;j++) if(i!=j && thick[j]>0) all+=thick[j]*Math.exp(-way[i].distanceToSqr(way[j])/(wide[i]*wide[i]+wide[j]*wide[j])*1.4);
            high.get(i).open=-Math.expm1(-all)/all/(-Math.expm1(-own)/own);
        }
    }

    private void collect(double t,double time,double weather,double day,double dim) {
        if (t<=0 || t>=LIFETIME) return;
        // Integrate the same slow gusts for every cloud, even when fired several seconds apart.
        double dx = (2.8*t+6*(Math.sin(time*.17)-Math.sin((time-t)*.17)))*weather;
        double dz = 9*(Math.cos((time-t)*.105)-Math.cos(time*.105))*weather;
        // Thrown out by the break, then carried apart for as long as it is seen
        double spread = 1-Math.exp(-1.65*t)+(low?0:.055*t);
        double opacity = thickness(t);
        // Transfer density from the small eddies to their neighbours as they grow into each other, first to every second and then to every fourth.
        double disperse = Math.clamp((t-1.6)/1.4,0,1),settle = Math.clamp((t-6)/2,0,1);
        int stride = t>8 ? 4 : t>3 ? 2 : 1;
        double ambient = .05+.51*day;
        for(int i=0;i<puffs.size();i+=stride) {
            double density=opacity*(i%2==0 ? 1+disperse : 1-disperse)*(i%4==0 ? 1+settle : 1-settle);
            if (density<.011) continue;
            Puff puff=puffs.get(i);
            double ox=puff.offset.x*spread,oy=puff.offset.y*spread,oz=puff.offset.z*spread;
            double shear = t*(.07*oy + .05*ox + .7*Math.sin(puff.angle));
            double x=center.x+ox+dx+shear+t*.23*Math.sin(puff.angle+t*.4),y=center.y+oy+puff.buoyancy*t+.9*spread,
                z=center.z+oz+dz+t*.12*Math.cos(puff.angle+t*.6);
            double radius=puff.size*(.31+.66*Math.min(1,spread)+(low?.09:.13)*t);
            if(!seen(x,y,z,radius*1.42)) continue;
            double red=ambient*.94,green=ambient*.96,blue=ambient;
            for (var light:glare) {
                double lx=x-light.origin.x,ly=y-light.origin.y,lz=z-light.origin.z;
                double d=Math.sqrt(lx*lx+ly*ly+lz*lz)-light.radius;
                double power=light.power/(1+d*d/155);
                red+=power*(light.rgb>>16&255)/255;
                green+=power*(light.rgb>>8&255)/255;
                blue+=power*(light.rgb&255)/255;
            }
            // Compress intense light equally across channels so the flash keeps its tint.
            double scale=25.5*open/(1+.88*Math.max(red,Math.max(green,blue)));
            double angle=puff.angle+puff.spin*t,cos=radius*Math.cos(angle),sin=radius*Math.sin(angle);
            x-=Brush.eyeX;y-=Brush.eyeY;z-=Brush.eyeZ;
            cover+=Math.min(1,.56*lens*lens*radius*radius/(x*x+y*y+z*z+1));
            shades.puff(x,y,z,cos,sin,Brush.lit(0xffffff,density*dim));
            // Keep vertex alpha above the cutout threshold, even on faint wisps.
            // These are small numbers: truncation alone would turn neutral smoke green.
            glows.puff(x,y,z,cos,sin,Math.min(255,(int)(density*2550))<<24 | (int)Math.round(blue*scale)<<16 | (int)Math.round(green*scale)<<8 | (int)Math.round(red*scale));
        }
    }

}
