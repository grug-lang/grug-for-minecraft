package net.grug.minecraft.core.grir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Runs the vendored golden files, which are the {@code expected.grir} of grug-tests whose {@code
 * expected.json} and reference game run say what each one does.
 *
 * <p>Each fixture is compiled, its module body is run once, and then its exports are called in the
 * order the grug test calls them; the calls the host stub recorded are the assertion. The files are
 * copied byte for byte, so a change to the emitter's format reaches these tests unedited.
 */
class GrirFixtureTest {
    @Test
    void theFibonacciFixtureComputesFiftyFive() {
        run("ok/fibonacci", "a");
        assertEquals(Arrays.asList("initialize(55.0)"), GrirTestHost.calls());
    }

    @Test
    void aWhileLoopThatEntersAndOneThatDoesNotBehaveAlike() {
        assertEquals(
                Arrays.asList("nothing()", "get_false()", "nothing()"),
                run("ok/bool_zero_extended_while_statement", "a"));
        assertEquals(Arrays.asList("nothing()", "nothing()"), run("ok/while_false", "a"));
    }

    @Test
    void nestedLoopsBreakAndContinueAtTheirOwnLevel() {
        assertEquals(
                Arrays.asList("nothing()", "nothing()", "nothing()"), run("ok/nested_break", "a"));
        assertEquals(Arrays.asList("nothing()", "nothing()"), run("ok/nested_continue", "a"));
    }

    @Test
    void aShortCircuitingAndOrEvaluatesItsLeftSideOnly() {
        assertEquals(Arrays.asList("initialize_bool(false)"), run("ok/and_short_circuit", "a"));
        assertEquals(Arrays.asList("initialize_bool(true)"), run("ok/or_short_circuit", "a"));
        assertEquals(Arrays.asList("initialize_bool(true)"), run("ok/and_true", "a"));
        assertEquals(Arrays.asList("initialize_bool(true)"), run("ok/or_true_1", "a"));
    }

    @Test
    void branchesTakeThePathTheirConditionChooses() {
        assertEquals(Arrays.asList("nothing()", "nothing()", "nothing()"), run("ok/if_true", "a"));
        assertEquals(Arrays.asList("nothing()", "nothing()"), run("ok/if_false", "a"));
        assertEquals(
                Arrays.asList("nothing()", "nothing()", "nothing()"), run("ok/else_true", "a"));
    }

    @Test
    void aLocalRedeclaredInSiblingIfStatementsGetsOneSlotPerName() {
        assertEquals(
                Arrays.asList("initialize(42.0)", "initialize(69.0)"),
                run("ok/variable_does_not_shadow_in_different_if_statement", "a"));
    }

    @Test
    void aVoidFunctionMayReturnEarlyAndLeaveUnreachableCodeBehind() {
        assertEquals(Arrays.asList("nothing()"), run("ok/void_function_early_return", "a"));
        assertEquals(
                Arrays.asList("nothing()", "nothing()"),
                run("ok/helper_fn_returning_void_has_no_return", "a"));
        assertEquals(Arrays.asList("nothing()"), run("ok/helper_fn_called_in_if", "a"));
    }

    @Test
    void stringsCompareByValueAndKeepTheirEscapes() {
        assertEquals(Arrays.asList("initialize_bool(true)"), run("ok/string_eq_true", "a"));
        assertEquals(Arrays.asList("initialize_bool(true)"), run("ok/string_ne_true", "a"));
        assertEquals(
                Arrays.asList("talk(\"foo\",\"bar\",\"bar\",\"baz\")"),
                run("ok/string_duplicate", "a"));
        assertEquals(
                Arrays.asList("has_string(\"foo\")"), run("ok/string_returned_by_helper_fn", "a"));
        assertEquals(Arrays.asList("say(\"foo\")"), run("ok/pass_string_argument_to_game_fn", "a"));

        Class<?> escaped = GrirTestSupport.defineFixture("ok/string_with_escapes");
        GrirTestSupport.init(escaped);
        assertEquals("a\"b\\c\td\ne\rf", GrirTestSupport.field(escaped, "foo"));

        Class<?> unprintable = GrirTestSupport.defineFixture("ok/unprintable_character_in_string");
        GrirTestSupport.init(unprintable);
        assertEquals("a\u0007b", GrirTestSupport.field(unprintable, "foo"));
    }

