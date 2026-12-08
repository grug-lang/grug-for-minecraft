package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Collections;

/**
 * The two answers every loader inherits: the mod name the hover tooltip's mod line reads (#870),
 * and the hour a client's own copy holds (#2111).
 */
class GrugModLoaderAdapterTest {
    @Test
    void aMissingOrEmptyModIdHasNoNameAndAnIdIsCapitalized() {
        assertEquals("", ModLoaderAdapter.capitalizeModId(null));
        assertEquals("", ModLoaderAdapter.capitalizeModId(""));
        assertEquals("Minecraft", ModLoaderAdapter.capitalizeModId("minecraft"));
        assertEquals("Thermal_expansion", ModLoaderAdapter.capitalizeModId("thermal_expansion"));
    }

    /** A loader without item names answers no tooltip lines, and one with a name answers it. */
    @Test
    void anAdapterWithoutAnItemNameAnswersNoTooltipLines() {
        assertEquals(Collections.emptyList(), adapter(null).itemTooltipLines(new Object()));
        assertEquals(Collections.emptyList(), adapter("").itemTooltipLines(new Object()));
        assertEquals(
                Collections.singletonList("Iron Ingot"),
                adapter("Iron Ingot").itemTooltipLines(new Object()));
    }

    private static ModLoaderAdapter adapter(String name) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            if (method.getName().equals("itemDisplayName")) return name;
                            return InvocationHandler.invokeDefault(proxy, method, args);
                        });
    }

    /**
     * The hour a client's own copy holds (#2111): a version with a separate day time answers it,
     * and the four versions with one clock answer -1 there and fall back to the world clock, which
     * is what makes both arms of the default's choice run only in a game. A dedicated server holds
     * no client copy and answers -1 without asking either clock (#3090).
     */
    @Test
    void aClientHourIsTheDayTimeWhereThereIsOneAndTheWorldClockOtherwise() {
        assertEquals(
                6000.0,
                clientHour(GrugSide.CLIENT, 6000.0, 4242L),
                "1.20.6's separate day time is the hour the client draws from.");
        assertEquals(
                4242.0,
                clientHour(GrugSide.CLIENT, -1.0, 4242L),
                "A version with one clock answers no day time and falls back to it.");
        assertEquals(
                -1.0,
                clientHour(GrugSide.DEDICATED_SERVER, 6000.0, 4242L),
                "A dedicated server holds no client copy to read either clock from.");
    }

    private static double clientHour(GrugSide side, double dayTime, long worldTime) {
        Object level = new Object();
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    switch (method.getName()) {
                                        case "getSide":
                                            return side;
                                        case "clientLevel":
                                            return level;
                                        case "getDayTime":
                                            return dayTime;
                                        case "getWorldTime":
                                            return worldTime;
                                        default:
                                            return InvocationHandler.invokeDefault(
                                                    proxy, method, args);
                                    }
                                });
        return adapter.clientDayTime();
    }
}
