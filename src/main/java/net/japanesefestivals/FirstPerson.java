package net.japanesefestivals;

import dev.tr7zw.firstperson.api.FirstPersonAPI;
import net.neoforged.fml.ModList;

/** First-person Model shows the own body from inside. It is optional: without it nothing here asks for its classes. */
final class FirstPerson {
    private FirstPerson() {}
    private static final boolean THERE=ModList.get().isLoaded("firstperson");
    /** Whether the own body is shown, with arms that do the work. Otherwise {@link OwnArms} are drawn. */
    static boolean enabled() { return THERE && Api.enabled(); }
    /** Whether the player that is drawn now is the own body below the camera. */
    static boolean body() { return THERE && Api.body(); }
    private static final class Api {
        static boolean enabled() { return FirstPersonAPI.isEnabled(); }
        static boolean body() { return FirstPersonAPI.isRenderingPlayer(); }
    }
}