    @Test
    void idsCompareByValueAndSurviveReassignment() {
        assertEquals(
                Arrays.asList("me()", "me()", "initialize_bool(true)"),
                run("ok/id_binary_expr_true", "a"));
        assertEquals(
                Arrays.asList("me()", "me()", "initialize_bool(false)"),
                run("ok/id_binary_expr_false", "a"));
        assertEquals(
                Arrays.asList("get_opponent()", "get_opponent()"),
                run("ok/local_id_can_be_reassigned", "a"));
    }

    @Test
    void globalsAreInitializedInOrderAndMayCallTheHost() {
        assertEquals(
                Arrays.asList("initialize(420.0)", "initialize(1337.0)"), run("ok/globals", "a"));
        assertEquals(Arrays.asList("initialize(14.0)"), run("ok/global_parentheses", "a"));
        assertEquals(
                Arrays.asList("initialize(5.0)"), run("ok/global_can_use_earlier_global", "a"));
        assertEquals(Arrays.asList("initialize(-2.0)"), run("ok/global_containing_negation", "a"));
        assertEquals(Arrays.asList("max(43.0,69.0)"), run("ok/write_to_global_variable", "a"));
        assertEquals(Arrays.asList("sin(4.0)"), run("ok/f32_global_variable", "a"));
        assertEquals(
                Arrays.asList("get_false()", "set_is_happy(false)"),
                run("ok/bool_returned_global", "a"));
        assertEquals(Arrays.asList("new()"), run("ok/global_calls_method"));
    }

    @Test
    void aGenericInstanceSelectsTheEntryWithoutBeingPassedAtRuntime() {
        assertEquals(Arrays.asList("new()", "push(40,7.0)"), run("ok/generic_static_method", "a"));
        assertTrue(GrirTestHost.resolutions().contains("new[number]"));
        assertTrue(GrirTestHost.resolutions().contains("push[number]"));

        assertEquals(
                Arrays.asList("me()", "get_position(7)", "box(10)", "get(20)", "set_position(30)"),
                run("ok/opaque_id_as_generic", "a"));
        assertTrue(GrirTestHost.resolutions().contains("box[Position]"));
        assertTrue(GrirTestHost.resolutions().contains("get[Position]"));

        assertEquals(Arrays.asList("default()"), run("ok/verify_constraints_3"));
        assertTrue(GrirTestHost.resolutions().contains("default[Pair[number,string]]"));
    }

    @Test
    void aBoolExpressionReadsEachOperandOnceAndShortCircuitsOnItsShape() {
        assertEquals(
                Arrays.asList(
                        "has_resource(\"ok/entity_and_resource_as_subexpression/foo.txt\")",
                        "has_string(\"bar\")",
                        "has_entity(\"ok:baz\")",
                        "initialize_bool(true)"),
                run("ok/entity_and_resource_as_subexpression", "a"));
    }

    @Test
    void aFinishedErrorDoesNotLeakIntoTheNextCall() {
        GrirTestHost.reset();
        Class<?> generated =
                GrirTestSupport.defineFixture("err_runtime/finished_error_does_not_leak");
        GrirTestSupport.init(generated);

        GrirRuntimeError error = null;
        try {
            GrirTestSupport.call(generated, "a");
        } catch (GrirRuntimeError raised) {
            error = raised;
        }
        assertEquals(
                "    called from a (err_runtime/finished_error_does_not_leak/expected.grir:4:5)\n"
                        + "Runtime Error: game fn error",
                error == null ? "nothing was thrown" : error.getMessage());

        GrirTestSupport.call(generated, "b");
        assertEquals(
                Arrays.asList("get_opponent()", "cause_game_fn_error()", "nothing()"),
                GrirTestHost.calls());
    }

    private static List<String> run(String path, String... exports) {
        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.defineFixture(path);
        GrirTestSupport.init(generated);
        for (String export : exports) {
            GrirTestSupport.call(generated, export);
        }
        return new ArrayList<String>(GrirTestHost.calls());
    }
}
