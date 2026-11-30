package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Collections;

/** The mod name fallback the hover tooltip's mod line reads (#870). */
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
}
