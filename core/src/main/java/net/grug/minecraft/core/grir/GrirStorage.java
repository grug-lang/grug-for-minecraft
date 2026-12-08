package net.grug.minecraft.core.grir;

import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * How a {@code .grir} value is stored on the JVM: the runtime storage classes of grug-ir#45.
 *
 * <p>The vocabulary is closed. grug-ir#45 lists exactly five classes, {@code number}, {@code bool},
 * {@code string}, {@code id} and {@code void}, and an annotation names one of the first four; a
 * grug source type that is not on the list is a frontend distinction over one of them. {@code
 * resource} and {@code entity} are strings, and every class or generic instance, such as {@code
 * Colour} or {@code Pair[number, string]}, is an id, because they are all handles at runtime.
 * {@code void} is not a storage class at all: a value never has it, and only a call's or a
 * function's return says it.
 *
 * <p>The JVM numbers its {@code xLOAD}, {@code xSTORE} and {@code xRETURN} opcodes in one order
 * (int, long, float, double, reference), so a rank over that run turns a storage class into the
 * three opcodes that move it, with no table per opcode.
 */
public enum GrirStorage {
    NUMBER("number", "D", 3, 2, Opcodes.POP2),
    BOOL("bool", "Z", 0, 1, Opcodes.POP),
    STRING("string", "Ljava/lang/String;", 4, 1, Opcodes.POP),
    ID("id", "J", 1, 2, Opcodes.POP2);

    private final String grirName;
    private final String descriptor;
    private final int typeRank;
    private final int slots;
    private final int popOpcode;

    GrirStorage(String grirName, String descriptor, int typeRank, int slots, int popOpcode) {
        this.grirName = grirName;
        this.descriptor = descriptor;
        this.typeRank = typeRank;
        this.slots = slots;
        this.popOpcode = popOpcode;
    }

    /** The name this class has in a {@code .grir} annotation, for a message about a mismatch. */
    public String grirName() {
        return grirName;
    }

    /** The JVM field descriptor of a value of this class. */
    public String descriptor() {
        return descriptor;
    }

    /** How many local slots a value of this class takes: two for a double and a long. */
    public int slots() {
        return slots;
    }

    /** The opcode that discards a value of this class, which a call statement needs. */
    public int popOpcode() {
        return popOpcode;
    }

    /** Loads local variable {@code slot} onto the stack. */
    public void load(MethodVisitor mv, int slot) {
        mv.visitVarInsn(Opcodes.ILOAD + typeRank, slot);
    }

    /** Stores the value on the stack into local variable {@code slot}. */
    public void store(MethodVisitor mv, int slot) {
        mv.visitVarInsn(Opcodes.ISTORE + typeRank, slot);
    }

    /** Returns the value on the stack from the current method. */
    public void returnValue(MethodVisitor mv) {
        mv.visitInsn(Opcodes.IRETURN + typeRank);
    }

    /**
     * The storage class an annotation names, or null when the name is outside the closed vocabulary
     * of grug-ir#45.
     */
    public static GrirStorage ofTypeName(String name) {
        for (GrirStorage storage : values()) {
            if (storage.grirName.equals(name)) {
                return storage;
            }
        }
        return null;
    }
}
