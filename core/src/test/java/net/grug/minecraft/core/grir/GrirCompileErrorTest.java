package net.grug.minecraft.core.grir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The texts a hand-written or mis-emitted {@code .grir} file produces, so a reader of that file
 * learns what is wrong and where.
 *
 * <p>One file cannot translate at all only when the file is malformed or names something nothing
 * declares, which is a defect in the emitter rather than a mod's behaviour, so it fails the
 * compilation with the file and the line of the text.
 */
class GrirCompileErrorTest {
    @Test
    void anUnknownInstructionIsNamed() {
        assertError("    frobnicate", "unknown instruction: frobnicate");
    }

    @Test
    void theCallKeywordIsRejectedWithTheFormToWriteInstead() {
        assertError(
                "    call foo()",
                "'call' is not an instruction: write the callee alone, as f(...)");
    }

    @Test
    void anUnknownTypeNameIsNamedAgainstTheClosedVocabulary() {
        assertError("    t1: colour = 1", "unknown type name: colour");
    }

    @Test
    void aJumpToALabelNoLineDefinesFails() {
        assertError("    goto L9", "no label named L9");
    }

    @Test
    void twoLinesDefiningOneLabelFail() {
        assertError("L1:\nL1:", "duplicate label L1");
    }

    @Test
    void aCallWithTooFewArgumentsNamesTheCountItWants() {
        assertError("    initialize()", "a call to initialize takes 1 argument, not 0");
    }

    @Test
    void aCallWithTooFewArgumentsNamesThePluralCountItWants() {
        assertError("    max()", "a call to max takes 2 arguments, not 0");
    }

    @Test
    void aBareHostReferenceIsCheckedForArgumentsTheSameWayACallIs() {
        assertError("    t1: number = max", "a call to max takes 2 arguments, not 0");
    }

    @Test
    void aLocalReadAfterABranchThatMaySkipItsDeclarationFails() {
        assertError(
                "    goto L1\n    local x: number = 1\nL1:\n    initialize(x)",
                "local x is read before every path writes it");
    }

    @Test
    void aTempReadAfterABranchThatMaySkipItsDeclarationFails() {
        assertError(
                "    goto L1\n    t1: number = 1\nL1:\n    initialize(t1)",
                "temp t1 is read before every path writes it");
    }

    @Test
    void aBackEdgeThatSkipsADeclarationFails() {
        assertError(
                "    ifnot b goto L2\n    t1: number = 1\nL1:\n    return t1\nL2:\n    goto L1",
                "temp t1 is read before every path writes it",
                "export a(b: bool) number",
                5);
    }

    @Test
    void aParameterAndATempOfOneNameAreRefusedAsAmbiguous() {
        assertError(
                "    t1: number = 5\n    initialize(t1)",
                "t1 is both a temp and a local or parameter, so the read is ambiguous",
                "export a(t1: number)");
    }

    @Test
    void aLocalAndATempOfOneNameAreRefusedAsAmbiguous() {
        assertError(
                "    local t1: number = 1\n    t1: number = 5\n    initialize(t1)",
                "t1 is both a temp and a local or parameter, so the read is ambiguous");
    }

    @Test
    void anAmbiguousReadThatOnlyDeadCodeReachesIsStillRefused() {
        assertError(
                "    goto L1\n    t1: number = 5\n    initialize(t1)\nL1:\n    return",
                "t1 is both a temp and a local or parameter, so the read is ambiguous",
                "export a(t1: number)",
                4);
    }

    @Test
    void aStringLiteralPastTheConstantPoolLimitIsNamed() {
        StringBuilder literal = new StringBuilder();
        for (int index = 0; index < 70000; index++) {
            literal.append('a');
        }

        assertError(
                "    say(\"" + literal + "\")",
                "a string literal is past the JVM's 65535-byte constant pool limit");
    }

