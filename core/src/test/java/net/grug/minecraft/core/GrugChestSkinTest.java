package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GrugChestSkinTest {

    @Test
    void aRunDrawsOrdinaryChestsAndTheDateDecidesOutsideOne() {
        assertFalse(GrugChestSkin.christmas(true, true));
        assertFalse(GrugChestSkin.christmas(false, true));
        assertFalse(GrugChestSkin.christmas(false, false));
        assertTrue(GrugChestSkin.christmas(true, false));
    }

    @Test
    void onlyACiProcessPretendsItIsChristmas() {
        assertTrue(GrugChestSkin.pretendsChristmas(name -> "true"));
        assertFalse(GrugChestSkin.pretendsChristmas(name -> null));
    }
}
