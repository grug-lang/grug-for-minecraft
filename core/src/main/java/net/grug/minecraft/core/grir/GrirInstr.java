package net.grug.minecraft.core.grir;

import java.util.Collections;
import java.util.List;

/**
 * One parsed line of a {@code .grir} file.
 *
 * <p>The fields are package-private because the parser builds this and the compiler reads it, and
 * nothing else does. An instruction whose op does not use a field leaves it null: a label has only
 * a name, a jump has a target and a condition, and a store has a destination, a declared class and
 * a value.
 */
final class GrirInstr {
    enum Op {
        /** A label, which a jump may target. */
        LABEL,
        /** An unconditional jump. */
        GOTO,
        /** A conditional jump on a bool value, inverted for {@code ifnot}. */
        IF,
        /** A return, with a value or without one. */
        RETURN,
        /** A call whose result is discarded. */
        CALL,
        /** A declaration or an assignment: a temp, a local, a member, or a bare name. */
        STORE
    }

    enum Store {
        /** {@code t1: number = ...}, the three-address temps. */
        TEMP,
        /** {@code local foo: number = ...}. */
        LOCAL,
        /** {@code member foo: number = ...}, always in the module body. */
        MEMBER,
        /**
         * {@code foo = ...}, to a local when the function declares that name and a member
         * otherwise.
         */
        ASSIGN
    }

    final Op op;

    /**
     * The name a label defines, the target a jump names, the callee, or the destination of a store.
     */
    final String name;

    /** The declared storage class of a temp, local or member, and null for an assignment. */
    final GrirStorage type;

    final Store store;

    /** The condition of a jump, the value a return returns, or the value a store stores. */
    final GrirValue value;

    /** The arguments of a call statement. */
    final List<GrirValue> args;

    /** The generic instance a call statement selects. */
    final List<String> generics;

    /** Whether an {@code IF} jumps when the condition is false, which is {@code ifnot}. */
    final boolean inverted;

    /** The grug position this instruction carries, packed by {@link GrirRuntimeError#position}. */
    final long position;

    /** The line of the {@code .grir} text, for a compile error rather than for debug info. */
    final int textLine;

    private GrirInstr(
            Op op,
            String name,
            GrirStorage type,
            Store store,
            GrirValue value,
            List<GrirValue> args,
            List<String> generics,
            boolean inverted,
            long position,
            int textLine) {
        this.op = op;
        this.name = name;
        this.type = type;
        this.store = store;
        this.value = value;
        this.args = args;
        this.generics = generics;
        this.inverted = inverted;
        this.position = position;
        this.textLine = textLine;
    }

    static GrirInstr label(String name, long position, int textLine) {
        return new GrirInstr(
                Op.LABEL,
                name,
                null,
                null,
                null,
                noValues(),
                noGenerics(),
                false,
                position,
                textLine);
    }

    static GrirInstr jump(
            Op op,
            String target,
            GrirValue condition,
            boolean inverted,
            long position,
            int textLine) {
        return new GrirInstr(
                op,
                target,
                null,
                null,
                condition,
                noValues(),
                noGenerics(),
                inverted,
                position,
                textLine);
    }

    static GrirInstr ret(GrirValue value, long position, int textLine) {
        return new GrirInstr(
                Op.RETURN,
                null,
                null,
                null,
                value,
                noValues(),
                noGenerics(),
                false,
                position,
                textLine);
    }

    static GrirInstr call(
            String name, List<String> generics, List<GrirValue> args, long position, int textLine) {
        return new GrirInstr(
                Op.CALL, name, null, null, null, args, generics, false, position, textLine);
    }

    static GrirInstr store(
            Store store,
            String name,
            GrirStorage type,
            GrirValue value,
            long position,
            int textLine) {
        return new GrirInstr(
                Op.STORE,
                name,
                type,
                store,
                value,
                noValues(),
                noGenerics(),
                false,
                position,
                textLine);
    }

    private static List<GrirValue> noValues() {
        return Collections.emptyList();
    }

    private static List<String> noGenerics() {
        return Collections.emptyList();
    }
}
