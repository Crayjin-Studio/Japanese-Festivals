package net.japanesefestivals;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.neoforged.fml.ModList;

/** Asks Iris, if it is installed, whether a shader pack is drawing the level. */
final class ShaderPacks {
    private static final MethodHandle IN_USE=find();

    private static MethodHandle find() {
        if(!ModList.get().isLoaded("iris")) return null;
        try {
            var api=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            var lookup=MethodHandles.publicLookup();
            Object iris=lookup.findStatic(api,"getInstance",MethodType.methodType(api)).invoke();
            return lookup.findVirtual(api,"isShaderPackInUse",MethodType.methodType(boolean.class)).bindTo(iris);
        } catch(Throwable t) {
            com.mojang.logging.LogUtils.getLogger().warn("Japanese Festivals: cannot ask Iris about shader packs",t);
            return null;
        }
    }

    static boolean active() {
        if(IN_USE==null) return false;
        try { return (boolean)IN_USE.invokeExact(); }
        catch(Throwable t) { return false; }
    }
}
