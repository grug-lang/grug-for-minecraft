package net.grug.minecraft.core.grir;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Emits one method: the module body, or one function.
 *
 * <p>The module body's method is named {@link #GLOBALS_METHOD}, which has a {@code $} that no grug
 * name may contain, so an export named {@code init} (as {@code mods/coverage} has) is its own
 * method rather than a duplicate of this one. Its frame is named {@link #GLOBALS}, the name grug's
 * runtime error text pins for a failure while the members are initialized.
 *
 * <p>Every method wraps its body in a {@code try}/{@code catch} that turns any throwable into a
 * {@link GrirRuntimeError} carrying this call site, so an error raised in a host function comes out
 * as a grug runtime error whose frames are collected innermost first. The call site is read from a
 * {@code pos} local, a long packed by {@link GrirRuntimeError#position}, which is set before every
 * call because a call is the only instruction that can throw.
 *
 * <p>Temps and locals are slots in two separate namespaces: a grug local or parameter may be called
 * {@code t1}, which is also the name the emitter gives its first temporary, so one map per kind
 * keeps the two values from sharing a slot. The text format cannot tell a temp from a local of the
 * same name, so a read whose name both maps hold is refused rather than guessed at: the emitter
 * avoids the collision, and a hand-written file that produces it is ambiguous. Locals are reused
 * when a sibling scope legally redeclares the name with the same storage class. Parameters take the
 * first slots, then {@code pos}, then the catch's throwable, then the rest.
 */
final class GrirBody implements Opcodes {
    private static final String RUNTIME_ERROR = "net/grug/minecraft/core/grir/GrirRuntimeError";

    /** The name of the module body's frame, which grug's runtime error text pins. */
    static final String GLOBALS = "init_globals";

    /** The module body's method name: no grug identifier may contain a {@code $}. */
    static final String GLOBALS_METHOD = "init$globals";

    private final MethodVisitor method;
    private final String className;
    private final String sourceName;
    private final String functionName;
    private final boolean module;
    private final GrirHost host;
    private final Map<String, GrirStorage> members;
    private final Map<String, GrirFunction> functions;
    private final List<String> parameterNames;
    private final List<GrirInstr> body;
    private final GrirStorage returnType;
    private final Map<String, Integer> localSlots = new HashMap<String, Integer>();
    private final Map<String, GrirStorage> localTypes = new HashMap<String, GrirStorage>();
    private final Map<String, Integer> tempSlots = new HashMap<String, Integer>();
    private final Map<String, GrirStorage> tempTypes = new HashMap<String, GrirStorage>();
    private final Map<String, Label> labels = new HashMap<String, Label>();
    private final int posSlot;
    private final int throwableSlot;
    private int nextSlot;
    private int lastLine;

    GrirBody(
            ClassWriter writer,
            String className,
            String sourceName,
            GrirFunction function,
            boolean module,
            Map<String, GrirStorage> members,
            Map<String, GrirFunction> functions,
            GrirHost host) {
        this.className = className;
        this.sourceName = sourceName;
        this.functionName = function.name;
        this.module = module;
        this.host = host;
        this.members = members;
        this.functions = functions;
        this.parameterNames = function.paramNames;
        this.body = function.body;
        this.returnType = function.returnType;
        int visibility = module || function.exported ? ACC_PUBLIC : ACC_PRIVATE;
        this.method =
                writer.visitMethod(
                        visibility | ACC_STATIC,
                        module ? GLOBALS_METHOD : function.name,
                        GrirCompiler.descriptor(function.paramTypes, function.returnType),
                        null,
                        null);
        for (int index = 0; index < function.paramNames.size(); index++) {
            GrirStorage type = function.paramTypes.get(index);
            localSlots.put(function.paramNames.get(index), nextSlot);
            localTypes.put(function.paramNames.get(index), type);
            nextSlot += type.slots();
        }
        posSlot = nextSlot;
        nextSlot += 2;
        throwableSlot = nextSlot;
        nextSlot += 1;
    }

    /**
     * Emits the method, its line numbers and its catch-all handler.
     *
     * <p>Only a body that emits bytecode gets the handler: the JVM refuses a try block whose start
     * and end are the same offset, which is what an empty module body (a file whose members need no
     * instructions) would otherwise produce. A body of labels alone is the same case, since a label
     * is no bytecode, and nothing in it can throw anyway.
     */
    void emit() {
        validate();
        GrirFlow.check(sourceName, body, parameterNames);
        method.visitCode();
        Label start = new Label();
        method.visitLabel(start);
        if (!body.isEmpty()) {
            lastLine = lineOf(body.get(0).position);
            method.visitLineNumber(lastLine, start);
        }
        method.visitInsn(LCONST_0);
        method.visitVarInsn(LSTORE, posSlot);
        boolean wrapped = emitsBytecode();
        Label tryStart = null;
        if (wrapped) {
            tryStart = new Label();
            method.visitLabel(tryStart);
        }
        for (GrirInstr instruction : body) {
            instruction(instruction);
        }
        if (!wrapped) {
            fallthrough();
            method.visitMaxs(0, 0);
            method.visitEnd();
            return;
        }
        Label tryEnd = new Label();
        method.visitLabel(tryEnd);
        fallthrough();
        Label handler = new Label();
        method.visitLabel(handler);
        method.visitVarInsn(ASTORE, throwableSlot);
        method.visitVarInsn(ALOAD, throwableSlot);
        method.visitLdcInsn(sourceName);
        method.visitLdcInsn(functionName);
        method.visitVarInsn(LLOAD, posSlot);
        method.visitMethodInsn(
                INVOKESTATIC,
                RUNTIME_ERROR,
                "frame",
                "(Ljava/lang/Throwable;Ljava/lang/String;Ljava/lang/String;J)"
                        + "Lnet/grug/minecraft/core/grir/GrirRuntimeError;",
                false);
        method.visitInsn(ATHROW);
        method.visitTryCatchBlock(tryStart, tryEnd, handler, null);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    /** Whether any instruction of the body emits an opcode, which a label does not. */
    private boolean emitsBytecode() {
        for (GrirInstr instruction : body) {
            if (instruction.op != GrirInstr.Op.LABEL) {
                return true;
            }
        }
        return false;
    }

    private void validate() {
        Set<String> defined = new HashSet<String>();
        for (GrirInstr instruction : body) {
            if (instruction.op == GrirInstr.Op.LABEL && !defined.add(instruction.name)) {
                throw error(instruction.textLine, "duplicate label " + instruction.name);
            }
        }
        for (GrirInstr instruction : body) {
            if ((instruction.op == GrirInstr.Op.GOTO || instruction.op == GrirInstr.Op.IF)
                    && !defined.contains(instruction.name)) {
                throw error(instruction.textLine, "no label named " + instruction.name);
            }
        }
    }

    private void instruction(GrirInstr instruction) {
        switch (instruction.op) {
            case LABEL:
                method.visitLabel(label(instruction.name));
                break;
            case GOTO:
                line(instruction.position);
                method.visitJumpInsn(GOTO, label(instruction.name));
                break;
            case IF:
                line(instruction.position);
                condition(instruction);
                break;
            case RETURN:
                line(instruction.position);
                returnInstruction(instruction);
                break;
            case CALL:
                line(instruction.position);
                callStatement(instruction);
                break;
            default:
                line(instruction.position);
                store(instruction);
                break;
        }
    }

    private void line(long position) {
        int line = lineOf(position);
        if (line == lastLine) {
            return;
        }
        Label label = new Label();
        method.visitLabel(label);
        method.visitLineNumber(line, label);
        lastLine = line;
    }

    private void condition(GrirInstr instruction) {
        GrirStorage storage = value(instruction.value, instruction.position);
        if (storage != GrirStorage.BOOL) {
            throw error(
                    instruction.textLine, "a conditional needs a bool, not " + storage.grirName());
        }
        method.visitJumpInsn(instruction.inverted ? IFEQ : IFNE, label(instruction.name));
    }

    private void returnInstruction(GrirInstr instruction) {
        if (instruction.value == null) {
            if (returnType != null) {
                throw error(
                        instruction.textLine,
                        "return with no value in a function returning " + returnType.grirName());
            }
            method.visitInsn(RETURN);
            return;
        }
        if (returnType == null) {
            throw error(
                    instruction.textLine, "return of a value from a function that returns nothing");
        }
        GrirStorage storage = value(instruction.value, instruction.position);
        if (storage != returnType) {
            throw error(
                    instruction.textLine,
                    "return of a "
                            + storage.grirName()
                            + " value from a function returning "
                            + returnType.grirName());
        }
        returnType.returnValue(method);
    }

    private void callStatement(GrirInstr instruction) {
        GrirHost.Call call = call(instruction.name, instruction.generics, instruction.textLine);
        arguments(call, instruction.args, instruction.position, instruction.textLine);
        setPosition(instruction.position);
        method.visitMethodInsn(INVOKESTATIC, call.owner(), call.name(), call.descriptor(), false);
        if (call.returnType() != null) {
            method.visitInsn(call.returnType().popOpcode());
        }
    }

    private void store(GrirInstr instruction) {
        switch (instruction.store) {
            case TEMP:
            case LOCAL:
                declared(instruction);
                break;
            case MEMBER:
                member(instruction);
                break;
            default:
                assign(instruction);
                break;
        }
    }

    private void declared(GrirInstr instruction) {
        GrirStorage storage = value(instruction.value, instruction.position);
        matching(storage, instruction.type, instruction.name, instruction.textLine);
        int slot =
                instruction.store == GrirInstr.Store.TEMP
                        ? tempSlot(instruction.name, instruction.type, instruction.textLine)
                        : localSlot(instruction.name, instruction.type, instruction.textLine);
        instruction.type.store(method, slot);
    }

    private void member(GrirInstr instruction) {
        if (!module) {
            throw error(
                    instruction.textLine,
                    "member " + instruction.name + " is declared outside the module body");
        }
        GrirStorage storage = value(instruction.value, instruction.position);
        matching(storage, instruction.type, instruction.name, instruction.textLine);
        method.visitFieldInsn(
                PUTSTATIC, className, instruction.name, instruction.type.descriptor());
    }

    private void assign(GrirInstr instruction) {
        GrirStorage storage = value(instruction.value, instruction.position);
        Integer slot = localSlots.get(instruction.name);
        if (slot != null) {
            GrirStorage type = localTypes.get(instruction.name);
            matching(storage, type, instruction.name, instruction.textLine);
            type.store(method, slot);
            return;
        }
        GrirStorage type = members.get(instruction.name);
        if (type != null) {
            matching(storage, type, instruction.name, instruction.textLine);
            method.visitFieldInsn(PUTSTATIC, className, instruction.name, type.descriptor());
            return;
        }
        throw error(
                instruction.textLine,
                "assignment to " + instruction.name + ", which is neither a local nor a member");
    }

    private int localSlot(String name, GrirStorage type, int textLine) {
        Integer slot = localSlots.get(name);
        if (slot != null) {
            if (localTypes.get(name) != type) {
                throw error(textLine, name + " is redeclared with a different storage class");
            }
            return slot;
        }
        return allocate(localSlots, localTypes, name, type);
    }

    private int tempSlot(String name, GrirStorage type, int textLine) {
        Integer slot = tempSlots.get(name);
        if (slot != null) {
            if (tempTypes.get(name) != type) {
                throw error(textLine, name + " is redeclared with a different storage class");
            }
            return slot;
        }
        return allocate(tempSlots, tempTypes, name, type);
    }

    private int allocate(
            Map<String, Integer> slots,
            Map<String, GrirStorage> types,
            String name,
            GrirStorage type) {
        int allocated = nextSlot;
        slots.put(name, allocated);
        types.put(name, type);
        nextSlot += type.slots();
        return allocated;
    }

    /**
     * Loads a string literal, which the constant pool holds as one modified UTF-8 entry of at most
     * 65535 bytes. A longer literal is a compile error naming the instruction, not ASM's own
     * exception with no source position.
     */
    private GrirStorage string(String literal, int textLine) {
        try {
            method.visitLdcInsn(literal);
        } catch (IllegalArgumentException exception) {
            throw error(
                    textLine, "a string literal is past the JVM's 65535-byte constant pool limit");
        }
        return GrirStorage.STRING;
    }

    private GrirStorage value(GrirValue value, long position) {
        switch (value.kind) {
            case REF:
                return reference(value, position);
            case NUMBER:
                method.visitLdcInsn(Double.valueOf(value.number));
                return GrirStorage.NUMBER;
            case BOOL:
                method.visitInsn(value.bool ? ICONST_1 : ICONST_0);
                return GrirStorage.BOOL;
            case STRING:
                return string(value.string, value.textLine);
            case UNARY:
                return unary(value, position);
            case BINARY:
                return binary(value, position);
            default:
                return valueCall(value, position);
        }
    }

    private GrirStorage reference(GrirValue value, long position) {
        Integer temp = tempSlots.get(value.name);
        Integer local = localSlots.get(value.name);
        if (temp != null && local != null) {
            throw error(value.textLine, ambiguous(value.name));
        }
        if (temp != null) {
            GrirStorage type = tempTypes.get(value.name);
            type.load(method, temp);
            return type;
        }
        if (local != null) {
            GrirStorage type = localTypes.get(value.name);
            type.load(method, local);
            return type;
        }
        GrirStorage member = members.get(value.name);
        if (member != null) {
            method.visitFieldInsn(GETSTATIC, className, value.name, member.descriptor());
            return member;
        }
        GrirHost.Call call = call(value.name, Collections.<String>emptyList(), value.textLine);
        if (call.returnType() == null) {
            throw error(value.textLine, "host value " + value.name + " returns nothing");
        }
        arguments(call, Collections.<GrirValue>emptyList(), position, value.textLine);
        setPosition(position);
        method.visitMethodInsn(INVOKESTATIC, call.owner(), call.name(), call.descriptor(), false);
        return call.returnType();
    }

    private GrirStorage unary(GrirValue value, long position) {
        GrirStorage operand = value(value.args.get(0), position);
        if (value.unop == GrirValue.UnOp.NEG) {
            matching(operand, GrirStorage.NUMBER, "neg", value.textLine);
            method.visitInsn(DNEG);
            return GrirStorage.NUMBER;
        }
        matching(operand, GrirStorage.BOOL, "not", value.textLine);
        method.visitInsn(ICONST_1);
        method.visitInsn(IXOR);
        return GrirStorage.BOOL;
    }

    private GrirStorage binary(GrirValue value, long position) {
        GrirValue.BinOp operation = value.binop;
        GrirStorage left = value(value.args.get(0), position);
        GrirStorage right = value(value.args.get(1), position);
        if (left != right) {
            throw error(
                    value.textLine,
                    operation.name().toLowerCase()
                            + " takes two values of one storage class, not "
                            + left.grirName()
                            + " and "
                            + right.grirName());
        }
        if (operation.arithmetic()) {
            matching(left, GrirStorage.NUMBER, operation.name().toLowerCase(), value.textLine);
            method.visitInsn(operation.opcode());
            return GrirStorage.NUMBER;
        }
        return compare(operation, left, value.textLine, position);
    }

    private GrirStorage compare(
            GrirValue.BinOp operation, GrirStorage storage, int textLine, long position) {
        Label yes = new Label();
        Label done = new Label();
        int jump;
        switch (storage) {
            case NUMBER:
                method.visitInsn(
                        operation == GrirValue.BinOp.LT || operation == GrirValue.BinOp.LE
                                ? DCMPG
                                : DCMPL);
                jump = IFEQ + operation.jumpIndex();
                break;
            case BOOL:
                ordered(operation, storage, textLine);
                jump = IF_ICMPEQ + operation.jumpIndex();
                break;
            case ID:
                ordered(operation, storage, textLine);
                method.visitInsn(LCMP);
                jump = IFEQ + operation.jumpIndex();
                break;
            default:
                ordered(operation, storage, textLine);
                // Comparing strings calls a method, which throws on a null operand, so the
                // position must be this line's and not the position of whatever produced the
                // operand.
                setPosition(position);
                method.visitMethodInsn(
                        INVOKEVIRTUAL,
                        "java/lang/String",
                        "equals",
                        "(Ljava/lang/Object;)Z",
                        false);
                jump = operation == GrirValue.BinOp.EQ ? IFNE : IFEQ;
                break;
        }
        method.visitJumpInsn(jump, yes);
        method.visitInsn(ICONST_0);
        method.visitJumpInsn(GOTO, done);
        method.visitLabel(yes);
        method.visitInsn(ICONST_1);
        method.visitLabel(done);
        return GrirStorage.BOOL;
    }

    private GrirStorage valueCall(GrirValue value, long position) {
        GrirHost.Call call = call(value.name, value.generics, value.textLine);
        if (call.returnType() == null) {
            throw error(
                    value.textLine,
                    "call to " + value.name + " returns nothing, so its value cannot be used");
        }
        arguments(call, value.args, position, value.textLine);
        setPosition(position);
        method.visitMethodInsn(INVOKESTATIC, call.owner(), call.name(), call.descriptor(), false);
        return call.returnType();
    }

    private void arguments(GrirHost.Call call, List<GrirValue> args, long position, int textLine) {
        List<GrirStorage> parameters = call.parameters();
        if (args.size() != parameters.size()) {
            String takes = parameters.size() == 1 ? " argument" : " arguments";
            throw error(
                    textLine,
                    "a call to "
                            + call.name()
                            + " takes "
                            + parameters.size()
                            + takes
                            + ", not "
                            + args.size());
        }
        for (int index = 0; index < args.size(); index++) {
            GrirStorage storage = value(args.get(index), position);
            matching(
                    storage,
                    parameters.get(index),
                    "argument " + (index + 1) + " of " + call.name(),
                    textLine);
        }
    }

    private GrirHost.Call call(String name, List<String> generics, int textLine) {
        if (name.startsWith("_")) {
            GrirFunction function = functions.get(name);
            if (function == null) {
                throw error(textLine, "no local function named " + name);
            }
            return new LocalCall(className, function);
        }
        GrirHost.Call call = host.resolve(name, generics);
        if (call == null) {
            throw error(textLine, "no host function named " + name);
        }
        return call;
    }

    private void setPosition(long position) {
        method.visitLdcInsn(Long.valueOf(position));
        method.visitVarInsn(LSTORE, posSlot);
    }

    private void fallthrough() {
        if (returnType == null) {
            method.visitInsn(RETURN);
            return;
        }
        switch (returnType) {
            case NUMBER:
                method.visitInsn(DCONST_0);
                break;
            case BOOL:
                method.visitInsn(ICONST_0);
                break;
            case STRING:
                method.visitInsn(ACONST_NULL);
                break;
            default:
                method.visitInsn(LCONST_0);
                break;
        }
        returnType.returnValue(method);
    }

    private Label label(String name) {
        Label label = labels.get(name);
        if (label == null) {
            label = new Label();
            labels.put(name, label);
        }
        return label;
    }

    private static int lineOf(long position) {
        return (int) (position >>> 32);
    }

    private void matching(GrirStorage actual, GrirStorage expected, String what, int textLine) {
        if (actual != expected) {
            throw error(
                    textLine,
                    what + " needs a " + expected.grirName() + ", not a " + actual.grirName());
        }
    }

    private void ordered(GrirValue.BinOp operation, GrirStorage storage, int textLine) {
        if (operation != GrirValue.BinOp.EQ && operation != GrirValue.BinOp.NE) {
            throw error(
                    textLine,
                    "only == and != apply to a "
                            + storage.grirName()
                            + ", not "
                            + operation.name().toLowerCase());
        }
    }

    private GrirCompileException error(int textLine, String message) {
        return new GrirCompileException(sourceName, textLine, message);
    }

    /**
     * The message for a read whose name is both a temp and a local or parameter: the text cannot
     * say which one the emitter meant, so the compiler refuses to choose.
     */
    static String ambiguous(String name) {
        return name + " is both a temp and a local or parameter, so the read is ambiguous";
    }

    /** A call to a function this file declares, which is a static method of the generated class. */
    private static final class LocalCall implements GrirHost.Call {
        private final String owner;
        private final GrirFunction function;

        LocalCall(String owner, GrirFunction function) {
            this.owner = owner;
            this.function = function;
        }

        @Override
        public List<GrirStorage> parameters() {
            return function.paramTypes;
        }

        @Override
        public GrirStorage returnType() {
            return function.returnType;
        }

        @Override
        public String owner() {
            return owner;
        }

        @Override
        public String name() {
            return function.name;
        }

        @Override
        public String descriptor() {
            return GrirCompiler.descriptor(function.paramTypes, function.returnType);
        }
    }
}
