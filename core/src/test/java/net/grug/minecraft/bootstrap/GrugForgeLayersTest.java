package net.grug.minecraft.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

class GrugForgeLayersTest {
    private static final List<GrugForgeLayers.Layer> LAYERS =
            GrugForgeLayers.read(GrugForgeLayers.JAR, "bootstrap/layers.json");

    @AfterEach
    void restoreFakeGame() {
        FakeFmlLoader.minecraft = "1.20.6";
        FakeFmlLoader.dist = FakeFmlLoader.Dist.CLIENT;
        FakeLegacyLaunchHandler.side = FakeLegacyLaunchHandler.Side.CLIENT;
        FakeLayerEntry.constructed = 0;
    }

    private static GrugForgeLayers on(String minecraft) {
        return new GrugForgeLayers(LAYERS, new GrugForgeLayers.Game(minecraft, true));
    }

    @Test
    void readsEveryLayerOfTheTable() {
        assertEquals(3, LAYERS.size());
        GrugForgeLayers.Layer layer = LAYERS.get(0);
        assertEquals("fake-forge", layer.loader);
        assertEquals("1.20.6", layer.minecraft);
        assertEquals("net.grug.minecraft.bootstrap.FakeLayerEntry", layer.entrypoint);
        assertEquals("bootstrap/fake.mixins.json", layer.mixins);
        assertNull(LAYERS.get(2).mixins);
    }

    @Test
    void theShippedTableNamesTheForgeLayer() {
        GrugForgeLayers layers = GrugForgeLayers.load();
        // A unit test runs on no Forge, so the game starts no layer.
        assertNull(layers.running());
        List<GrugForgeLayers.Layer> shipped =
                GrugForgeLayers.read(GrugForgeLayers.JAR, GrugForgeLayers.TABLE);
        assertEquals("1.20.6-forge", shipped.get(0).loader);
        assertEquals("1.12.2-forge", shipped.get(1).loader);
        assertEquals("1.12.2", shipped.get(1).minecraft);
        assertEquals("1.7.10-forge", shipped.get(2).loader);
        assertEquals("1.7.10", shipped.get(2).minecraft);
        // Forge 1.12.2 and 1.7.10 ship no Mixin, so their layers have no config to start.
        assertNull(shipped.get(1).mixins);
        assertNull(shipped.get(2).mixins);
    }

