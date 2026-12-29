// Small stand-ins for the parts of Media Systems that the engine expects around it.
package net.japanesefestivals.acoustics;

/** Which channel of a stereo source a virtual speaker plays. */
public final class Speakers {
    public enum Channel { MIX, LEFT, RIGHT }
    private Speakers() {}
}
