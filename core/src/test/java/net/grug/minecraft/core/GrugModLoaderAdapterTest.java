package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The mod name fallback the hover tooltip's mod line reads (#870). */
class GrugModLoaderAdapterTest {
    @Test
    void aMissingOrEmptyModIdHasNoNameAndAnIdIsCapitalized() {
        assertEquals("", ModLoaderAdapter.capitalizeModId(null));
        assertEquals("", ModLoaderAdapter.capitalizeModId(""));
        assertEquals("Minecraft", ModLoaderAdapter.capitalizeModId("minecraft"));
        assertEquals("Thermal_expansion", ModLoaderAdapter.capitalizeModId("thermal_expansion"));
    }
}
