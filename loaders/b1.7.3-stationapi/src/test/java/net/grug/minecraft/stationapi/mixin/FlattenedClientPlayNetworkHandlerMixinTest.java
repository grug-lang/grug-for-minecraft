package net.grug.minecraft.stationapi.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.stationapi.client.GrugClientChunkGate;

import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.Inject;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * How the null-world guards are wired into StationAPI's client packet handlers (#2386).
 *
 * <p>Mixin is not applied in a unit-test JVM and the handlers reach the client through {@code
 * FabricLoader.getGameInstance()}, which answers null there, so the injected code itself cannot be
 * run without a game. What a unit test can read is the injector each compiled mixin declares, which
 * is the part a later edit would silently weaken: the handlers it covers, the match count Mixin
 * demands, the cancel, and the list the addon loads it from. The decision and its cancel are
 * unit-tested in {@code GrugClientChunkGateTest}.
 */
class FlattenedClientPlayNetworkHandlerMixinTest {

    private static final Set<String> FLATTENED_HANDLERS =
            new HashSet<>(
                    Arrays.asList(
                            "onMapChunk", "onBlockChange", "onMultiBlockChange", "onChunkSection"));

    @Test
    void theNullWorldGuardCancelsEveryFlattenedChunkHandler() {
        Inject inject = onlyInjector(FlattenedClientPlayNetworkHandlerMixin.class);

        assertEquals(
                FLATTENED_HANDLERS,
                new HashSet<>(Arrays.asList(inject.method())),
                "every flattened handler that reads the world must be guarded");
        assertTrue(inject.cancellable(), "skipping the packet is what answers a null world");
        assertEquals(
                4,
                inject.require(),
                "one match per handler, so a renamed handler fails the game's boot instead of"
                        + " leaving the others unguarded");
        assertEquals(1, inject.at().length, "the guard runs at one point");
        assertEquals(
                "HEAD",
                inject.at()[0].value(),
                "the guard runs before the handler reads the world");
    }

    @Test
    void theItemSpawnGuardCancelsThatHandler() {
        Inject inject = onlyInjector(StationItemsClientNetworkHandlerMixin.class);

        assertEquals(
                Arrays.asList("onItemEntitySpawn"),
                Arrays.asList(inject.method()),
                "the item spawn handler reads the world; the equipment update handler does not");
        assertTrue(inject.cancellable(), "skipping the packet is what answers a null world");
        assertEquals(1, inject.require(), "one match, so a renamed handler fails the boot");
        assertEquals(1, inject.at().length, "the guard runs at one point");
        assertEquals(
                "HEAD",
                inject.at()[0].value(),
                "the guard runs before the handler reads the world");
    }

    @Test
    void eachGuardCallsTheTestedDecision() throws IOException {
        String gate = GrugClientChunkGate.class.getName().replace('.', '/');

        assertTrue(
                compiledClass(FlattenedClientPlayNetworkHandlerMixin.class).contains(gate),
                "the flattened handler's guard must call the unit-tested decision");
        assertTrue(
                compiledClass(StationItemsClientNetworkHandlerMixin.class).contains(gate),
                "the item spawn guard must call the unit-tested decision");
    }

    @Test
    void theGuardsAreLoadedOnTheClientOnly() throws IOException {
        String json = mixinConfig();
        List<String> client = list(json, "client");

        for (String mixin :
                Arrays.asList(
                        "FlattenedClientPlayNetworkHandlerMixin",
                        "StationItemsClientNetworkHandlerMixin")) {
            assertTrue(
                    client.contains(mixin),
                    "the client list must load " + mixin + ", or its handler stays unguarded");
            assertFalse(
                    list(json, "mixins").contains(mixin),
                    "a client handler's guard must not load on a dedicated server: " + mixin);
            assertFalse(
                    list(json, "server").contains(mixin),
                    "a client handler's guard must not load on a dedicated server: " + mixin);
        }
    }

    /** The one injector a guard mixin declares, which is the whole of its wiring. */
    private static Inject onlyInjector(Class<?> mixin) {
        List<Inject> found = new ArrayList<>();
        for (Method method : mixin.getDeclaredMethods()) {
            if (method.isAnnotationPresent(Inject.class)) {
                found.add(method.getAnnotation(Inject.class));
            }
        }
        assertEquals(1, found.size(), "a guard mixin declares exactly one injector");
        return found.get(0);
    }

    /**
     * A compiled class records every type its code refers to in its constant pool, so the class
     * file is where a unit test can see that the injector still calls the tested decision. Without
     * that call the cancel is dead code and the handler is unguarded again.
     */
    private static String compiledClass(Class<?> type) throws IOException {
        try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
            assertNotNull(in, "the test runs against the compiled mixin");
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    private static String mixinConfig() throws IOException {
        try (InputStream in =
                FlattenedClientPlayNetworkHandlerMixinTest.class.getResourceAsStream(
                        "/grug.mixins.json")) {
            assertNotNull(in, "the addon must ship its mixin configuration");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The quoted entries of the configuration's list under {@code key}, or none. */
    private static List<String> list(String json, String key) {
        int keyAt = json.indexOf("\"" + key + "\"");
        assertTrue(keyAt >= 0, "the configuration must have a " + key + " list");
        int start = json.indexOf('[', keyAt);
        int end = json.indexOf(']', start);
        assertTrue(start > keyAt && end > start, "the " + key + " list must be an array");
        String body = json.substring(start, end);
        List<String> entries = new ArrayList<>();
        int index = 0;
        while ((index = body.indexOf('"', index)) >= 0) {
            int close = body.indexOf('"', index + 1);
            assertTrue(close > index, "an entry must be quoted");
            entries.add(body.substring(index + 1, close));
            index = close + 1;
        }
        return entries;
    }
}
