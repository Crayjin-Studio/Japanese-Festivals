package net.japanesefestivals;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import static java.lang.Math.*;

/**
 * The own arms at work, for players without First-person Model. They look like those of Japanese Cuisine:
 * an arm never gets longer, it bends at the elbow, and the shoulder stays outside the picture.
 */
final class OwnArms {
    private OwnArms() {}
    /** A pixel of the skin in blocks. The forearm is twelve of them long, the upper arm comes from below the picture. */
    private static final double PIXEL=.041,LIMB=12*PIXEL,FIST=2*PIXEL,SHORT=4*PIXEL;

    private static Vec3 vec(Vector3f v) { return new Vec3(v.x,v.y,v.z); }
    /** @param hand where the hand works, seen from the camera; side 1 is the right arm and -1 the left; reach 0 is out of sight and 1 at the work */
    static void draw(AbstractClientPlayer p,Vec3 hand,int side,double reach,Camera camera,MultiBufferSource source,int light) {
        if(reach<=0) return;
        Vec3 look=vec(camera.getLookVector()),up=vec(camera.getUpVector()),right=vec(camera.getLeftVector()).scale(-1);
        // The wider the picture, the further out the shoulders have to be.
        double wide=max(1,tan(toRadians(Minecraft.getInstance().options.fov().get()/2.))/tan(toRadians(35)));
        var shoulder=right.scale(.4*side*wide).add(up.scale(-.44*wide)).add(look.scale(-.1));
        var rest=shoulder.add(look.scale(.3)).add(up.scale(-.35));
        // The fist stays a little short of the work, so that it does not cover it.
        var grip=rest.lerp(hand.add(shoulder.subtract(hand).normalize().scale(SHORT)),reach);
        var line=grip.subtract(shoulder);
        double far=max(line.length(),.12);
        line=line.normalize();
        // Two sides of the triangle are given, and the elbow points down and out. Nobody sees where the upper arm begins.
        double fore=LIMB-FIST,upper=max(LIMB,far-fore*.9),x=(far*far+upper*upper-fore*fore)/(2*far),h=sqrt(max(0,upper*upper-x*x));
        var pole=right.scale(.75*side).add(up.scale(-.65));
        pole=pole.subtract(line.scale(pole.dot(line))).normalize();
        var elbow=shoulder.add(line.scale(x)).add(pole.scale(h));
        var end=grip.add(grip.subtract(elbow).normalize().scale(FIST));
        var skin=p.getSkin();
        int w=skin.model()==PlayerSkin.Model.SLIM?3:4;
        boolean sleeve=p.isModelPartShown(side>0?PlayerModelPart.RIGHT_SLEEVE:PlayerModelPart.LEFT_SLEEVE);
        var out=source.getBuffer(RenderType.entityTranslucent(skin.texture()));
        for(int layer=0;layer<(sleeve?2:1);layer++) {
            int u=side>0?40:layer==0?32:48,v=side>0?layer==0?16:32:48;
            double fat=layer*.25*PIXEL;
            // The skin has one arm: the forearm shows all of it, the upper arm goes on with what it has at the shoulder.
            limb(out,shoulder,elbow,up,u,v,w,4,fat,light);
            limb(out,elbow,end,up,u,v,w,12,fat,light);
        }
    }
    private static void limb(VertexConsumer out,Vec3 from,Vec3 to,Vec3 up,int u,int v,int w,int rows,double fat,int light) {
        var y=to.subtract(from).normalize();
        var x=y.cross(up);
        x=x.lengthSqr()<1e-4?new Vec3(1,0,0):x.normalize();
        var z=x.cross(y);
        var a=x.scale(w*PIXEL/2+fat);var b=z.scale(2*PIXEL+fat);
        from=from.subtract(y.scale(fat));to=to.add(y.scale(fat));
        // Outer side, upper side, inner side, lower side, as they follow each other on the skin
        Vec3[] ring={from.add(a).subtract(b),from.add(a).add(b),from.subtract(a).add(b),from.subtract(a).subtract(b)},normal={x,z,x.scale(-1),z.scale(-1)};
        int[] at={u,u+4,u+4+w,u+8+w,u+8+2*w};
        var along=to.subtract(from);
        // The upper arm repeats a few rows, so that a pixel stays a pixel.
        int parts=rows==12?1:max(1,(int)rint(along.length()/(rows*PIXEL)));
        var step=along.scale(1./parts);
        for(int i=0;i<4;i++) for(int k=0;k<parts;k++) {
            var p=ring[i].add(step.scale(k));var q=ring[(i+1)%4].add(step.scale(k));
            int top=v+4+(k%2==0?0:rows),low=v+4+(k%2==0?rows:0);
            vertex(out,p,normal[i],at[i],top,light);vertex(out,p.add(step),normal[i],at[i],low,light);
            vertex(out,q.add(step),normal[i],at[i+1],low,light);vertex(out,q,normal[i],at[i+1],top,light);
        }
        // The fist
        for(int i=0;i<4;i++) vertex(out,ring[i].add(along),y,u+4+w+(i<2?w:0),v+(i==0 || i==3?0:4),light);
    }
    private static void vertex(VertexConsumer out,Vec3 at,Vec3 normal,int u,int v,int light) {
        out.addVertex((float)at.x,(float)at.y,(float)at.z).setColor(-1).setUv(u/64f,v/64f).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light).setNormal((float)normal.x,(float)normal.y,(float)normal.z);
    }
}
