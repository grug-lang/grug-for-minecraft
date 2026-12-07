package net.grug.minecraft.stationapi.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.Inject;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * How the null-world guard is wired into StationAPI's flattened chunk handler (#2386).
 *
 * <p>Mixin is not applied in a unit-test JVM and the handler reaches the client through {@code
 * FabricLoader.getGameInstance()}, which answers null there, so the injected code itself cannot be
 * run without a game. What a unit test can read is the injector the compiled mixin declares, which
 * is the part a later edit would silently drop: one injector, cancelling at the head of all four
 * handlers. The decision it applies is unit-tested in {@code GrugClientChunkGateTest}, and the
 * addon registers the mixin under {@code client} only, because the class it targets is StationAPI's
 * client handler.
 */
class FlattenedClientPlayNetworkHandlerMixinTest {

    private static final Set<String> HANDLERS =
            new HashSet<>(
                    Arrays.asList(
                            "onMapChunk", "onBlockChange", "onMultiBlockChange", "onChunkSection"));

    @Test
    void theNullWorldGuardCancelsEveryFlattenedChunkHandler() {
        Method injected = null;
        for (Method method : FlattenedClientPlayNetworkHandlerMixin.class.getDeclaredMethods()) {
            if (method.isAnnotationPresent(Inject.class)) {
                injected = method;
            }
        }

        assertNotNull(injected, "the mixin must declare an injection");
        Inject inject = injected.getAnnotation(Inject.class);
        assertEquals(
                HANDLERS,
                new HashSet<>(Arrays.asList(inject.method())),
                "every handler that reads the world must be guarded");
        assertTrue(inject.cancellable(), "skipping the packet is what answers a null world");
        assertEquals(1, inject.at().length, "the guard runs at one point");
        assertEquals(
                "HEAD",
                inject.at()[0].value(),
                "the guard runs before the handler reads the world");
    }

    @Test
    void theGuardIsLoadedOnTheClientOnly() throws Exception {
        String json;
        try (InputStream in =
                FlattenedClientPlayNetworkHandlerMixinTest.class.getResourceAsStream(
                        "/grug.mixins.json")) {
            assertNotNull(in, "the addon must ship its mixin configuration");
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(
                clientMixins(json).contains("\"FlattenedClientPlayNetworkHandlerMixin\""),
                "the client list must load the mixin, or the handler stays unguarded");
    }

    /** The entries of the configuration's {@code client} list. */
    private static String clientMixins(String json) {
        int start = json.indexOf("\"client\"");
        assertTrue(start >= 0, "the configuration must have a client list");
        int end = json.indexOf(']', start);
        assertTrue(end > start, "the client list must end");
        return json.substring(start, end);
    }
}
