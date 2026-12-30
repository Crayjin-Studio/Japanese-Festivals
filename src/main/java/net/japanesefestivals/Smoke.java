package net.japanesefestivals;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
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

    private record Puff(Vec3 offset, double size, double angle, double spin, double buoyancy) {}

    static void burst(Bloom shell) {
        if (clouds.size()>=LIMIT) clouds.removeFirst();
        clouds.add(new Smoke(shell));
    }

    private Smoke(Bloom shell) {
        center = shell.center;
        born = shell.start + shell.caliber.riseTicks;
        Random rng = new Random(shell.seed ^ 0x73cc107aL);
        // The residue from the casing stays near the break. Smaller streaks follow the stars.
        for (int i=0; i<42*Math.sqrt(shell.caliber.scale); i++) {
            Vec3 direction = Bloom.direction(rng.nextInt(64),64,rng.nextDouble()*Math.TAU);
            double radius = i<7 ? 2+rng.nextDouble()*6 : 9+rng.nextDouble()*12;
            double size = i<7 ? 6.3 : 4.6;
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

    static void draw(double now, float partial) {
        if (clouds.isEmpty()) return;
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

        // The density sprite has opaque alpha. Multiply the background by its transmission,
        // then add the scattered light. Both passes use the same depth test.
        RenderSystem.setShaderTexture(0,DENSITY);
        double daylight = MC.level.getSkyDarken(partial);
        double time = (MC.level.getGameTime()+partial)/20.;
        double weather = 1 + .55*MC.level.getRainLevel(partial);
        List<Billow> visible = new ArrayList<>();
        for (var cloud:clouds)
            cloud.collect(visible, lights, (now-cloud.born)/20, time, weather, daylight);
        if (visible.isEmpty()) return;
        // Night skies of shader packs glow far more than the vanilla one. Smoke that dims them as much would look like soot.
        double dim=ShaderPacks.active()?.3+.7*daylight:1;
        for (boolean shade : new boolean[]{true,false}) {
            if (shade) RenderSystem.blendFunc(0,769); // ZERO, ONE_MINUS_SRC_COLOR
            else RenderSystem.blendFunc(770,1); // SRC_ALPHA, ONE
            begin();
            for (var b : visible) {
                if (shade) quad(b.p,b.q,b.w,0xffffff,b.opacity*dim,0,1);
                else {
                    // Keep vertex alpha above the cutout threshold, even on faint wisps.
                    int alpha = Math.min(255,(int)(b.opacity*2550));
                    texturedQuad(b.p,b.q,b.w,alpha<<24 | b.rgb,0,1);
                }
            }
            flush();
        }
    }

    private record Billow(Vec3 p,Vec3 q,Vec3 w,double opacity,int rgb) {}

    private void collect(List<Billow> visible, List<Light> lights,double t,double time,double weather,double day) {
        if (t<=0 || t>=LIFETIME) return;
        // Integrate the same slow gusts for every cloud, even when fired several seconds apart.
        double dx = (2.8*t+6*(Math.sin(time*.17)-Math.sin((time-t)*.17)))*weather;
        double dz = 9*(Math.cos((time-t)*.105)-Math.cos(time*.105))*weather;
        double spread = 1-Math.exp(-1.65*t);
        double opacity = .165 * Math.min(1,t*2.3) * Math.pow(1-t/LIFETIME,1.25) / (1+.095*t);
        // Transfer density from the small eddies to their neighbours as they disperse.
        double disperse = Math.clamp((t-5)/2,0,1);
        int stride = t>7 ? 2 : 1;
        for(int i=0;i<puffs.size();i+=stride) {
            double density=opacity*(i%2==0 ? 1+disperse : 1-disperse);
            if (density<.011) continue;
            Puff puff=puffs.get(i);
            Vec3 offset=puff.offset.scale(spread);
            double shear = t*(.07*offset.y + .05*offset.x + .7*Math.sin(puff.angle));
            Vec3 pos=center.add(offset).add(dx+shear+t*.23*Math.sin(puff.angle+t*.4),
                puff.buoyancy*t+.9*spread, dz+t*.12*Math.cos(puff.angle+t*.6));
            double radius=puff.size*(.31+.66*spread+.09*t);
            double angle=puff.angle+puff.spin*t;
            var u=right.scale(radius*Math.cos(angle)).add(up.scale(radius*Math.sin(angle)));
            var v=up.scale(radius*Math.cos(angle)).subtract(right.scale(radius*Math.sin(angle)));
            double ambient = .05+.51*day;
            double red=ambient*.94,green=ambient*.96,blue=ambient;
            for (var light:lights) {
                double d=Math.abs(pos.distanceTo(light.origin)-light.radius);
                double power=light.power/(1+d*d/155);
                red+=power*(light.rgb>>16&255)/255;
                green+=power*(light.rgb>>8&255)/255;
                blue+=power*(light.rgb&255)/255;
            }
            // Compress intense light equally across channels so the flash keeps its tint.
            double scale=25.5/(1+.88*Math.max(red,Math.max(green,blue)));
            // These are small numbers: truncation alone would turn neutral smoke green.
            int rgb=(int)Math.round(red*scale)<<16 | (int)Math.round(green*scale)<<8 | (int)Math.round(blue*scale);
            visible.add(new Billow(pos.subtract(u),pos.add(u),v,density,rgb));
        }
    }

}
