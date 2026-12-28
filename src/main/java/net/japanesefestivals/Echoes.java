package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import static net.japanesefestivals.Sky.MC;

/** Local reflection patches. Share the terrain probes across a synchronized salvo. */
final class Echoes {
    record Face(Vec3 point,Vec3 normal,double back,double reflectivity) {}
    record Path(Vec3 point,double length,double gain,int order,boolean diffuse) {}
    private static final List<Face> faces=new ArrayList<>();
    private static long sampled=-1;
    private static final int[] HEIGHTS={4,39};

    static boolean blocked(Vec3 from,Vec3 to) {
        return MC.level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,MC.player)).getType()!=HitResult.Type.MISS;
    }

    private static boolean solid(ClientLevel level,BlockPos p) {
        return level.hasChunkAt(p) && level.getBlockState(p).isCollisionShapeFullBlock(level,p);
    }

    private static Face probe(Vec3 ear,Vec3 offset) {
        var level=MC.level;
        while(!level.hasChunkAt(BlockPos.containing(ear.add(offset)))) {
            if(offset.lengthSqr()<64) return null;
            offset=offset.scale(.75);
        }
        var hit=level.clip(new ClipContext(ear,ear.add(offset),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,MC.player));
        if(hit.getType()!=HitResult.Type.BLOCK) return null;
        BlockPos wall=hit.getBlockPos();
        if(!solid(level,wall)) return null;
        Direction normal=hit.getDirection();
        Vec3 outward=Vec3.atLowerCornerOf(normal.getNormal());
        Vec3 point=hit.getLocation().add(outward.scale(.04));
        double back=ear.distanceTo(point);
        if(back<2) return null;
        int neighbours=0;
        for(Direction side:Direction.values())
            if(side.getAxis()!=normal.getAxis() && solid(level,wall.relative(side))) neighbours++;
        if(neighbours<2) return null;
        var state=level.getBlockState(wall);
        boolean soft=state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.WOOL);
        return new Face(point,outward,back,neighbours/4.*(soft?.55:1));
    }

    private static void sample(Vec3 ear) {
        if(sampled==Sky.ticks) return;
        sampled=Sky.ticks;
        faces.clear();
        for(int i=0;i<18;i++) {
            double a=Math.TAU*i/18;
            for(int height:HEIGHTS) {
                Face face=probe(ear,new Vec3(128*Math.cos(a),height,128*Math.sin(a)));
                if(face!=null) faces.add(face);
            }
        }
    }

    static List<Path> paths(Vec3 ear,Vec3 source,boolean burst) {
        sample(ear);
        int sectors=burst?6:4;
        Face[] selected=new Face[sectors];
        Path[] first=new Path[sectors];
        boolean loaded=MC.level.hasChunkAt(BlockPos.containing(source));
        for(Face face:faces) {
            Vec3 ray=face.point.subtract(ear);
            double angle=Math.atan2(ray.z,ray.x);
            int i=Math.floorMod((int)Math.round(angle*sectors/Math.TAU),sectors);
            double incoming=source.distanceTo(face.point);
            double facing=source.subtract(face.point).dot(face.normal)/Math.max(1,incoming);
            if(facing<=0 || incoming<1) continue;
            double distance=incoming+face.back;
            double gain=(.18+.23*facing)*face.reflectivity/(1+distance/340+face.back/115);
            if(first[i]!=null && first[i].gain>=gain) continue;
            if(loaded && blocked(face.point,source)) continue;
            selected[i]=face;
            first[i]=new Path(face.point,distance,gain,1,face.back>52 || face.reflectivity<.6);
        }
        List<Path> paths=new ArrayList<>();
        for(var p:first) if(p!=null) paths.add(p);
        if(!burst) return paths;

        // Find a clear crossing between facing slopes. The last bounce determines direction.
        Path second=null,third=null;
        for(int i=0;i<sectors;i++) for(Face b:selected) {
            Face a=selected[i];
            if(a==null || b==null || a.normal.dot(b.normal)>-.5) continue;
            Vec3 across=b.point.subtract(a.point);
            double span=across.length();
            if(span<24 || across.dot(a.normal)<span*.55) continue;
            double gain=first[i].gain*.66*b.reflectivity/(1+span/280);
            double distance=first[i].length-a.back+span+b.back;
            if(distance-first[i].length<12 || (second!=null && gain<=second.gain) || blocked(a.point,b.point)) continue;
            second=new Path(b.point,distance,gain,2,true);
            third=new Path(a.point,first[i].length+2*span,gain*.56*a.reflectivity,3,true);
        }
        if(second!=null) {
            paths.add(second);
            paths.add(third);
        }
        return paths;
    }
}
