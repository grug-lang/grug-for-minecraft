package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Covers the rule that decides whether a held item's use follows a block click (#1919). */
class GrugBlockUseTest {

    @Test
    void theHeldItemIsUsedWhenTheBlockPassedTheClickAndTheHandHoldsSomething() {
        assertTrue(GrugBlockUse.heldItemUseFollows(true, true));
    }

    @Test
    void aClickTheBlockDidNotPassOnIsNotTheItems() {
        assertFalse(GrugBlockUse.heldItemUseFollows(false, true));
    }

    @Test
    void anEmptyHandUsesNothing() {
        assertFalse(GrugBlockUse.heldItemUseFollows(true, false));
        assertFalse(GrugBlockUse.heldItemUseFollows(false, false));
    }
}
