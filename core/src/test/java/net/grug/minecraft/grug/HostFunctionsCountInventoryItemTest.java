package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugClientTestCalls;
import net.grug.minecraft.core.GrugControlServer;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Covers {@code TestTickContext.count_inventory_item}: the context guard, the stale ids, and which
 * copy of the inventory answers, the loader's own or the joined client's (#3230).
 */
class HostFunctionsCountInventoryItemTest {
    private final List<String> reports = new ArrayList<>();
    private final List<String> failed = new ArrayList<>();
    private final List<String> asked = new ArrayList<>();
    private Consumer<String> savedReport;
    private Object savedAdapter;

    @BeforeEach
    void install() throws Exception {
        savedReport = HostFunctions.staleIdReport;
        HostFunctions.staleIdReport = reports::add;
        savedAdapter = adapterField().get(null);
    }

    @AfterEach
    void restore() throws Exception {
        HostFunctions.staleIdReport = savedReport;
        adapterField().set(null, savedAdapter);
        GrugTestContexts.close();
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
        try {
            GrugErrors.throwPendingFatal();
        } catch (IllegalStateException expected) {
            // The fatal the refused context provoked, cleared so it cannot outlive the test.
        }
    }

    @Test
    void theLoadersOwnInventoryAnswersWithoutAJoinedClient() throws Exception {
        long player = entity(GrugEntityType.Player);
        long item = entity(GrugEntityType.Item);

        useAdapter(null);
        assertEquals(3.0, count(GrugTestContexts.tick(), player, item));

        useAdapter(forwarded(server()));
        assertEquals(3.0, count(GrugTestContexts.tick(), player, item));

        assertEquals(List.of("countInventoryItem", "countInventoryItem"), asked);
        assertTrue(failed.isEmpty(), failed.toString());
    }

    @Test
    void theJoinedClientAnswersInsteadOfTheLoader() throws Exception {
        GrugControlServer server = server();
        Field starter = GrugControlServer.class.getDeclaredField("starter");
        starter.setAccessible(true);
        @SuppressWarnings("unchecked")
        AtomicReference<Object> reference = (AtomicReference<Object>) starter.get(server);
        reference.set(new Object());
        useAdapter(forwarded(server));

        // The fake link reaches nobody and the loader lists no item name, so the forwarded call
        // reports and answers zero, and the loader's own count is never asked.
        assertEquals(
                0.0,
                count(
                        GrugTestContexts.tick(),
                        entity(GrugEntityType.Player),
                        entity(GrugEntityType.Item)));

        assertEquals(1, failed.size(), failed.toString());
        assertTrue(
                failed.get(0).startsWith("TestTickContext.count_inventory_item: "), failed.get(0));
        assertTrue(asked.isEmpty(), asked.toString());
    }

    @Test
    void aContextThatIsNotRunningAndAStaleIdAnswerZeroWithoutAsking() throws Exception {
        useAdapter(null);
        long player = entity(GrugEntityType.Player);
        long item = entity(GrugEntityType.Item);

        assertEquals(0.0, count(0L, player, item));
        assertEquals(0.0, count(GrugTestContexts.tick(), -1L, item));
        assertEquals(0.0, count(GrugTestContexts.tick(), player, -1L));

        assertEquals(2, reports.size(), reports.toString());
        assertTrue(reports.get(0).contains("the player id -1"), reports.get(0));
        assertTrue(reports.get(1).contains("the item id -1"), reports.get(1));
        assertTrue(asked.isEmpty(), asked.toString());
    }

    private static double count(long context, long player, long item) {
        return HostFunctions.TestTickContext_count_inventory_item(context, player, item);
    }

    private static long entity(GrugEntityType type) {
        return GrugEntities.addEntity(type, new Object());
    }

    private static GrugControlServer server() {
        GrugControlServer.Link link =
                (GrugControlServer.Link)
                        Proxy.newProxyInstance(
                                GrugControlServer.Link.class.getClassLoader(),
                                new Class<?>[] {GrugControlServer.Link.class},
                                (proxy, method, args) ->
                                        method.getReturnType() == boolean.class ? false : null);
        return new GrugControlServer(link, 1);
    }

    private GrugClientTestCalls.Forwarded forwarded(GrugControlServer server) {
        return new GrugClientTestCalls.Forwarded(() -> server, failed::add);
    }

    private void useAdapter(GrugClientTestCalls.Forwarded client) throws Exception {
        adapterField()
                .set(
                        null,
                        Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    switch (method.getName()) {
                                        case "forwardedClientTestCalls":
                                            return client;
                                        case "countInventoryItem":
                                            asked.add(method.getName());
                                            return 3.0;
                                        case "itemCount":
                                            return 0;
                                        default:
                                            return null;
                                    }
                                }));
    }

    private static Field adapterField() throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        return field;
    }
}
