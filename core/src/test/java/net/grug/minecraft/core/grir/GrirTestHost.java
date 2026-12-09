package net.grug.minecraft.core.grir;

import org.objectweb.asm.Type;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * The host a fixture compiles and runs against: static methods on this class stand in for the game,
 * so a generated class in the default package can invoke them, and each one records what it was
 * called with.
 *
 * <p>The names are the {@code .grir} names. A call that the resolver maps to a method with another
 * Java name, which only {@code new} and {@code default} need because Java reserves them, records
 * the {@code .grir} name so an expectation reads like the fixture.
 */
public final class GrirTestHost implements GrirHost {
    /** The id every entity-shaped value carries. */
    public static final long OPPONENT = 7;

    /** The id {@code get_position} answers. */
    public static final long POSITION = 10;

    /** The id {@code box} answers. */
    public static final long BOXED = 20;

    /** The id {@code get} answers. */
    public static final long UNBOXED = 30;

    /** The id {@code new} answers. */
    public static final long VECTOR = 40;

    /** The id {@code default} answers. */
    public static final long DEFAULT = 42;

    private static final List<String> CALLS = new ArrayList<String>();
    private static final List<String> RESOLUTIONS = new ArrayList<String>();

    /** Forgets everything an earlier test recorded. */
    static void reset() {
        CALLS.clear();
        RESOLUTIONS.clear();
        Generics.reset();
    }

    /** What the host functions were called with, in the order the code called them. */
    static List<String> calls() {
        return CALLS;
    }

    /** What the compiler resolved, named with the generic instance it selected. */
    static List<String> resolutions() {
        return RESOLUTIONS;
    }

    @Override
    public Call resolve(String name, List<String> genericArguments) {
        String method =
                "new".equals(name) ? "newValue" : "default".equals(name) ? "defaultValue" : name;
        Method found = method(method);
        if (found == null) {
            return null;
        }
        RESOLUTIONS.add(
                genericArguments.isEmpty()
                        ? name
                        : name + "[" + String.join(",", genericArguments) + "]");
        return new StubCall(name, found);
    }

    private static Method method(String name) {
        for (Method method : GrirTestHost.class.getMethods()) {
            if (method.getDeclaringClass() == GrirTestHost.class && method.getName().equals(name)) {
                return method;
            }
        }
        return null;
    }

    /** What a host function records about the generic instance the code selected for it. */
    static final class Generics {
        private static String expected;

        private Generics() {}

        /** Makes a call with no generic arguments select this instance, or fail to resolve. */
        static void expect(String type) {
            expected = type;
        }

        static void reset() {
            expected = null;
        }

        static boolean matches(List<String> generics) {
            return expected != null && generics.size() == 1 && expected.equals(generics.get(0));
        }

        static boolean absent(List<String> generics) {
            return generics.isEmpty();
        }
    }

    private static void record(String name, Object... arguments) {
        StringBuilder call = new StringBuilder(name).append('(');
        for (int index = 0; index < arguments.length; index++) {
            if (index > 0) {
                call.append(',');
            }
            Object argument = arguments[index];
            if (argument instanceof String) {
                call.append('"').append(argument).append('"');
            } else {
                call.append(argument);
            }
        }
        CALLS.add(call.append(')').toString());
    }

    public static void initialize(double value) {
        record("initialize", Double.valueOf(value));
    }

    public static void initialize_bool(boolean value) {
        record("initialize_bool", Boolean.valueOf(value));
    }

    public static void nothing() {
        record("nothing");
    }

    public static boolean get_false() {
        record("get_false");
        return false;
    }

    /** A string that is equal to {@code "foo"} but is not the interned constant. */
    public static String fresh_string() {
        record("fresh_string");
        return new String("foo");
    }

    public static boolean count() {
        record("count");
        return true;
    }

    public static long get_opponent() {
        record("get_opponent");
        return OPPONENT;
    }

