package net.japanesefestivals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Sound paths scheduled relative to the shell's ignition. */
final class Reports {
    private record Arrival(int tick, Vec3 point, int sample, float gain) {}
    private final List<Arrival> pending = new ArrayList<>();

    static int travel(double length) {
        return (int)Math.round(length * 20 / 343);
    }

    void emit(int sample, Vec3 source, int age) {
        var mc = Minecraft.getInstance();
        var level = mc.level;
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        double distance = ear.distanceTo(source);
        boolean burst = sample == 1;
        float gain = burst ? 1.38f : sample == 0 ? .85f : .57f;
        int direct = age + travel(distance);
        pending.add(new Arrival(direct, source, burst && distance > 125 ? 3 : sample, gain));
        if (!burst || mc.player == null) return;

        // Probe eight sectors, retaining at most one return per direction pair.
        for (int sector = 0; sector < 4; sector++) {
            Arrival best = null;
            for (int ray = 0; ray < 2; ray++) {
                double angle = (sector * 2 + ray) * Math.PI / 4;
                Vec3 end = ear.add(Math.cos(angle)*92, ray == 0 ? 5 : 19, Math.sin(angle)*92);
                if (!level.hasChunkAt(BlockPos.containing(end))) continue;
                var hit = level.clip(new ClipContext(ear,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player));
                if (hit.getType() != HitResult.Type.BLOCK) continue;
                BlockPos wall = hit.getBlockPos();
                if (!level.getBlockState(wall).isSolidRender(level,wall)) continue;
                Vec3 point = hit.getLocation();
                double back = ear.distanceTo(point);
                double route = source.distanceTo(point) + back;
                int arrival = age + travel(route);
                if (back < 3 || arrival <= direct) continue;
                float strength = (float)(.34 / (1 + route/180 + back/65));
                if (best == null || best.gain < strength) best = new Arrival(arrival,point,4,strength);
            }
            if (best != null) pending.add(best);
        }
    }

    void tick(int age) {
        ClientLevel level = Minecraft.getInstance().level;
        pending.removeIf(a -> {
            if (age < a.tick) return false;
            Vec3 p = a.point;
            level.playLocalSound(p.x,p.y,p.z,Festivals.AUDIO.get(a.sample).get(),SoundSource.BLOCKS,
                    a.gain,.97f+level.random.nextFloat()*.06f,false);
            return true;
        });
    }
}
