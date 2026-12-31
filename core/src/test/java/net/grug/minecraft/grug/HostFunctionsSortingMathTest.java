package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The pure number and text functions the AE2 port added (#2439). */
class HostFunctionsSortingMathTest {
    @Test
    void xorKeepsTheLowThirtyTwoBits() {
        assertEquals(5.0, HostFunctions.Math_xor(6, 3));
        assertEquals(-1.0, HostFunctions.Math_xor(-1, 0));
        assertEquals(1.0, HostFunctions.Math_xor(4294967296.0, 1));
        assertEquals(-2147483648.0, HostFunctions.Math_xor(2147483648.0, 0));
        assertEquals(2.0, HostFunctions.Math_xor(2.9, 0));
        assertEquals(7.0, HostFunctions.Math_xor(Double.NaN, 7));
        assertEquals(7.0, HostFunctions.Math_xor(Double.POSITIVE_INFINITY, 7));
    }

    @Test
    void powAndTextOrder() {
        assertEquals(8.0, HostFunctions.Math_pow(2, 3));
        assertEquals(-1.0, HostFunctions.String_compare("Z", "a"));
        assertEquals(0.0, HostFunctions.String_compare("a", "a"));
        assertEquals(1.0, HostFunctions.String_compare("b", "a"));
        assertEquals("me drive 1k!", HostFunctions.String_lowercase("ME Drive 1k!"));
    }
}
