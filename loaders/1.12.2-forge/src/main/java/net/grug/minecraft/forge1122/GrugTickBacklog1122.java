package net.grug.minecraft.forge1122;

import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.lang.reflect.Field;

/**
 * Drops the ticks a test run's server owes after a slow one (#3168). The game's loop caps its
 * backlog only once in fifteen seconds, so after a second stall within that time it runs every owed
 * tick at once, and a test that waits for a frame spends its whole tick budget before one is drawn.
 */
@GrugGenerated("depends on the server stalling, which no test can ask for")
final class GrugTickBacklog1122 {

    /** A tick this long leaves a backlog the next test would feel. */
    private static final long SLOW_TICK_MILLIS = 500;

    private static long tickStarted;

    private GrugTickBacklog1122() {}

    static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            tickStarted = MinecraftServer.getCurrentTimeMillis();
            return;
        }
        long now = MinecraftServer.getCurrentTimeMillis();
        if (now - tickStarted < SLOW_TICK_MILLIS) return;
        // The name this class compiled against, then the one a launched game carries.
        for (String name : new String[] {"currentTime", "field_175591_ab"}) {
            try {
                Field field = MinecraftServer.class.getDeclaredField(name);
                field.setAccessible(true);
                field.setLong(FMLCommonHandler.instance().getMinecraftServerInstance(), now);
                return;
            } catch (NoSuchFieldException e) {
                // The other name.
            } catch (IllegalAccessException e) {
                throw Grug.fatal("could not reset the server's clock", e);
            }
        }
        throw Grug.fatal("The server has no current time field under either name.");
    }
}