    @Test
    void aMissingTableIsAnInvariant() {
        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugForgeLayers.read(GrugForgeLayers.JAR, "bootstrap/absent.json"));
        assertTrue(error.getMessage().contains("bootstrap/absent.json is missing"));
    }

    @Test
    void aTableThatCannotBeReadIsAnInvariant() {
        GrugForgeLayers.Resources failing =
                name ->
                        new ByteArrayInputStream("{}".getBytes()) {
                            @Override
                            public void close() throws IOException {
                                throw new IOException("disk gone");
                            }
                        };
        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class, () -> GrugForgeLayers.read(failing, "t.json"));
        assertTrue(error.getMessage().contains("Failed to read t.json"));
    }

    @Test
    void aTableThatNamesNoMixinsReadsAsNoConfig() {
        // A layer with no Mixin support leaves the key out, as the shipped 1.7.10 row does, and a
        // table that spells the same thing as an explicit null has to read the same way (#2438).
        GrugForgeLayers.Resources table =
                name ->
                        new ByteArrayInputStream(
                                ("{\"legacy\": {\"minecraft\": \"1.7.10\","
                                                + " \"entrypoint\": \"e\", \"mixins\": null}}")
                                        .getBytes());
        assertNull(GrugForgeLayers.read(table, "t.json").get(0).mixins);
    }

    @Test
    void readsTheGameForgeReports() {
        FakeFmlLoader.minecraft = "1.21.1";
        FakeFmlLoader.dist = FakeFmlLoader.Dist.DEDICATED_SERVER;
        GrugForgeLayers.Game game = GrugForgeLayers.game(FakeFmlLoader.class.getName());
        assertEquals("1.21.1", game.minecraft);
        assertFalse(game.client);
        FakeFmlLoader.dist = FakeFmlLoader.Dist.CLIENT;
        assertTrue(GrugForgeLayers.game(FakeFmlLoader.class.getName()).client);
    }

    @Test
    void aGameWithoutFmlsVersionInfoIsNone() {
        assertNull(GrugForgeLayers.game("net.minecraftforge.fml.loading.Absent"));
        assertNull(GrugForgeLayers.game(OldFmlLoader.class.getName()));
    }

    @Test
    void aFailingVersionInfoIsAnInvariant() {
        assertThrows(
                IllegalStateException.class,
                () -> GrugForgeLayers.game(ThrowingFmlLoader.class.getName()));
        assertThrows(
                IllegalStateException.class,
                () -> GrugForgeLayers.game("net.grug.minecraft.bootstrap.hidden.HiddenFmlLoader"));
        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugForgeLayers.game(SidelessFmlLoader.class.getName()));
        assertTrue(error.getMessage().contains("no Minecraft version or side"));
    }

    @Test
    void readsTheGameLegacyFmlReports() {
        GrugForgeLayers.Game game =
                GrugForgeLayers.legacyGame(
                        FakeLegacyLoader.class.getName(), FakeLegacyLaunchHandler.class.getName());
        assertEquals("1.7.10", game.minecraft);
        assertTrue(game.client);
        FakeLegacyLaunchHandler.side = FakeLegacyLaunchHandler.Side.SERVER;
        assertFalse(
                GrugForgeLayers.legacyGame(
                                FakeLegacyLoader.class.getName(),
                                FakeLegacyLaunchHandler.class.getName())
                        .client);
    }

    @Test
    void aGameWithoutLegacyFmlIsNone() {
        // A unit test has neither FML's 1.7.10 classes nor its 1.8 ones.
        assertNull(GrugForgeLayers.legacyGame());
        assertNull(
                GrugForgeLayers.legacyGame(
                        "net.grug.minecraft.bootstrap.Absent",
                        FakeLegacyLaunchHandler.class.getName()));
        assertNull(
                GrugForgeLayers.legacyGame(
                        FakeFmlLoader.class.getName(), FakeLegacyLaunchHandler.class.getName()));
        assertNull(
                GrugForgeLayers.legacyGame(
                        FakeLegacyLoader.class.getName(), FakeFmlLoader.class.getName()));
    }

    @Test
    void aLaterLegacyNameAnswersWhenTheFirstIsAbsent() {
        FakeLegacyLaunchHandler.side = FakeLegacyLaunchHandler.Side.SERVER;
        String handler = FakeLegacyLaunchHandler.class.getName();
        GrugForgeLayers.Game game =
                GrugForgeLayers.legacyGame(
                        new String[][] {
                            {"net.grug.minecraft.bootstrap.Absent", handler},
                            {FakeLegacyLoader.class.getName(), handler}
                        });
        assertEquals("1.7.10", game.minecraft);
    }

    @Test
    void aFailingLegacySideIsAnInvariant() {
        FakeLegacyLaunchHandler.side = null;
        IllegalStateException sideless =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                GrugForgeLayers.legacyGame(
                                        FakeLegacyLoader.class.getName(),
                                        FakeLegacyLaunchHandler.class.getName()));
        assertTrue(sideless.getMessage().contains("reports no side"));
        IllegalStateException thrown =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                GrugForgeLayers.legacyGame(
                                        FakeLegacyLoader.class.getName(),
                                        ThrowingLegacyLaunchHandler.class.getName()));
        assertTrue(thrown.getMessage().contains("reports no Minecraft version or side"));
    }

    @Test
    void theRunningLayerIsTheOneForTheGamesVersion() {
        assertSame(LAYERS.get(0), on("1.20.6").running());
        assertSame(LAYERS.get(1), on("1.21.1").running());
        assertNull(on("1.20.4").running());
        assertNull(new GrugForgeLayers(LAYERS, null).running());
    }

    @Test
    void twoLayersForOneVersionAreAnInvariant() {
        GrugForgeLayers.Layer twin =
                new GrugForgeLayers.Layer("twin", "1.20.6", "Twin", "twin.json");
        GrugForgeLayers layers =
                new GrugForgeLayers(
                        Arrays.asList(LAYERS.get(0), twin),
                        new GrugForgeLayers.Game("1.20.6", true));
        IllegalStateException error = assertThrows(IllegalStateException.class, layers::running);
        assertTrue(error.getMessage().contains("fake-forge and twin both target Minecraft 1.20.6"));
    }

    @Test
    void startsOnlyTheRunningLayer() {
        on("1.20.6").start(getClass().getClassLoader());
        assertEquals(1, FakeLayerEntry.constructed);
    }

    @Test
    void reportsAGameWithoutALayer() {
        GrugUnsupportedGameException error =
                assertThrows(
                        GrugUnsupportedGameException.class,
                        () -> on("1.20.4").start(getClass().getClassLoader()));
        assertEquals(
                "grug does not run on Minecraft 1.20.4 with this mod loader: remove it from the"
                        + " mods folder. It runs on: Forge 1.20.6, Ornithe b1.7.3 with OSL.",
                error.getMessage());
        assertEquals(0, FakeLayerEntry.constructed);
        GrugUnsupportedGameException unnamed =
                assertThrows(
                        GrugUnsupportedGameException.class,
                        () -> new GrugForgeLayers(LAYERS, null).start(getClass().getClassLoader()));
        assertTrue(unnamed.getMessage().startsWith("grug does not run on this game:"));
    }

    @Test
    void aLayersOwnFailureReachesForgeUnwrapped() {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> on("1.21.1").start(getClass().getClassLoader()));
        assertEquals("the layer failed", error.getMessage());
    }

    @Test
    void aLayerFailingWithAnErrorIsAnInvariant() {
        GrugForgeLayers.Layer layer =
                new GrugForgeLayers.Layer(
                        "error-forge", "1.20.6", ErrorLayerEntry.class.getName(), "e.json");
        GrugForgeLayers layers =
                new GrugForgeLayers(
                        Collections.singletonList(layer), new GrugForgeLayers.Game("1.20.6", true));
        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class,
                        () -> layers.start(getClass().getClassLoader()));
        assertTrue(error.getMessage().contains("Starting error-forge failed"));
        assertTrue(error.getCause() instanceof LinkageError);
    }

    @Test
    void aMissingEntrypointIsAnInvariant() {
        GrugForgeLayers.Layer layer =
                new GrugForgeLayers.Layer("gone-forge", "1.20.6", "net.grug.Gone", "g.json");
        GrugForgeLayers layers =
                new GrugForgeLayers(
                        Collections.singletonList(layer), new GrugForgeLayers.Game("1.20.6", true));
        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class,
                        () -> layers.start(getClass().getClassLoader()));
        assertTrue(error.getMessage().contains("Cannot construct net.grug.Gone of gone-forge"));
    }

    @Test
    void theModReportsAGameWithoutALayer() {
        // A unit test runs on no Forge, which is a game the jar does not support.
        GrugUnsupportedGameException error =
                assertThrows(GrugUnsupportedGameException.class, GrugForgeMod::new);
        assertTrue(error.getMessage().startsWith("grug does not run on this game:"));
        assertEquals(0, FakeLayerEntry.constructed);
    }

    @Test
    void anOpenedResourceIsTheJarsOwn() throws IOException {
        try (InputStream in = GrugForgeLayers.JAR.open(GrugForgeLayers.TABLE)) {
            assertTrue(in.read() >= 0);
        }
    }
}
