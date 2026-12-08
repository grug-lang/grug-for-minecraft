package net.grug.minecraft.core.grir;

import org.objectweb.asm.Opcodes;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The right-hand side of a {@code .grir} line: a literal, a reference to a declared name, an
 * operation over operands, or a call.
 *
 * <p>The format is in A-normal form, so an operand is never a nested expression that needs a
 * temporary of its own: a binary operation names exactly two operands and a unary operation one,
 * and both are references or literals. That is why a value carries a list of operands instead of a
 * tree that the compiler would have to walk in order.
 */
final class GrirValue {
    enum Kind {
        /** A reference to a temp, a local, a parameter, a member, or a host value. */
        REF,
        /** A number literal. */
        NUMBER,
        /** {@code true} or {@code false}. */
        BOOL,
        /** A string, resource or entity literal, which are one storage class. */
        STRING,
        /** An arithmetic or comparison operation over two operands. */
        BINARY,
        /** {@code neg} or {@code not} over one operand. */
        UNARY,
        /** A call, which a temp or a local may be initialized from. */
        CALL
    }

    /**
     * The binary operations. The arithmetic ones carry the opcode that applies them to two numbers;
     * the comparisons carry the index of their conditional jump in the JVM's {@code IFEQ..IFLE} and
     * {@code IF_ICMPEQ..IF_ICMPLE} runs, which are numbered EQ, NE, LT, GE, GT, LE in both.
     */
    enum BinOp {
        ADD(true, Opcodes.DADD, 0),
        SUB(true, Opcodes.DSUB, 0),
        MUL(true, Opcodes.DMUL, 0),
        DIV(true, Opcodes.DDIV, 0),
        EQ(false, 0, 0),
        NE(false, 0, 1),
        LT(false, 0, 2),
        LE(false, 0, 5),
        GT(false, 0, 4),
        GE(false, 0, 3);

        private final boolean arithmetic;
        private final int opcode;
        private final int jumpIndex;

        BinOp(boolean arithmetic, int opcode, int jumpIndex) {
            this.arithmetic = arithmetic;
            this.opcode = opcode;
            this.jumpIndex = jumpIndex;
        }

        /** Whether this is one of {@code add}, {@code sub}, {@code mul} and {@code div}. */
        boolean arithmetic() {
            return arithmetic;
        }

        /** The opcode of an arithmetic operation, or 0 for a comparison. */
        int opcode() {
            return opcode;
        }

        /** The index of a comparison in the JVM's two conditional-jump runs. */
        int jumpIndex() {
            return jumpIndex;
        }

        /** The operation a {@code .grir} operator names, or null when it names none of them. */
        static BinOp ofName(String name) {
            for (BinOp op : values()) {
                if (op.name().equalsIgnoreCase(name)) {
                    return op;
                }
            }
            return null;
        }
    }

    enum UnOp {
        /** Arithmetic negation of a number. */
        NEG,
        /** Boolean negation. */
        NOT;

        /** The operation a {@code .grir} operator names, or null when it names none of them. */
        static UnOp ofName(String name) {
            for (UnOp op : values()) {
                if (op.name().equalsIgnoreCase(name)) {
                    return op;
                }
            }
            return null;
        }
    }

    final Kind kind;

    /** The name of a reference or of a callee. */
    final String name;

    /** The value of a literal. */
    final double number;

    final String string;
    final boolean bool;

    /** The operation of a binary or unary value. */
    final BinOp binop;

    final UnOp unop;

    /** The operands, or the arguments of a call. */
    final List<GrirValue> args;

    /** The generic instance a call selects. */
    final List<String> generics;

    /** The line of the {@code .grir} text, for a compile error rather than for debug info. */
    final int textLine;

    private GrirValue(
            Kind kind,
            String name,
            double number,
            String string,
            boolean bool,
            BinOp binop,
            UnOp unop,
            List<GrirValue> args,
            List<String> generics,
            int textLine) {
        this.kind = kind;
        this.name = name;
        this.number = number;
        this.string = string;
        this.bool = bool;
        this.binop = binop;
        this.unop = unop;
        this.args = args;
        this.generics = generics;
        this.textLine = textLine;
    }

    static GrirValue ref(String name, int textLine) {
        return new GrirValue(
                Kind.REF, name, 0, null, false, null, null, noArgs(), noGenerics(), textLine);
    }

    static GrirValue number(double value, int textLine) {
        return new GrirValue(
                Kind.NUMBER,
                null,
                value,
                null,
                false,
                null,
                null,
                noArgs(),
                noGenerics(),
                textLine);
    }

    static GrirValue bool(boolean value, int textLine) {
        return new GrirValue(
                Kind.BOOL, null, 0, null, value, null, null, noArgs(), noGenerics(), textLine);
    }

    static GrirValue string(String value, int textLine) {
        return new GrirValue(
                Kind.STRING, null, 0, value, false, null, null, noArgs(), noGenerics(), textLine);
    }

    static GrirValue unary(UnOp op, GrirValue operand, int textLine) {
        return new GrirValue(
                Kind.UNARY,
                null,
                0,
                null,
                false,
                null,
                op,
                Collections.singletonList(operand),
                noGenerics(),
                textLine);
    }

    static GrirValue binary(BinOp op, GrirValue left, GrirValue right, int textLine) {
        return new GrirValue(
                Kind.BINARY,
                null,
                0,
                null,
                false,
                op,
                null,
                Arrays.asList(left, right),
                noGenerics(),
                textLine);
    }

    static GrirValue call(String name, List<String> generics, List<GrirValue> args, int textLine) {
        return new GrirValue(Kind.CALL, name, 0, null, false, null, null, args, generics, textLine);
    }

    private static List<GrirValue> noArgs() {
        return Collections.emptyList();
    }

    private static List<String> noGenerics() {
        return Collections.emptyList();
    }
}
