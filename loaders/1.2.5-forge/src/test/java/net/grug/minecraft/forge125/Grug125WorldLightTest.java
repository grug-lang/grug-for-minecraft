package net.grug.minecraft.forge125;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * What the light sweep reads a cell's opacity and emission from (#1956).
 *
 * <p>The 1.2.5 dedicated server is reobfuscated against the server jar, and that jar has neither
 * {@code World.getBlockLightOpacity} nor {@code Block.getLightValue(IBlockAccess, int, int, int)}:
 * both are the client jar's. A reference to either is a {@code NoSuchMethodError} on the first room
 * a dedicated server builds, which is what run 46318627263 hit. The block tables hold what the two
 * client methods return, and both jars' light engines read them, so the sweep asks for those.
 *
 * <p>The method names live in the inner class's constant pool and nowhere else in it, so the class
 * file is the cheapest place to check that a client-only call has not come back. A cell's answer
 * needs the game, which the server jar is not available to ask here.
 */
class Grug125WorldLightTest {

    private static final String WORLD_LIGHT = "Grug125Adapter$WorldLight.class";

    @Test
    void theSweepReadsTheBlockTablesTheServerJarHas() throws IOException {
        String pool = constantPool(WORLD_LIGHT);

        assertFalse(
                pool.contains("getBlockLightOpacity"),
                "the dedicated server jar has no World#getBlockLightOpacity");
        assertFalse(
                pool.contains("getLightValue"),
                "the dedicated server jar has no Block#getLightValue(IBlockAccess, int, int, int)");
        assertTrue(pool.contains("lightOpacity"), "the sweep no longer reads the opacity table");
        assertTrue(pool.contains("lightValue"), "the sweep no longer reads the light table");
    }

    private static String constantPool(String resource) throws IOException {
        try (InputStream in = Grug125Adapter.class.getResourceAsStream(resource)) {
            assertNotNull(in, resource + " is not beside the adapter class");
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
        }
    }
}