    public static long me() {
        record("me");
        return OPPONENT;
    }

    public static void talk(String first, String second, String third, String fourth) {
        record("talk", first, second, third, fourth);
    }

    public static void say(String value) {
        record("say", value);
    }

    public static double sin(double value) {
        record("sin", Double.valueOf(value));
        return 0;
    }

    public static double max(double first, double second) {
        record("max", Double.valueOf(first), Double.valueOf(second));
        return Math.max(first, second);
    }

    public static boolean has_resource(String value) {
        record("has_resource", value);
        return true;
    }

    public static boolean has_string(String value) {
        record("has_string", value);
        return true;
    }

    public static boolean has_entity(String value) {
        record("has_entity", value);
        return true;
    }

    public static long get_position(long value) {
        record("get_position", Long.valueOf(value));
        return POSITION;
    }

    public static void set_position(long value) {
        record("set_position", Long.valueOf(value));
    }

    public static long box(long value) {
        record("box", Long.valueOf(value));
        return BOXED;
    }

    public static long get(long value) {
        record("get", Long.valueOf(value));
        return UNBOXED;
    }

    public static long newValue() {
        record("new");
        return VECTOR;
    }

    public static void push(long vector, double value) {
        record("push", Long.valueOf(vector), Double.valueOf(value));
    }

    public static long defaultValue() {
        record("default");
        return DEFAULT;
    }

    public static void set_is_happy(boolean value) {
        record("set_is_happy", Boolean.valueOf(value));
    }

    public static boolean cause_game_fn_error() {
        record("cause_game_fn_error");
        throw new IllegalStateException("game fn error");
    }

    /** A failure whose message is null, which a host may raise just as well. */
    public static boolean cause_silent_error() {
        record("cause_silent_error");
        throw new IllegalStateException();
    }

    /** A failure whose own text cannot be rendered, which a buggy host exception may be. */
    public static boolean cause_unprintable_error() {
        record("cause_unprintable_error");
        throw new UnprintableFailure();
    }

    private static final class UnprintableFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;

        @Override
        public String toString() {
            throw new IllegalStateException("cannot render this failure");
        }
    }

    /** A grug error from a host entry that itself called generated code. */
    public static boolean cause_runtime_error() {
        record("cause_runtime_error");
        throw new GrirRuntimeError(
                "host.grir",
                new IllegalStateException("inner failure"),
                "host_entry",
                GrirRuntimeError.position(7, 8));
    }

    /** One resolved host method, with the storage classes its Java signature implies. */
    private static final class StubCall implements Call {
        private final String grugName;
        private final Method method;
        private final List<GrirStorage> parameters = new ArrayList<GrirStorage>();
        private final GrirStorage returnType;

        StubCall(String grugName, Method method) {
            this.grugName = grugName;
            this.method = method;
            for (Class<?> parameter : method.getParameterTypes()) {
                parameters.add(storage(parameter));
            }
            this.returnType = storage(method.getReturnType());
        }

        private static GrirStorage storage(Class<?> type) {
            if (type == double.class) {
                return GrirStorage.NUMBER;
            }
            if (type == boolean.class) {
                return GrirStorage.BOOL;
            }
            if (type == String.class) {
                return GrirStorage.STRING;
            }
            if (type == long.class) {
                return GrirStorage.ID;
            }
            if (type == void.class) {
                return null;
            }
            throw new IllegalArgumentException("unsupported host parameter type " + type);
        }

        @Override
        public List<GrirStorage> parameters() {
            return parameters;
        }

        @Override
        public GrirStorage returnType() {
            return returnType;
        }

        @Override
        public String owner() {
            return Type.getInternalName(GrirTestHost.class);
        }

        @Override
        public String name() {
            return method.getName();
        }

        @Override
        public String descriptor() {
            return Type.getMethodDescriptor(method);
        }

        @Override
        public String toString() {
            return grugName;
        }
    }
}
