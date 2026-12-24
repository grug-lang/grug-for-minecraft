package net.grug.minecraft.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;

class GrugUnsupportedGameExceptionTest {
    @Test
    void namesEveryGameTheJarRunsOnAndSkipsBlankLines() {
        GrugForgeLayers.Resources jar = name -> new ByteArrayInputStream("A\n\nB\n".getBytes());
        assertEquals(Arrays.asList("A", "B"), GrugUnsupportedGameException.supported(jar));
        GrugUnsupportedGameException error = GrugUnsupportedGameException.of("X", jar);
        assertEquals(
                "grug does not run on X: remove it from the mods folder. It runs on: A, B.",
                error.getMessage());
    }

    @Test
    void readsTheListTheJarHolds() {
        assertTrue(
                GrugUnsupportedGameException.of("X")
                        .getMessage()
                        .contains("runs on: Forge 1.20.6"));
    }

    @Test
    void anUnplayableLayerIsReportedUnlessCiOnlyBootsIt() {
        for (String unset : new String[] {null, ""}) {
            assertThrows(
                    GrugUnsupportedGameException.class,
                    () -> GrugUnsupportedGameException.unlessBootOnly("X", name -> unset));
        }
        GrugUnsupportedGameException.unlessBootOnly("X", name -> "1");
    }

    @Test
    void onlyACiRunOfADedicatedServerCarriesOnWithoutBootOnly() {
        GrugUnsupportedGameException.unlessCiRun(
                "X", name -> "GRUG_CI".equals(name) ? "true" : null, true);
        GrugUnsupportedGameException.unlessCiRun(
                "X", name -> "GRUG_CI_BOOT_ONLY".equals(name) ? "1" : null, false);
        assertThrows(
                GrugUnsupportedGameException.class,
                () -> GrugUnsupportedGameException.unlessCiRun("X", name -> null, true));
        assertThrows(
                GrugUnsupportedGameException.class,
                () ->
                        GrugUnsupportedGameException.unlessCiRun(
                                "X", name -> "GRUG_CI".equals(name) ? "true" : null, false));
    }

    @Test
    void aMissingListIsAnInvariant() {
        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugUnsupportedGameException.supported(name -> null));
        assertTrue(error.getMessage().contains("grug_supported_games.txt is missing"));
    }

    @Test
    void aListThatCannotBeReadIsAnInvariant() {
        GrugForgeLayers.Resources failing =
                name ->
                        new ByteArrayInputStream(new byte[0]) {
                            @Override
                            public void close() throws IOException {
                                throw new IOException("disk gone");
                            }
                        };
        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugUnsupportedGameException.supported(failing));
        assertTrue(error.getMessage().contains("Failed to read grug_supported_games.txt"));
    }
}
