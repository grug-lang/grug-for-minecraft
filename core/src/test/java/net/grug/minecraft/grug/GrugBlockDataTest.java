package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class GrugBlockDataTest {
    @Test
    void aReloadForgetsTheDeclaredLiquid() {
        GrugBlockData data = new GrugBlockData("test:block");
        data.liquid = "test:oil";

        data.forgetScriptDeclarations();

        assertNull(data.liquid);
        assertFalse(data.seeThrough());
    }
}
