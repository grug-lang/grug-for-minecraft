package net.grug.minecraft.core.grir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

/**
 * What a failing host call becomes: a {@link GrirRuntimeError} that names grug positions, innermost
 * frame first, and never an arbitrary Java exception escaping into the game.
 *
 * <p>The expected text is the one grug-rs's interpreter produces for the same {@code err_runtime}
 * file, which grug-tests pins, so the backend reports a mod's failure the way the language does
 * rather than the way the JVM would.
 */
class GrirRuntimeErrorTest {
    @Test
    void aHostFailureRendersGrugsTextOutermostFirst() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    _b() @1:2",
                        "helper _b()",
                        "    cause_game_fn_error() @3:4");

        GrirRuntimeError error = assertThrows(GrirRuntimeError.class, () -> run(text, "a"));

        assertEquals(
                "    called from a (micro.grir:1:2)\n"
                        + "    called from _b (micro.grir:3:4)\n"
                        + "Runtime Error: game fn error",
                error.getMessage());
        assertEquals(2, error.frameCount());
        assertEquals("_b", error.frame(0).function());
        assertEquals(3, error.frame(0).line());
        assertEquals(4, error.frame(0).column());
        assertEquals("a", error.frame(1).function());
        assertEquals(1, error.frame(1).line());
        assertEquals(2, error.frame(1).column());
        assertEquals("micro.grir", error.frame(0).sourceName());
        assertTrue(error.getCause() instanceof IllegalStateException);
    }

    @Test
    void aFailureInTheModuleBodyNamesInitAsItsFunction() {
        String text =
                String.join(
                        "\n",
                        "t1: bool = cause_game_fn_error() @1:1",
                        "member flag: bool = t1",
                        "",
                        "export a()",
                        "    nothing()");

        GrirRuntimeError error = assertThrows(GrirRuntimeError.class, () -> run(text, "a"));

        assertEquals(
                "    called from init_globals (micro.grir:1:1)\nRuntime Error: game fn error",
                error.getMessage());
        assertEquals(1, error.frameCount());
        assertEquals("init_globals", error.frame(0).function());
    }

    @Test
    void anInstructionWithoutAPositionInheritsThePreviousOne() {
        String text =
                String.join(
                        "\n", "export a()", "    t1: number = 1 @5:6", "    cause_game_fn_error()");

        GrirRuntimeError error = assertThrows(GrirRuntimeError.class, () -> run(text, "a"));

        assertEquals(
                "    called from a (micro.grir:5:6)\nRuntime Error: game fn error",
                error.getMessage());
    }

    @Test
    void aFailureDoesNotStopTheNextCallIntoTheSameClass() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    cause_game_fn_error()",
                        "export b()",
                        "    nothing()");

        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.define("micro.grir", text);
        GrirTestSupport.init(generated);
        assertThrows(GrirRuntimeError.class, () -> GrirTestSupport.call(generated, "a"));

        assertNull(GrirTestSupport.call(generated, "b"));
        assertEquals(Arrays.asList("cause_game_fn_error()", "nothing()"), GrirTestHost.calls());
    }

    @Test
    void aFailureWithoutAMessageStillReadsAsRuntimeError() {
        String text = String.join("\n", "export a()", "    cause_silent_error() @2:3");

        GrirRuntimeError error = assertThrows(GrirRuntimeError.class, () -> run(text, "a"));

        assertEquals("    called from a (micro.grir:2:3)\nRuntime Error: null", error.getMessage());
    }

    @Test
    void anUnprintableFailureIsNotRenderedWhileTheErrorIsBuilt() {
        String text = String.join("\n", "export a()", "    cause_unprintable_error() @2:3");

        GrirRuntimeError error = assertThrows(GrirRuntimeError.class, () -> run(text, "a"));

        assertEquals("    called from a (micro.grir:2:3)\nRuntime Error: null", error.getMessage());
    }

    @Test
    void aComparisonThatThrowsNamesItsOwnPositionNotTheCallsThatProducedIt() {
        String text =
                String.join(
                        "\n",
                        "export a() bool",
                        "    t1: string = _s() @2:5",
                        "    t2: bool = eq t1 t1 @3:5",
                        "    return t2",
                        "helper _s() string");

        GrirRuntimeError error = assertThrows(GrirRuntimeError.class, () -> run(text, "a"));

        assertEquals(1, error.frameCount());
        assertEquals(3, error.frame(0).line());
        assertEquals(5, error.frame(0).column());
        assertEquals("a", error.frame(0).function());
    }

    @Test
    void framingAnExistingErrorLeavesTheOriginalAlone() {
        GrirRuntimeError original =
                new GrirRuntimeError(
                        "a.grir",
                        new IllegalStateException("boom"),
                        "a",
                        GrirRuntimeError.position(1, 1));

        GrirRuntimeError framed =
                GrirRuntimeError.frame(original, "b.grir", "b", GrirRuntimeError.position(2, 2));

        assertNotSame(original, framed);
        assertEquals(1, original.frameCount());
        assertEquals(2, framed.frameCount());
        assertEquals("a", framed.frame(0).function());
        assertEquals("b", framed.frame(1).function());
        assertSame(original.getCause(), framed.getCause());
        assertEquals("    called from a (a.grir:1:1)\nRuntime Error: boom", original.getMessage());
    }

    @Test
    void aRuntimeErrorFromAHostPassesThroughAndGainsAFrame() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    _b() @2:3",
                        "helper _b()",
                        "    cause_runtime_error() @4:5");

        GrirRuntimeError error = assertThrows(GrirRuntimeError.class, () -> run(text, "a"));

        assertEquals(
                "    called from a (micro.grir:2:3)\n"
                        + "    called from _b (micro.grir:4:5)\n"
                        + "    called from host_entry (host.grir:7:8)\n"
                        + "Runtime Error: inner failure",
                error.getMessage());
        assertEquals(3, error.frameCount());
    }

    @Test
    void thePinnedHostFrameTextsRenderWithoutAPosition() {
        String gameFn = "err_runtime/game_fn_error/input-V.grug";
        assertPinned(
                String.join(
                        "\n",
                        "    called from a (" + gameFn + ":13:9)",
                        "    called from call_on_b_fn_number",
                        "    called from b (" + gameFn + ":27:15)",
                        "Runtime Error: Utils_cause_game_fn_error(): Example game function error",
                        "27 $ utils.cause_game_fn_error_generic(\"hello\")"),
                hostChain(
                        gameFn,
                        "b",
                        27,
                        15,
                        "call_on_b_fn_number",
                        "a",
                        13,
                        9,
                        "Utils_cause_game_fn_error(): Example game function error"),
                "27",
                "utils.cause_game_fn_error_generic(\"hello\")");

        String onFnCalls = "err_runtime/on_fn_calls_erroring_on_fn/input-E.grug";
        assertPinned(
                String.join(
                        "\n",
                        "    called from a (" + onFnCalls + ":2:5)",
                        "    called from call_on_b_fn",
                        "    called from b (" + onFnCalls + ":7:5)",
                        "Runtime Error: cause_game_fn_error(): Example game function error",
                        "7 $ cause_game_fn_error()"),
                hostChain(
                        onFnCalls,
                        "b",
                        7,
                        5,
                        "call_on_b_fn",
                        "a",
                        2,
                        5,
                        "cause_game_fn_error(): Example game function error"),
                "7",
                "cause_game_fn_error()");

        String onFnMethodCalls = "err_runtime/on_fn_method_calls_erroring_on_fn/input-E.grug";
        assertPinned(
                String.join(
                        "\n",
                        "    called from a (" + onFnMethodCalls + ":3:7)",
                        "    called from call_on_b_fn",
                        "    called from b (" + onFnMethodCalls + ":8:5)",
                        "Runtime Error: cause_game_fn_error(): Example game function error",
                        "8 $ cause_game_fn_error()"),
                hostChain(
                        onFnMethodCalls,
                        "b",
                        8,
                        5,
                        "call_on_b_fn",
                        "a",
                        3,
                        7,
                        "cause_game_fn_error(): Example game function error"),
                "8",
                "cause_game_fn_error()");

        String reentrant = "err_runtime/reentrant_error_handler_second_error/input-E.grug";
        assertPinned(
                String.join(
                        "\n",
                        "    called from a (" + reentrant + ":2:5)",
                        "    called from cause_game_fn_error",
                        "    called from b (" + reentrant + ":8:5)",
                        "Runtime Error: cause_game_fn_error(): Example game function error",
                        "8 $ cause_game_fn_error()"),
                hostChain(
                        reentrant,
                        "b",
                        8,
                        5,
                        "cause_game_fn_error",
                        "a",
                        2,
                        5,
                        "cause_game_fn_error(): Example game function error"),
                "8",
                "cause_game_fn_error()");
    }

    /**
     * The chain one of the pinned cases produces: the innermost generated frame, the host entry
     * that called it, and the export that called the host entry.
     */
    private static GrirRuntimeError hostChain(
            String source,
            String inner,
            int innerLine,
            int innerColumn,
            String host,
            String outer,
            int outerLine,
            int outerColumn,
            String message) {
        GrirRuntimeError error =
                new GrirRuntimeError(
                        source,
                        new IllegalStateException(message),
                        inner,
                        GrirRuntimeError.position(innerLine, innerColumn));
        return GrirRuntimeError.hostFrame(error, host)
                .addFrame(source, outer, GrirRuntimeError.position(outerLine, outerColumn));
    }

    /** Compares the whole text, including the tail the caller with the {@code .grug} appends. */
    private static void assertPinned(
            String pinned, GrirRuntimeError error, String line, String sourceLine) {
        assertEquals(3, error.frameCount());
        assertTrue(error.frame(1).isHost());
        assertNull(error.frame(1).sourceName());
        assertEquals(0, error.frame(1).line());
        assertEquals(0, error.frame(1).column());
        assertEquals(pinned, error.getMessage() + "\n" + line + " $ " + sourceLine);
    }

    @Test
    void aPackedPositionKeepsItsLineAndColumn() {
        long position = GrirRuntimeError.position(12, 34);

        assertEquals(12, GrirRuntimeError.lineOf(position));
        assertEquals(34, GrirRuntimeError.columnOf(position));
        assertEquals(0, GrirRuntimeError.lineOf(0));
        assertEquals(0, GrirRuntimeError.columnOf(0));
    }

    @Test
    void addFrameAnswersTheSameErrorSoAHandlerCanThrowIt() {
        GrirRuntimeError error =
                new GrirRuntimeError(
                        "x.grir",
                        new IllegalStateException("bad"),
                        "a",
                        GrirRuntimeError.position(1, 2));

        assertSame(error, error.addFrame("y.grir", "b", GrirRuntimeError.position(3, 4)));
        assertEquals(2, error.frameCount());
        assertEquals("b", error.frame(1).function());
        assertEquals("y.grir", error.frame(1).sourceName());
        assertEquals(1, error.frame(0).line());
        assertEquals("x.grir", error.frame(0).sourceName());
    }

    private static void run(String text, String... exports) {
        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.define("micro.grir", text);
        GrirTestSupport.init(generated);
        for (String export : exports) {
            GrirTestSupport.call(generated, export);
        }
    }
}
