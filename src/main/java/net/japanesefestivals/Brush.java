package net.japanesefestivals;

import com.mojang.blaze3d.vertex.*;
import java.nio.ByteOrder;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

/**
 * Collects the glowing quads of one frame. Shows are made of tens of thousands of points, so nothing here creates objects,
 * and every thread that paints has a brush of its own. The view is set once for all of them before a frame begins.
 */
final class Brush {
    static { if(ByteOrder.nativeOrder()!=ByteOrder.LITTLE_ENDIAN) throw new IllegalStateException("Unsupported byte order"); }
    static double eyeX,eyeY,eyeZ,rx,ry,rz,ux,uy,uz;
    static void view(Vec3 eye,Vec3 right,Vec3 up) {
        eyeX=eye.x;eyeY=eye.y;eyeZ=eye.z;rx=right.x;ry=right.y;rz=right.z;ux=up.x;uy=up.y;uz=up.z;
    }
    /** Position, texture and colour, 24 bytes for each corner. */
    private static final VertexFormat FORMAT=DefaultVertexFormat.POSITION_TEX_COLOR;
    private static final int QUAD=4*24;

    private final ByteBufferBuilder bytes=new ByteBufferBuilder(1<<18);
    private int corners;
    /** Quads since the game began, read by the development checks. */
    static long drawn;

    // Room for the path of the star that is being drawn. See Star.
    double x,y,z;

    /** Draws everything collected so far. Only on the render thread. */
    void flush() {
        if(corners==0) return;
        int n=corners;
        corners=0;
        drawn+=n/4;
        var made=bytes.build();
        if(made==null) return;
        int indices=VertexFormat.Mode.QUADS.indexCount(n);
        BufferUploader.drawWithShader(new MeshData(made,new MeshData.DrawState(FORMAT,n,indices,VertexFormat.Mode.QUADS,VertexFormat.IndexType.least(n))));
    }