    @Test
    void aCallToAHostNameNothingDeclaresFails() {
        assertError("    nope()", "no host function named nope");
    }

    @Test
    void aCallToALocalNameNoFunctionDeclaresFails() {
        assertError("    _nope()", "no local function named _nope");
    }

    @Test
    void anUnterminatedStringFails() {
        assertError("    t1: string = \"abc", "unterminated string literal");
    }

    @Test
    void aStringThatIsOnlyAQuoteFails() {
        assertError("    t1: string = \"", "unterminated string literal");
    }

    @Test
    void aStringEndingInABackslashFails() {
        assertError("    t1: string = \"abc\\\"", "string ends with a backslash");
    }

    @Test
    void anOperandStringKeepsItsSpacesWhenItIsUnterminated() {
        assertError("    t1: bool = eq \"a b\" \"c", "unterminated string literal");
    }

    @Test
    void anOperandStringEndingInABackslashFails() {
        assertError("    t1: bool = eq \"a b\" \"c\\\"", "string ends with a backslash");
    }

    @Test
    void anOperandStringEndingInABareBackslashFails() {
        assertError("    t1: bool = eq \"a b\" \"c\\", "unterminated string literal");
    }

    @Test
    void anUnknownStringEscapeNamesTheEscape() {
        assertError("    t1: string = \"a\\qb\"", "unknown string escape: \\q");
    }

    @Test
    void aMissingValueFails() {
        assertError("    initialize(, 1)", "missing value");
    }

    @Test
    void aBinaryOperationWithOneOperandFails() {
        assertError("    t1: number = add 1", "an operation takes 2 operands");
    }

    @Test
    void aUnaryOperationWithTwoOperandsFails() {
        assertError("    t1: bool = not true false", "an operation takes 1 operands");
    }

    @Test
    void aHeaderWithoutParenthesesFails() {
        assertError(
                "",
                "function header is not 'export|helper|host name(parameters) return'",
                "export a",
                1);
    }

    @Test
    void aHeaderWhoseParenthesisComesBeforeTheNameFails() {
        assertError(
                "export a)(",
                "function header is not 'export|helper|host name(parameters) return'");
    }

    @Test
    void aParameterWithoutItsTypeFails() {
        assertError("export a(x number)", "parameter is not 'name: type'");
    }

    @Test
    void aMemberDeclaredInsideAFunctionFails() {
        assertError("    member x: number = 1", "member x is declared outside the module body");
    }

    @Test
    void anAssignmentToANameNothingDeclaresFails() {
        assertError("    x = 1", "assignment to x, which is neither a local nor a member");
    }

    @Test
    void aRedeclarationWithAnotherStorageClassFails() {
        assertError(
                "    local x: number = 1\n    local x: string = \"a\"",
                "x is redeclared with a different storage class");
    }

    @Test
    void aTempRedeclaredWithAnotherStorageClassFails() {
        assertError(
                "    t1: number = 1\n    t1: string = \"a\"",
                "t1 is redeclared with a different storage class");
    }

    @Test
    void anAssignmentDestinationThatIsNoNameFails() {
        assertError("    foo.bar = 1", "not a name: foo.bar");
    }

    @Test
    void anAssignmentSignWithoutItsTrailingSpaceIsNoSeparator() {
        assertError("    foo =1", "unknown instruction: foo =1");
    }

    @Test
    void aLastSpaceTooNearTheEndOfTheLineIsNoSeparator() {
        assertError("    1 2", "unknown instruction: 1 2");
    }

    @Test
    void aLocalDeclarationWhoseNameIsNoNameFails() {
        assertError("    local 1x: number = 1", "not a name: 1x");
    }

    @Test
    void aConditionalNeedsABool() {
        assertError(
                "    t1: number = 1\n    if t1 goto L1\nL1:",
                "a conditional needs a bool, not number",
                "export a()",
                3);
    }

