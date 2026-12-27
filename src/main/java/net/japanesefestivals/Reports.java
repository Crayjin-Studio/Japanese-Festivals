package net.japanesefestivals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Direct wave and first-order reflections in the listener's loaded surroundings. */
final class Reports {
    private static final int LAUNCH=0, BURST=1, CRACKLE=2, FAR=3, SLOPE=4, WALL=5;
    private record Arrival(int tick, Vec3 point, int sample, float gain) {}
    private final List<Arrival> pending = new ArrayList<>();

    private final float pitch,echo;
    Reports(double scale) {
        pitch=(float)Math.pow(scale,-.24);
        echo=(float)Math.pow(scale,.35);
    }

    static int travel(double length) {
        return (int)Math.round(length * 20 / 343);
    }

    void emit(int sample, Vec3 source, int age) {
        var mc = Minecraft.getInstance();
        var level = mc.level;
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        double distance = ear.distanceTo(source);
        boolean muffled = mc.player != null && level.hasChunkAt(BlockPos.containing(source))
                && blocked(mc, ear, source);
        boolean distant = distance > 125 || muffled;
        int direct = age + travel(distance);
        float gain = sample == BURST ? 1f : sample == LAUNCH ? .78f : .43f;
        if (muffled) gain *= .58f;
        if (sample == CRACKLE && distant) gain *= .55f;
        pending.add(new Arrival(direct,source,sample == BURST && distant ? FAR : sample,gain));
        if (sample == CRACKLE || mc.player == null) return;

        // One strong return per sector. Keep each at its own arrival point for OpenAL panning.
        List<Arrival> returns = new ArrayList<>();
        int sectors = sample == BURST ? 6 : 4;
        double sum = 0;
        for (int sector=0; sector<sectors; sector++) {
            Arrival best = null;
            for (int ray=0; ray<3; ray++) {
                double angle = Math.PI*2*(sector+ray/3.)/sectors;
                for (int height : HEIGHTS) {
                    Vec3 offset = new Vec3(Math.cos(angle)*128,height,Math.sin(angle)*128);
                    Arrival candidate = reflection(mc,ear,source,offset,age,direct);
                    if (candidate != null && (best==null || candidate.gain>best.gain)) best=candidate;
                }
            }
            if (best!=null) {
                returns.add(best);
                sum+=best.gain;
            }
        }
        // Bound the combined returns between tall buildings.
        float scale = (float)Math.min(1,.94/Math.max(sum,.01)) * (sample==BURST ? 1f : .32f);
        for (Arrival r : returns) pending.add(new Arrival(r.tick,r.point,r.sample,r.gain*scale*echo));
    }

    private static final int[] HEIGHTS={4,39};

    private static boolean blocked(Minecraft mc, Vec3 from, Vec3 to) {
        return mc.level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,mc.player)).getType() != HitResult.Type.MISS;
    }

    private static boolean solid(ClientLevel level,BlockPos p) {
        return level.hasChunkAt(p) && level.getBlockState(p).isCollisionShapeFullBlock(level,p);
    }

    private static Arrival reflection(Minecraft mc,Vec3 ear,Vec3 source,Vec3 offset,int age,int direct) {
        var level=mc.level;
        // Shorten the probe instead of missing nearby walls at lower view distances.
        while (!level.hasChunkAt(BlockPos.containing(ear.add(offset)))) {
            if (offset.lengthSqr()<64) return null;
            offset=offset.scale(.75);
        }
        var hit=level.clip(new ClipContext(ear,ear.add(offset),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,mc.player));
        if (hit.getType()!=HitResult.Type.BLOCK) return null;
        BlockPos wall=hit.getBlockPos();
        if (!solid(level,wall)) return null;
        Direction normal=hit.getDirection();
        Vec3 outward=Vec3.atLowerCornerOf(normal.getNormal());
        Vec3 point=hit.getLocation().add(outward.scale(.04));
        double back=ear.distanceTo(point);
        double incoming=source.distanceTo(point);
        if (back<2 || incoming<1) return null;
        double facing=source.subtract(point).dot(outward)/incoming;
        if (facing<=0) return null;
        int neighbours=0;
        for (Direction side : Direction.values()) {
            if (side.getAxis()!=normal.getAxis() && solid(level,wall.relative(side))) neighbours++;
        }
        if (neighbours<2) return null;
        if (level.hasChunkAt(BlockPos.containing(source)) && blocked(mc,point,source)) return null;

        var state=level.getBlockState(wall);
        boolean soft=state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.WOOL);
        double path=incoming+back;
        double energy=(.18+.23*facing)*neighbours/4. / (1+path/340+back/115);
        if (soft) energy*=.55;
        int sample=soft || back>52 ? SLOPE : WALL;
        return new Arrival(Math.max(direct+1,age+travel(path)),point,sample,(float)energy);
    }

    void tick(int age) {
        ClientLevel level = Minecraft.getInstance().level;
        pending.removeIf(a -> {
            if (age < a.tick) return false;
            Vec3 p = a.point;
            level.playLocalSound(p.x,p.y,p.z,Festivals.AUDIO.get(a.sample).get(),SoundSource.BLOCKS,
                    a.gain,(a.sample==CRACKLE?1:pitch)*(.98f+level.random.nextFloat()*.04f),false);
            return true;
        });
    }
}