    /**
     * Dims something thinner than a pixel. Up to about 400 blocks every point stays visible. A flower farther away covers so few pixels
     * that its light would add up to a white blot, so it fades with the distance.
     */
    static double thin(double size,double limit,double floor) {
        double far=Math.min(1,.7/limit);
        return Math.max(floor*far*far,size/limit)*far;
    }
    /** Colour times strength, in the byte order of the graphics card. */
    static int lit(int rgb,double a) {
        a=a<0?0:a>1?1:a;
        return 0xff000000 | (int)((rgb&255)*a)<<16 | (int)((rgb>>8&255)*a)<<8 | (int)((rgb>>16&255)*a);
    }
    private static void put(long at,double x,double y,double z,float u,float v,int c) {
        MemoryUtil.memPutFloat(at,(float)x);MemoryUtil.memPutFloat(at+4,(float)y);MemoryUtil.memPutFloat(at+8,(float)z);
        MemoryUtil.memPutFloat(at+12,u);MemoryUtil.memPutFloat(at+16,v);
        MemoryUtil.memPutInt(at+20,c);
    }
    /** A square that faces the eye. The position is relative to the eye. */
    private void dot(double dx,double dy,double dz,double radius,int c) {
        double ax=rx*radius,ay=ry*radius,az=rz*radius,bx=ux*radius,by=uy*radius,bz=uz*radius;
        long at=bytes.reserve(QUAD);
        corners+=4;
        put(at,dx-ax-bx,dy-ay-by,dz-az-bz,0,0,c);
        put(at+24,dx+ax-bx,dy+ay-by,dz+az-bz,1,0,c);
        put(at+48,dx+ax+bx,dy+ay+by,dz+az+bz,1,1,c);
        put(at+72,dx-ax+bx,dy-ay+by,dz-az+bz,0,1,c);
    }
    /** The same, turned by an angle, in a colour that is ready for the graphics card. */
    void puff(double dx,double dy,double dz,double cos,double sin,int c) {
        double ax=rx*cos+ux*sin,ay=ry*cos+uy*sin,az=rz*cos+uz*sin,bx=ux*cos-rx*sin,by=uy*cos-ry*sin,bz=uz*cos-rz*sin;
        long at=bytes.reserve(QUAD);
        corners+=4;
        put(at,dx-ax-bx,dy-ay-by,dz-az-bz,0,0,c);
        put(at+24,dx+ax-bx,dy+ay-by,dz+az-bz,1,0,c);
        put(at+48,dx+ax+bx,dy+ay+by,dz+az+bz,1,1,c);
        put(at+72,dx-ax+bx,dy-ay+by,dz-az+bz,0,1,c);
    }
    /** A point of light. Below about a pixel it keeps its size and dims, as a lens would show it. */
    void mote(double px,double py,double pz,double radius,int color,double alpha) { mote(px,py,pz,radius,color,alpha,1); }
    /** One point for "many" of them. */
    void mote(double px,double py,double pz,double radius,int color,double alpha,double many) {
        if(alpha<.01) return;
        double dx=px-eyeX,dy=py-eyeY,dz=pz-eyeZ,limit=Math.sqrt(dx*dx+dy*dy+dz*dz)*.0019;
        if(radius<limit) {
            alpha*=thin(radius,limit,.25);
            alpha*=many;
            if(alpha<.01) return;
            radius=limit;
        } else if(many>1) { radius*=Math.sqrt(many); }
        dot(dx,dy,dz,radius,lit(color,alpha));
    }
    void spark(Vec3 p,double radius,int color,double alpha) {
        if(alpha<.01) return;
        double dx=p.x-eyeX,dy=p.y-eyeY,dz=p.z-eyeZ,limit=Math.sqrt(dx*dx+dy*dy+dz*dz)*.0019;
        if(radius<limit) {
            alpha*=thin(radius,limit,.25);
            radius=limit;
        }
        dot(dx,dy,dz,radius,lit(color,alpha));
    }
    /** A spark smeared along its own motion. */
    void stroke(Vec3 from,Vec3 to,double radius,int color,double alpha) { stroke(from.x,from.y,from.z,to.x,to.y,to.z,radius,color,alpha); }
    void stroke(double fx,double fy,double fz,double tx,double ty,double tz,double radius,int color,double alpha) {
        if(alpha<.01) return;
        fx-=eyeX;fy-=eyeY;fz-=eyeZ;tx-=eyeX;ty-=eyeY;tz-=eyeZ;
        double away=Math.sqrt(tx*tx+ty*ty+tz*tz),k=1/Math.max(1e-4,away),sx=tx*k,sy=ty*k,sz=tz*k;
        double mx=tx-fx,my=ty-fy,mz=tz-fz,dot=mx*sx+my*sy+mz*sz;
        mx-=sx*dot;my-=sy*dot;mz-=sz*dot;
        double length=Math.sqrt(mx*mx+my*my+mz*mz),limit=away*.0019;
        if(length<radius*.35) {
            if(radius<limit) { alpha*=thin(radius,limit,.25);radius=limit; }
            dot(tx,ty,tz,radius,lit(color,alpha));
            return;
        }
        radius=Math.max(radius,limit);
        k=radius/length;
        mx*=k;my*=k;mz*=k;
        double wx=my*sz-mz*sy,wy=mz*sx-mx*sz,wz=mx*sy-my*sx;
        fx-=mx;fy-=my;fz-=mz;tx+=mx;ty+=my;tz+=mz;
        int c=lit(color,alpha);
        long at=bytes.reserve(QUAD);
        corners+=4;
        put(at,fx-wx,fy-wy,fz-wz,0,0,c);put(at+24,tx-wx,ty-wy,tz-wz,1,0,c);
        put(at+48,tx+wx,ty+wy,tz+wz,1,1,c);put(at+72,fx+wx,fy+wy,fz+wz,0,1,c);
    }
    /** Part of a continuous trail, with its own colour at each end. */
    void ribbon(Vec3 p,Vec3 q,double width,int c0,double a0,int c1,double a1) { ribbon(p.x,p.y,p.z,q.x,q.y,q.z,width,c0,a0,c1,a1); }
    void ribbon(double px,double py,double pz,double qx,double qy,double qz,double width,int c0,double a0,int c1,double a1) {
        if(a0<.01 && a1<.01) return;
        px-=eyeX;py-=eyeY;pz-=eyeZ;qx-=eyeX;qy-=eyeY;qz-=eyeZ;
        double mx=qx-px,my=qy-py,mz=qz-pz,wx=my*pz-mz*py,wy=mz*px-mx*pz,wz=mx*py-my*px,length=Math.sqrt(wx*wx+wy*wy+wz*wz);
        if(length<1e-7) return;
        double limit=Math.sqrt(px*px+py*py+pz*pz)*.0016;
        if(width<limit) {
            double dim=thin(width,limit,.3);
            a0*=dim;a1*=dim;width=limit;
        }
        double k=width/length;
        wx*=k;wy*=k;wz*=k;
        int start=lit(c0,a0),stop=lit(c1,a1);
        long at=bytes.reserve(QUAD);
        corners+=4;
        put(at,px-wx,py-wy,pz-wz,.5f,0,start);put(at+24,qx-wx,qy-wy,qz-wz,.5f,0,stop);
        put(at+48,qx+wx,qy+wy,qz+wz,.5f,1,stop);put(at+72,px+wx,py+wy,pz+wz,.5f,1,start);
    }
}
