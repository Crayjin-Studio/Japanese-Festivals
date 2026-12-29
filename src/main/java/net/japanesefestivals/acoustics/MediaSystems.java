package net.japanesefestivals.acoustics;

import com.mojang.logging.LogUtils;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.japanesefestivals.acoustics.AcousticMaterials.Material;
import net.japanesefestivals.acoustics.AcousticZones.RoomProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/**
 * When Media Systems is installed as well, both engines hear the same world: its insulation sheets, the materials
 * and zones that any mod has registered with it, and its measurement of the room around the listener.
 *
 * <p>The voices stay in our own mixer on purpose. Media Systems plays a limited number of sources at once (24 by
 * default) and pauses the quietest beyond that, so a battery of shells would stop the music of the festival.
 * Only its public API is used. A version without it leaves both mods working side by side.</p>
 */
public final class MediaSystems {
    private static volatile boolean linked = ModList.get().isLoaded("media_systems");

    private MediaSystems() {}

    public static boolean linked() { return linked; }

    static boolean sheeted(Level level, BlockPos pos) {
        return Boolean.TRUE.equals(ask(() -> Api.sheeted(level, pos)));
    }

    /** What Media Systems knows about a block, or null without it. */
    @Nullable
    static Material material(BlockState state) { return ask(() -> Api.material(state)); }

    /** The room as Media Systems measured it, zones included. Without it, our own probe and zones. */
    static RoomProfile room(Level level, Vec3 ear, RoomProfile probed) {
        RoomProfile shared = ask(() -> Api.room(level, ear));
        return shared != null ? shared : AcousticZoneRegistry.applyOverrides(level, ear, probed);
    }

    @Nullable
    private static <T> T ask(Supplier<T> question) {
        if (!linked) return null;
        try {
            return question.get();
        } catch (LinkageError e) {
            linked = false;
            LogUtils.getLogger().warn("This version of Media Systems has a different API. Both mods keep their own acoustics.", e);
            return null;
        }
    }

    /** Loaded only when the other mod is there. */
    private static final class Api {
        private record Known(org.haruyq.mediasystems.api.audio.client.AcousticMaterials.Material theirs, Material ours) {}
        private static final Map<BlockState, Known> KNOWN = new ConcurrentHashMap<>();

        static boolean sheeted(Level level, BlockPos pos) {
            return org.haruyq.mediasystems.api.media.Soundproofing.sheeted(level, pos);
        }

        static Material material(BlockState state) {
            var m = org.haruyq.mediasystems.api.audio.client.AcousticMaterials.of(state);
            Known known = KNOWN.get(state);
            // Another mod may register a material later on, so compare instead of trusting the copy.
            if (known == null || known.theirs != m) KNOWN.put(state, known = new Known(m, new Material(m.absorbLow(), m.absorbMid(),
                    m.absorbHigh(), m.transmissionDbLow(), m.transmissionDbMid(), m.transmissionDbHigh(), m.scattering())));
            return known.ours;
        }

        @Nullable
        static RoomProfile room(Level level, Vec3 ear) {
            if (!org.haruyq.mediasystems.api.audio.client.SpatialAudio.isEnabled()) return null;
            var p = org.haruyq.mediasystems.api.audio.client.AcousticZones.sample(level, ear);
            var room = new RoomProfile(p.rt60Low(), p.rt60Mid(), p.rt60High(), p.preDelayMs(), p.earlyLevel(), p.lateLevel(),
                    p.openSkyRatio(), p.meanFreePath());
            // Its default, given until the first measurement is in.
            return room.equals(RoomProfile.OUTDOOR) ? null : room;
        }
    }
}
