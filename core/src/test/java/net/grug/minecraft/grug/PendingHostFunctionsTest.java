package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Every host function with no Java implementation yet reports itself by name (#2439). */
class PendingHostFunctionsTest {
    @BeforeEach
    void forgetWhatTheLastTestReported() {
        GrugTestState.testRunActive = false;
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
    }

    @Test
    void eachCallReportsThatItIsNotImplemented() throws Exception {
        for (Method method : PendingHostFunctions.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers()) || method.isSynthetic()) continue;
            Object[] args = new Object[method.getParameterCount()];
            for (int i = 0; i < args.length; i++) {
                Class<?> type = method.getParameterTypes()[i];
                args[i] = type.isPrimitive() ? Array.get(Array.newInstance(type, 1), 0) : null;
            }
            synchronized (GrugErrors.runtimeErrorQueue) {
                GrugErrors.runtimeErrorQueue.clear();
            }
            method.invoke(null, args);
            String name = method.getName().replaceFirst("_", ".");
            String reported;
            synchronized (GrugErrors.runtimeErrorQueue) {
                reported = String.join("\n", GrugErrors.runtimeErrorQueue);
            }
            assertTrue(reported.contains(name), name + ": " + reported);
        }
    }
}
