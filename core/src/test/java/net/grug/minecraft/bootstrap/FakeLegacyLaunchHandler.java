package net.grug.minecraft.bootstrap;

/** Stands in for FML's pre-1.17 launch handler, which reports the side it launched on. */
public class FakeLegacyLaunchHandler {
    public enum Side {
        CLIENT,
        SERVER
    }

    public static Side side = Side.CLIENT;

    public static Side side() {
        return side;
    }
}
