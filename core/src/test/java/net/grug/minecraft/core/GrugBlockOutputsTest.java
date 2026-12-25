package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GrugBlockOutputsTest {
    @Test
    void startsDarkQuietAndUnnamed() {
        GrugBlockOutputs outputs = new GrugBlockOutputs();
        assertEquals(0, outputs.light());
        assertEquals(0, outputs.redstone(5));
        assertFalse(outputs.emits());
        assertNull(outputs.customName());
    }

    @Test
    void answersWhetherAValueChanged() {
        GrugBlockOutputs outputs = new GrugBlockOutputs();
        assertTrue(outputs.setLight(9));
        assertFalse(outputs.setLight(9));
        assertEquals(9, outputs.light());
        assertTrue(outputs.setRedstone(2, 15));
        assertFalse(outputs.setRedstone(2, 15));
        assertEquals(15, outputs.redstone(2));
        assertTrue(outputs.emits());
        outputs.setCustomName("Drive");
        assertEquals("Drive", outputs.customName());
    }
}
