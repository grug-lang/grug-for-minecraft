package net.grug.minecraft.core.grir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Behaviours the vendored files cannot show, written as small {@code .grir} texts with an exact
 * expectation.
 *
 * <p>A vendored short-circuit file proves nothing about evaluation order, because the right side it
 * skips divides by zero and a double division by zero is infinity rather than a failure. The test
 * here puts a host call that throws on the right side instead, so a right operand that ran would be
 * impossible to miss.
 */
class GrirBehaviourTest {
    @Test
    void aShortCircuitingAndDoesNotRunItsRightSide() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: bool = false @1:1",
                        "    ifnot t1 goto L1",
                        "    t3: bool = cause_game_fn_error() @1:2",
                        "    ifnot t3 goto L1",
                        "    t2: bool = true",
                        "    goto L2",
                        "L1:",
                        "    t2: bool = false",
                        "L2:",
                        "    initialize_bool(t2)");

        assertEquals(Arrays.asList("initialize_bool(false)"), run(text, "a"));
    }

    @Test
    void aShortCircuitingOrDoesNotRunItsRightSide() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: bool = true @1:1",
                        "    if t1 goto L1",
                        "    t3: bool = cause_game_fn_error() @1:2",
                        "    if t3 goto L1",
                        "    t2: bool = false",
                        "    goto L2",
                        "L1:",
                        "    t2: bool = true",
                        "L2:",
                        "    initialize_bool(t2)");

        assertEquals(Arrays.asList("initialize_bool(true)"), run(text, "a"));
    }

    @Test
    void aWhileLoopRunsUntilItsConditionIsFalse() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: number = 0",
                        "    local i: number = t1",
                        "L1:",
                        "    t2: number = 5",
                        "    t3: bool = lt i t2",
                        "    ifnot t3 goto L2",
                        "    t4: number = 1",
                        "    t5: number = add i t4",
                        "    i = t5",
                        "    goto L1",
                        "L2:",
                        "    initialize(i)");

        assertEquals(Arrays.asList("initialize(5.0)"), run(text, "a"));
    }

    @Test
    void subtractionMultiplicationDivisionAndNegationActOnNumbers() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: number = 7",
                        "    t2: number = 2",
                        "    t3: number = div t1 t2",
                        "    initialize(t3)",
                        "    t4: number = sub t1 t2",
                        "    initialize(t4)",
                        "    t5: number = mul t1 t2",
                        "    initialize(t5)",
                        "    t6: number = neg t1",
                        "    initialize(t6)");

        assertEquals(
                Arrays.asList(
                        "initialize(3.5)",
                        "initialize(5.0)",
                        "initialize(14.0)",
                        "initialize(-7.0)"),
                run(text, "a"));
    }

    @Test
    void everyComparisonKeepsTheSenseOfItsOperator() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: number = 1",
                        "    t2: number = 2",
                        "    t3: number = add t1 t1",
                        "    t4: bool = lt t1 t2",
                        "    initialize_bool(t4)",
                        "    t5: bool = lt t2 t1",
                        "    initialize_bool(t5)",
                        "    t6: bool = le t1 t3",
                        "    initialize_bool(t6)",
                        "    t7: bool = le t2 t1",
                        "    initialize_bool(t7)",
                        "    t8: bool = gt t2 t1",
                        "    initialize_bool(t8)",
                        "    t9: bool = gt t1 t2",
                        "    initialize_bool(t9)",
                        "    t10: bool = ge t1 t3",
                        "    initialize_bool(t10)",
                        "    t11: bool = ge t1 t2",
                        "    initialize_bool(t11)",
                        "    t12: bool = eq t1 t1",
                        "    initialize_bool(t12)",
                        "    t13: bool = ne t1 t2",
                        "    initialize_bool(t13)",
                        "    t14: number = 0",
                        "    t15: number = div t14 t14",
                        "    t16: bool = lt t15 t1",
                        "    initialize_bool(t16)",
                        "    t17: bool = gt t15 t1",
                        "    initialize_bool(t17)",
                        "    t18: bool = eq t15 t15",
                        "    initialize_bool(t18)",
                        "    t19: bool = ne t15 t15",
                        "    initialize_bool(t19)");

        assertEquals(
                Arrays.asList(
                        "initialize_bool(true)",
                        "initialize_bool(false)",
                        "initialize_bool(true)",
                        "initialize_bool(false)",
                        "initialize_bool(true)",
                        "initialize_bool(false)",
                        "initialize_bool(false)",
                        "initialize_bool(false)",
                        "initialize_bool(true)",
                        "initialize_bool(true)",
                        "initialize_bool(false)",
                        "initialize_bool(false)",
                        "initialize_bool(false)",
                        "initialize_bool(true)"),
                run(text, "a"));
    }

    @Test
    void equalityOnBoolsStringsAndIdsKeepsTheSenseOfItsOperator() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: bool = true",
                        "    t2: bool = eq t1 t1",
                        "    initialize_bool(t2)",
                        "    t3: bool = ne t1 t1",
                        "    initialize_bool(t3)",
                        "    t4: string = fresh_string()",
                        "    t5: string = \"foo\"",
                        "    t6: bool = eq t4 t5",
                        "    initialize_bool(t6)",
                        "    t7: bool = ne t4 t5",
                        "    initialize_bool(t7)",
                        "    t8: id = me()",
                        "    t9: id = me()",
                        "    t10: bool = eq t8 t9",
                        "    initialize_bool(t10)",
                        "    t11: bool = ne t8 t9",
                        "    initialize_bool(t11)");

        assertEquals(
                Arrays.asList(
                        "initialize_bool(true)",
                        "initialize_bool(false)",
                        "fresh_string()",
                        "initialize_bool(true)",
                        "initialize_bool(false)",
                        "me()",
                        "me()",
                        "initialize_bool(true)",
                        "initialize_bool(false)"),
                run(text, "a"));
    }

    @Test
    void notNegatesABoolAndLeavesANumberAlone() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: bool = true",
                        "    t2: bool = not t1",
                        "    initialize_bool(t2)",
                        "    t3: bool = not t2",
                        "    initialize_bool(t3)");

        assertEquals(
                Arrays.asList("initialize_bool(false)", "initialize_bool(true)"), run(text, "a"));
    }

    @Test
    void aDiscardedCallPopsItsResultAtTheWidthOfItsStorageClass() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    sin(1)",
                        "    get_false()",
                        "    _s()",
                        "    get_opponent()",
                        "    nothing()",
                        "helper _s() string",
                        "    t1: string = \"x\"",
                        "    return t1");

        assertEquals(
                Arrays.asList("sin(1.0)", "get_false()", "get_opponent()", "nothing()"),
                run(text, "a"));
    }

    @Test
    void everyStorageClassCrossesTheParameterAndReturnBoundary() {
        String text =
                String.join(
                        "\n",
                        "export a(n: number, b: bool, s: string, i: id)",
                        "    t1: number = _num(n)",
                        "    initialize(t1)",
                        "    t2: bool = _bool(b)",
                        "    initialize_bool(t2)",
                        "    t3: string = _str(s)",
                        "    say(t3)",
                        "    t4: id = _id(i)",
                        "    set_position(t4)",
                        "helper _num(n: number) number",
                        "    return n",
                        "helper _bool(b: bool) bool",
                        "    return b",
                        "helper _str(s: string) string",
                        "    return s",
                        "helper _id(i: id) id",
                        "    return i");

        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.define("micro.grir", text);
        GrirTestSupport.init(generated);
        GrirTestSupport.call(
                generated, "a", Double.valueOf(2.5), Boolean.TRUE, "hi", Long.valueOf(9));

        assertEquals(
                Arrays.asList(
                        "initialize(2.5)",
                        "initialize_bool(true)",
                        "say(\"hi\")",
                        "set_position(9)"),
                GrirTestHost.calls());
    }

    /**
     * Not a file grug-rs would emit: it rejects a value-returning function whose last line is not a
     * {@code return}, so every well-formed body ends in a return and this default is dead code that
     * keeps the verifier satisfied and the branch covered. The zero of each storage class is the
     * shape the JVM needs, not a value grug defines.
     */
    @Test
    void aFunctionWithoutAReturnFallsThroughToTheZeroOfItsStorageClass() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: number = _number()",
                        "    initialize(t1)",
                        "    t2: bool = _bool()",
                        "    initialize_bool(t2)",
                        "    t3: string = _string()",
                        "    has_string(t3)",
                        "    t4: id = _id()",
                        "    set_position(t4)",
                        "    _void()",
                        "    t5: number = _label()",
                        "    initialize(t5)",
                        "helper _number() number",
                        "    t1: number = 1",
                        "helper _bool() bool",
                        "    t1: bool = true",
                        "helper _string() string",
                        "    t1: string = \"x\"",
                        "helper _id() id",
                        "    t1: id = get_opponent()",
                        "helper _void()",
                        "    nothing()",
                        "helper _label() number",
                        "L1:");

        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.define("micro.grir", text);
        GrirTestSupport.init(generated);
        GrirTestSupport.call(generated, "a");

        assertEquals(
                Arrays.asList(
                        "initialize(0.0)",
                        "initialize_bool(false)",
                        "has_string(null)",
                        "get_opponent()",
                        "set_position(0)",
                        "nothing()",
                        "initialize(0.0)"),
                GrirTestHost.calls());
    }

    @Test
    void anExportNamedInitIsItsOwnMethodBesideTheModuleBody() {
        // mods/coverage exports init(), and the module body needs a method too, so the two names
        // must not be the same one or the class would have two methods with one descriptor.
        String text =
                String.join(
                        "\n",
                        "t1: number = 5",
                        "member x: number = t1",
                        "",
                        "export init()",
                        "    initialize(x)");

        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.define("micro.grir", text);
        GrirTestSupport.init(generated);
        GrirTestSupport.call(generated, "init");

        assertEquals(5.0, GrirTestSupport.field(generated, "x"));
        assertEquals(Arrays.asList("initialize(5.0)"), GrirTestHost.calls());
    }

    @Test
    void aVoidReturnTypeMayBeSpelledOut() {
        String text = String.join("\n", "export a() void", "    nothing()", "    return");

        assertEquals(Arrays.asList("nothing()"), run(text, "a"));
    }

    @Test
    void aHostKeywordFunctionIsACallableStaticMethodLikeAHelper() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: number = _seven()",
                        "    initialize(t1)",
                        "host _seven() number",
                        "    t1: number = 7",
                        "    return t1");

        assertEquals(Arrays.asList("initialize(7.0)"), run(text, "a"));
    }

    @Test
    void aCallArgumentMayBeAStringWithCommasOrACallWithGenerics() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: id = default[Pair[number, string]]()",
                        "    set_position(t1)",
                        "    t2: id = default[number, string]()",
                        "    set_position(t2)",
                        "    say(\"a,b\\\"c\")",
                        "    set_position(box[Position](me))",
                        "    set_position(default[Pair[number, string]]())");

        assertEquals(
                Arrays.asList(
                        "default()",
                        "set_position(42)",
                        "default()",
                        "set_position(42)",
                        "say(\"a,b\"c\")",
                        "me()",
                        "box(7)",
                        "set_position(20)",
                        "default()",
                        "set_position(42)"),
                run(text, "a"));
        assertTrue(GrirTestHost.resolutions().contains("default[Pair[number,string]]"));
        assertTrue(GrirTestHost.resolutions().contains("default[number,string]"));
    }

    @Test
    void carriageReturnLineEndingsAreAccepted() {
        String text = "export a()\r\n    t1: number = 3\r\n    initialize(t1)\r\n";

        assertEquals(Arrays.asList("initialize(3.0)"), run(text, "a"));
    }

    @Test
    void theModuleBodyRunsInInitRatherThanInAClassInitializer() {
        Class<?> generated = GrirTestSupport.defineFixture("ok/globals");

        assertEquals(0.0, GrirTestSupport.field(generated, "a"));
        GrirTestSupport.init(generated);
        assertEquals(420.0, GrirTestSupport.field(generated, "a"));

        boolean hasClassInitializer = false;
        for (java.lang.reflect.Method method : generated.getDeclaredMethods()) {
            if (method.getName().equals("<clinit>")) {
                hasClassInitializer = true;
            }
        }
        assertFalse(hasClassInitializer);
    }

    @Test
    void aMemberInitializerMayCallTheHostBeforeAnyExportRuns() {
        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.defineFixture("ok/global_calls_method");
        GrirTestSupport.init(generated);

        assertEquals(Arrays.asList("new()"), GrirTestHost.calls());
        assertEquals(40L, GrirTestSupport.field(generated, "x"));
    }

    @Test
    void anEmptyBodyAndABodyOfLabelsAloneBothCompileToAReturn() {
        assertEquals(Arrays.asList(), run("export a()", "a"));
        assertEquals(Arrays.asList(), run("export a()\nL1:", "a"));
    }

    @Test
    void aDiscardedCallKeepsAnAssignmentSignInsideItsStringArgument() {
        assertEquals(Arrays.asList("say(\"a = b\")"), run("export a()\n    say(\"a = b\")", "a"));
    }

    @Test
    void aLocalStringKeepsAnAssignmentSignInsideItsValue() {
        assertEquals(
                Arrays.asList("say(\"a = b\")"),
                run("export a()\n    local s: string = \"a = b\"\n    say(s)", "a"));
    }

    @Test
    void aLocalNamedLikeATempKeepsItsOwnValue() {
        String text =
                String.join(
                        "\n",
                        "export a(n: number) number",
                        "    local t1: number = n",
                        "    t2: number = 6",
                        "    local y: number = t2",
                        "    initialize(y)",
                        "    return t1");

        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.define("micro.grir", text);

        assertEquals(5.0, GrirTestSupport.call(generated, "a", 5.0));
        assertEquals(Arrays.asList("initialize(6.0)"), GrirTestHost.calls());
    }

    @Test
    void twoSourceNamesThatSanitizeAlikeGetDifferentClassNames()
            throws ReflectiveOperationException {
        String text = String.join("\n", "export a() number", "    return 1");
        GrirCompiled dashed = GrirTestSupport.compile("a-b.grir", text);
        GrirCompiled underscored = GrirTestSupport.compile("a_b.grir", text);

        assertNotEquals(dashed.binaryName(), underscored.binaryName());
        GrirClassLoader loader = new GrirClassLoader(GrirTestSupport.class.getClassLoader());
        Class<?> first = loader.define(dashed.binaryName(), dashed.bytes());
        Class<?> second = loader.define(underscored.binaryName(), underscored.bytes());

        assertSame(first, loader.loadClass(dashed.binaryName()));
        assertSame(second, loader.loadClass(underscored.binaryName()));
        assertEquals(1.0, GrirTestSupport.call(first, "a"));
        assertEquals(1.0, GrirTestSupport.call(second, "a"));
    }

    @Test
    void oneSourceNameCompilesToTheSameClassNameEveryTime() {
        String text = String.join("\n", "export a() number", "    return 1");

        assertEquals(
                GrirTestSupport.compile("a/b.grir", text).binaryName(),
                GrirTestSupport.compile("a/b.grir", text).binaryName());
    }

    @Test
    void onlyTheExportsArePublicOnTheGeneratedClass() throws ReflectiveOperationException {
        String text = String.join("\n", "export a()", "    _s()", "helper _s()", "host _h()");

        Class<?> generated = GrirTestSupport.define("micro.grir", text);

        assertTrue(Modifier.isPublic(generated.getDeclaredMethod("a").getModifiers()));
        assertTrue(
                Modifier.isPublic(
                        generated.getDeclaredMethod(GrirBody.GLOBALS_METHOD).getModifiers()));
        assertTrue(Modifier.isPrivate(generated.getDeclaredMethod("_s").getModifiers()));
        assertTrue(Modifier.isPrivate(generated.getDeclaredMethod("_h").getModifiers()));
    }

    @Test
    void aStringOperandKeepsItsSpacesAndItsEscapedQuote() {
        String text =
                String.join(
                        "\n",
                        "export a() bool",
                        "    t1: bool = eq \"a b\" \"a b\"",
                        "    return t1",
                        "export b() bool",
                        "    t1: bool = eq \"a\\\"b\" \"a\\\"b\"",
                        "    return t1");

        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.define("micro.grir", text);
        GrirTestSupport.init(generated);

        assertEquals(Boolean.TRUE, GrirTestSupport.call(generated, "a"));
        assertEquals(Boolean.TRUE, GrirTestSupport.call(generated, "b"));
    }

    @Test
    void aBareReferenceToAZeroArgumentHostValueStillCallsIt() {
        String text =
                String.join("\n", "export a() bool", "    t1: bool = get_false", "    return t1");

        assertEquals(
                Boolean.FALSE,
                GrirTestSupport.call(GrirTestSupport.define("micro.grir", text), "a"));
    }

    @Test
    void aDeclarationBeforeABranchIsStillReadableAfterIt() {
        String text =
                String.join(
                        "\n",
                        "export a(b: bool) number",
                        "    local x: number = 1",
                        "    ifnot b goto L1",
                        "    x = 2",
                        "L1:",
                        "    return x");

        Class<?> generated = GrirTestSupport.define("micro.grir", text);

        assertEquals(1.0, GrirTestSupport.call(generated, "a", Boolean.FALSE));
        assertEquals(2.0, GrirTestSupport.call(generated, "a", Boolean.TRUE));
    }

    @Test
    void aTempWrittenOnEveryBranchOfADiamondIsReadableAfterIt() {
        String text =
                String.join(
                        "\n",
                        "export a(b: bool) number",
                        "    ifnot b goto L1",
                        "    t1: number = 1",
                        "    goto L2",
                        "L1:",
                        "    t1: number = 2",
                        "L2:",
                        "    return t1");

        Class<?> generated = GrirTestSupport.define("micro.grir", text);

        assertEquals(1.0, GrirTestSupport.call(generated, "a", Boolean.TRUE));
        assertEquals(2.0, GrirTestSupport.call(generated, "a", Boolean.FALSE));
    }

    private static List<String> run(String text, String... exports) {
        GrirTestHost.reset();
        Class<?> generated = GrirTestSupport.define("micro.grir", text);
        GrirTestSupport.init(generated);
        for (String export : exports) {
            GrirTestSupport.call(generated, export);
        }
        return new ArrayList<String>(GrirTestHost.calls());
    }
}
