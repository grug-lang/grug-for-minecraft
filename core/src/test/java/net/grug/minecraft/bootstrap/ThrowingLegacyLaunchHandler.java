package net.grug.minecraft.bootstrap;

/** Stands in for FML's launch handler failing to report the side. */
public class ThrowingLegacyLaunchHandler {
    public static FakeLegacyLaunchHandler.Side side() {
        throw new IllegalStateException("the side is not known yet");
    }
}
