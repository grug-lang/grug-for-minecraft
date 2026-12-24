package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class GrugChestSkinTest {

    @Test
    void aRunDrawsOrdinaryChestsEvenAtChristmas() {
        assertFalse(GrugChestSkin.christmas(true, name -> null, true));
        assertFalse(GrugChestSkin.christmas(true, name -> "true", true));
        assertFalse(GrugChestSkin.christmas(false, name -> "true", true));
        assertFalse(GrugChestSkin.christmas(false, name -> null, true));
    }

    @Test
    void outsideARunTheDateDecidesAndCiPretendsItIsChristmas() {
        assertEquals(true, GrugChestSkin.christmas(true, name -> null, false));
        assertEquals(false, GrugChestSkin.christmas(false, name -> null, false));
        assertEquals(true, GrugChestSkin.christmas(false, name -> "true", false));
        assertEquals(true, GrugChestSkin.christmas(true, name -> "true", false));
    }
}
