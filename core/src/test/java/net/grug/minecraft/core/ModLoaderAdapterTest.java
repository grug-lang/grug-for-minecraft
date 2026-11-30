package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

/**
 * Covers the answers {@link ModLoaderAdapter} gives itself, which a loader that has not implemented
 * a version-specific question still has to answer.
 */
class ModLoaderAdapterTest {

    @Test
    void aLoaderThatHasNotImplementedTheSourceQuestionAnswersFalse() {
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        Proxy.newProxyInstance(
                                getClass().getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    if (method.isDefault()) {
                                        return InvocationHandler.invokeDefault(proxy, method, args);
                                    }
                                    throw new AssertionError(
                                            "this test asks only the default, not "
                                                    + method.getName());
                                });

        assertFalse(adapter.isLiquidSource(new Object(), 0, 0, 0));
    }
}