    @Test
    void aReturnWithNoValueNeedsAVoidFunction() {
        assertError(
                "    return",
                "return with no value in a function returning number",
                "export a() number");
    }

    @Test
    void aReturnOfAValueNeedsAFunctionThatReturnsOne() {
        assertError("    return 1", "return of a value from a function that returns nothing");
    }

    @Test
    void aReturnOfTheWrongStorageClassFails() {
        assertError(
                "    t1: bool = true\n    return t1",
                "return of a bool value from a function returning number",
                "export a() number");
    }

    @Test
    void arithmeticNeedsNumbers() {
        assertError(
                "    t1: bool = true\n    t2: bool = add t1 t1", "add needs a number, not a bool");
    }

    @Test
    void anOperationOnTwoStorageClassesFails() {
        assertError(
                "    t1: number = 1\n    t2: bool = true\n    t3: number = add t1 t2",
                "add takes two values of one storage class, not number and bool");
    }

    @Test
    void orderingAppliesToNumbersOnlyAndSaysSoForAString() {
        assertError(
                "    t1: string = \"a\"\n    t2: bool = lt t1 t1",
                "only == and != apply to a string, not lt");
    }

    @Test
    void orderingAppliesToNumbersOnlyAndSaysSoForAnId() {
        assertError(
                "    t1: id = me()\n    t2: bool = gt t1 t1",
                "only == and != apply to a id, not gt");
    }

    @Test
    void orderingAppliesToNumbersOnlyAndSaysSoForABool() {
        assertError(
                "    t1: bool = true\n    t2: bool = le t1 t1",
                "only == and != apply to a bool, not le");
    }

    @Test
    void negationNeedsANumber() {
        assertError(
                "    t1: bool = true\n    t2: number = neg t1", "neg needs a number, not a bool");
    }

    @Test
    void notNeedsABool() {
        assertError("    t1: number = 1\n    t2: bool = not t1", "not needs a bool, not a number");
    }

    @Test
    void aHostValueThatReturnsNothingCannotBeRead() {
        assertError("    t1: number = nothing", "host value nothing returns nothing");
    }

    @Test
    void aCallThatReturnsNothingCannotBeUsedAsAValue() {
        assertError(
                "    t1: number = nothing()",
                "call to nothing returns nothing, so its value cannot be used");
    }

    @Test
    void aCallWithNoNameAtAllFails() {
        assertError("    t1: id = ()", "not a function name: ");
    }

    @Test
    void aCalleeThatIsNoNameFails() {
        assertError("    1foo()", "not a function name: 1foo");
    }

    @Test
    void aGenericInstanceWithoutItsClosingBracketFails() {
        assertError("    t1: id = new[number()", "a generic instance is 'name[type, ...]'");
    }

    @Test
    void anExtraClosingBracketInAGenericInstanceFails() {
        assertError("    t1: id = new[number]]()", "unbalanced ']' in a generic instance");
    }

    @Test
    void anUnclosedOpeningBracketInAGenericInstanceFails() {
        assertError("    t1: id = new[[number]()", "unbalanced '[' in a generic instance");
    }

    @Test
    void aGenericInstanceWithNoTypeFails() {
        assertError("    t1: id = new[]()", "empty type in a generic instance");
    }

    @Test
    void aConditionalWithoutItsGotoFails() {
        assertError(
                "    t1: bool = true\n    if t1 L1",
                "a conditional is 'if|ifnot value goto label'");
    }

    @Test
    void aDeclarationWithoutItsColonFails() {
        assertError("    local x = 1", "a declaration is 'name: type'");
    }

    @Test
    void aNameWithAPunctuationMarkIsNoReference() {
        assertError("    t1: number = foo.bar", "unknown instruction: foo.bar");
    }

    @Test
    void aLabelWithASpaceIsNoLabel() {
        assertError("    L 1:", "unknown instruction: L 1:");
    }

    @Test
    void aColonAloneIsNoLabel() {
        assertError("    :", "unknown instruction: :");
    }

