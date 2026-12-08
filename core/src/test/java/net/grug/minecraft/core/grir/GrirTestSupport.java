package net.grug.minecraft.core.grir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

/**
 * Compiles a {@code .grir} text and runs what it compiled, for tests that assert on behaviour
 * rather than on bytes.
 *
 * <p>A fixture is compiled with the stub host, defined by a fresh class loader so two fixtures may
 * use the same names, and then driven through its functions by reflection. Nothing here touches the
 * game, which is the point of the backend: the whole test suite runs in a plain JVM.
 */
final class GrirTestSupport {
    private GrirTestSupport() {}

    /**
     * The text of a vendored fixture, named by its path under {@code tests/}, such as {@code
     * ok/fibonacci}.
     */
    static String fixture(String path) {
        String name = "/grir/tests/" + path + "/expected.grir";
        InputStream stream = GrirTestSupport.class.getResourceAsStream(name);
        if (stream == null) {
            throw new AssertionError("missing fixture " + name);
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                bytes.write(buffer, 0, read);
            }
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new AssertionError(exception);
        } finally {
            try {
                stream.close();
            } catch (IOException ignored) {
                // A fixture that was read is a fixture whose stream may stay closed the cheap way.
            }
        }
    }

    /** The class file of a compilation, without defining it. */
    static GrirCompiled compile(String sourceName, String text) {
        return GrirCompiler.compile(sourceName, text, new GrirTestHost());
    }

    /** Compiles and defines a {@code .grir} text, which must compile. */
    static Class<?> define(String sourceName, String text) {
        GrirCompiled compiled = compile(sourceName, text);
        return new GrirClassLoader(GrirTestSupport.class.getClassLoader())
                .define(compiled.binaryName(), compiled.bytes());
    }

    /** Compiles and defines the fixture at {@code path}, which must compile. */
    static Class<?> defineFixture(String path) {
        return define(path + "/expected.grir", fixture(path));
    }

    /** Calls the generated module body, which is named so no grug function can collide with it. */
    static void init(Class<?> generated) {
        call(generated, GrirBody.GLOBALS_METHOD);
    }

    /** Calls a generated static method and answers its result, rethrowing what it threw. */
    static Object call(Class<?> generated, String name, Object... arguments) {
        for (Method method : generated.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == arguments.length) {
                try {
                    return method.invoke(null, arguments);
                } catch (InvocationTargetException exception) {
                    Throwable cause = exception.getCause();
                    if (cause instanceof RuntimeException) {
                        throw (RuntimeException) cause;
                    }
                    if (cause instanceof Error) {
                        throw (Error) cause;
                    }
                    throw new AssertionError(cause);
                } catch (IllegalAccessException exception) {
                    throw new AssertionError(exception);
                }
            }
        }
        throw new AssertionError(
                "no generated method named " + name + " taking " + arguments.length + " arguments");
    }

    /** The value of a generated static field, which is where a member ends up. */
    static Object field(Class<?> generated, String name) {
        try {
            return generated.getField(name).get(null);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
}