    @Test
    void aCallWithAnUnterminatedStringArgumentFails() {
        assertError("    say(\"abc)", "unterminated string literal");
    }

    @Test
    void aCallWhoseParenthesisNeverClosesIsNoCall() {
        assertError("    t1: number = foo(", "unknown instruction: foo(");
    }

    @Test
    void aPositionPastTheIntRangeFails() {
        assertError(
                "    t1: number = 1 @99999999999999999999:1",
                "a position is out of range: 99999999999999999999");
    }

    @Test
    void aZeroPositionFails() {
        assertError("    t1: number = 1 @0:1", "a position must be at least 1: 0");
    }

    @Test
    void aFunctionHeaderForgetsThePreviousFunctionsPosition() {
        GrirFile file =
                GrirParser.parse(
                        "bad.grir",
                        "export a()\n    t1: number = 1 @7:3\n\n"
                                + "export b()\n    t2: number = 2\n");

        assertEquals(GrirRuntimeError.position(0, 0), file.functions.get(1).body.get(0).position);
    }

    @Test
    void aFunctionNameThatIsNoNameFails() {
        assertError("", "not a function name: 1a", "export 1a()", 1);
    }

    @Test
    void aParameterNameThatIsNoNameFails() {
        assertError("", "not a parameter name: 1x", "export a(1x: number)", 1);
    }

    @Test
    void aHeaderPastTheJvmParameterLimitFails() {
        StringBuilder header = new StringBuilder("export a(");
        for (int index = 0; index < 128; index++) {
            if (index > 0) {
                header.append(", ");
            }
            header.append("p").append(index).append(": number");
        }
        header.append(')');

        assertError(
                "",
                "a function takes at most 255 parameter slots, and this header takes more",
                header.toString(),
                1);
    }

    @Test
    void twoFunctionsWithOneNameFailAtTheSecondHeader() {
        assertError("export a()", "duplicate function a", "export a()");
    }

    @Test
    void twoMembersWithOneNameFailEvenWhenTheirTypesDiffer() {
        assertError("member x: number = 1\nmember x: string = \"a\"", "duplicate member x", "");
    }

    @Test
    void aFunctionPastTheJvmMethodLimitIsNamed() {
        StringBuilder text = new StringBuilder("export a()\n");
        for (int index = 0; index < 20000; index++) {
            text.append("    t1: number = 1\n");
        }

        GrirCompileException error =
                assertThrows(
                        GrirCompileException.class,
                        () -> GrirTestSupport.compile("big.grir", text.toString()));
        assertTrue(
                error.getMessage().contains(": function a is too large for one JVM method ("),
                error.getMessage());
    }

    @Test
    void aModuleBodyPastTheJvmMethodLimitIsNamed() {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < 20000; index++) {
            text.append("t1: number = 1\n");
        }
        text.append("export b()\n    return\n");

        GrirCompileException error =
                assertThrows(
                        GrirCompileException.class,
                        () -> GrirTestSupport.compile("big.grir", text.toString()));
        assertTrue(
                error.getMessage().contains(": the module body is too large for one JVM method ("),
                error.getMessage());
    }

    private static void assertError(String body, String message) {
        assertError(body, message, "export a()");
    }

    private static void assertError(String body, String message, String header) {
        assertError(body, message, header, lastLine(header, body));
    }

    private static void assertError(String body, String message, String header, int line) {
        String text = header + "\n" + body;
        GrirCompileException error =
                assertThrows(
                        GrirCompileException.class,
                        () -> GrirTestSupport.compile("bad.grir", text));
        assertEquals("bad.grir:" + line + ": " + message, error.getMessage());
    }

    /**
     * The line an error on the instruction the test adds last reports, unless it says otherwise.
     */
    private static int lastLine(String header, String body) {
        return header.split("\n").length + body.split("\n").length;
    }
}
