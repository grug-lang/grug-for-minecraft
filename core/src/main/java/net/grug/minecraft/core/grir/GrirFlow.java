package net.grug.minecraft.core.grir;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rejects a read of a local or a temporary that some path into the read has not written.
 *
 * <p>The JVM verifier refuses a method that loads a local slot which is not definitely assigned on
 * every path, and the class then fails to define with a {@code VerifyError} instead of the compile
 * diagnostic a hand-written file deserves. Grug's own frontend rejects the source shape (a local
 * declared inside a branch and read after it), so a well-formed file never reaches here, but the
 * text format is also writable by hand and a diagnostic belongs in {@code GrirCompileException}.
 *
 * <p>The analysis walks the same linear order the emitter does, because which slot a name means at
 * a read is decided by the text before it: a name is a temp, a local or a parameter only from the
 * point the text declares it, and a name the text makes both is refused as ambiguous. It records
 * the slot and line of every read and the slot an instruction writes, and then intersects what is
 * assigned over the control-flow edges. A read whose slot is missing from the intersection fails.
 *
 * <p>Only reachable instructions are checked. A load in code after a return is never executed and
 * the verifier does not type it, so rejecting it would refuse dead code the emitter may leave. The
 * handler every generated method ends with is not part of the body: it runs with an arbitrary state
 * and reads only the position and throwable slots the emitter itself assigns.
 */
final class GrirFlow {
    private static final String LOCAL = "local:";
    private static final String TEMP = "temp:";

    /** A read whose name the text makes both a temp and a local or parameter. */
    private static final String AMBIGUOUS = "ambiguous:";

    /** One instruction's reads, in evaluation order, and the slot it writes, if any. */
    private static final class Step {
        private final List<Read> reads = new ArrayList<Read>();
        private String writes;
    }

    /** A slot a value loads, and the line of the text that loads it. */
    private static final class Read {
        private final String slot;
        private final int textLine;

        Read(String slot, int textLine) {
            this.slot = slot;
            this.textLine = textLine;
        }
    }

    private final String sourceName;
    private final List<GrirInstr> body;
    private final List<String> parameters;
    private final List<Step> steps = new ArrayList<Step>();
    private final Map<String, Integer> labels = new HashMap<String, Integer>();

    private GrirFlow(String sourceName, List<GrirInstr> body, List<String> parameters) {
        this.sourceName = sourceName;
        this.body = body;
        this.parameters = parameters;
    }

    /** Throws at the first read of a slot that a path into it has not written. */
    static void check(String sourceName, List<GrirInstr> body, List<String> parameters) {
        new GrirFlow(sourceName, body, parameters).run();
    }

    private void run() {
        collect();
        if (body.isEmpty()) {
            return;
        }
        List<Set<String>> assigned = new ArrayList<Set<String>>();
        for (int index = 0; index < body.size(); index++) {
            assigned.add(null);
        }
        Set<String> entry = new HashSet<String>();
        for (String parameter : parameters) {
            entry.add(LOCAL + parameter);
        }
        assigned.set(0, entry);
        Deque<Integer> work = new ArrayDeque<Integer>();
        work.add(0);
        while (!work.isEmpty()) {
            int index = work.remove();
            Step step = steps.get(index);
            Set<String> state = assigned.get(index);
            for (Read read : step.reads) {
                if (read.slot != null && !state.contains(read.slot)) {
                    throw new GrirCompileException(sourceName, read.textLine, message(read.slot));
                }
            }
            Set<String> out = new HashSet<String>(state);
            if (step.writes != null) {
                out.add(step.writes);
            }
            propagate(index, out, assigned, work);
        }
    }

    /**
     * Walks the text once, mirroring the emitter's order, and records each read's slot and each
     * instruction's write. A name is a local or a temporary only from the point the text declares
     * it, which is what the emitter's maps hold at that moment.
     */
    private void collect() {
        Set<String> locals = new HashSet<String>(parameters);
        Set<String> temps = new HashSet<String>();
        for (int index = 0; index < body.size(); index++) {
            GrirInstr instruction = body.get(index);
            Step step = new Step();
            if (instruction.op == GrirInstr.Op.LABEL) {
                labels.put(instruction.name, index);
            }
            switch (instruction.op) {
                case GOTO:
                case LABEL:
                    break;
                case IF:
                    reads(step, instruction.value, locals, temps);
                    break;
                case RETURN:
                    if (instruction.value != null) {
                        reads(step, instruction.value, locals, temps);
                    }
                    break;
                case CALL:
                    for (GrirValue argument : instruction.args) {
                        reads(step, argument, locals, temps);
                    }
                    break;
                default:
                    reads(step, instruction.value, locals, temps);
                    declared(step, instruction, locals, temps);
                    break;
            }
            steps.add(step);
        }
    }

    /** Records the write an instruction makes, in the order the emitter evaluates and stores it. */
    private static void declared(
            Step step, GrirInstr instruction, Set<String> locals, Set<String> temps) {
        if (instruction.store == GrirInstr.Store.LOCAL) {
            locals.add(instruction.name);
            step.writes = LOCAL + instruction.name;
        } else if (instruction.store == GrirInstr.Store.TEMP) {
            temps.add(instruction.name);
            step.writes = TEMP + instruction.name;
        } else if (instruction.store == GrirInstr.Store.ASSIGN
                && locals.contains(instruction.name)) {
            step.writes = LOCAL + instruction.name;
        }
    }

    /** Records every slot a value loads, in the order the emitter evaluates it. */
    private static void reads(Step step, GrirValue value, Set<String> locals, Set<String> temps) {
        if (value.kind == GrirValue.Kind.REF) {
            Read read = new Read(slot(value.name, locals, temps), value.textLine);
            step.reads.add(read);
            return;
        }
        if (value.kind == GrirValue.Kind.UNARY
                || value.kind == GrirValue.Kind.BINARY
                || value.kind == GrirValue.Kind.CALL) {
            for (GrirValue argument : value.args) {
                reads(step, argument, locals, temps);
            }
        }
    }

    /**
     * The slot a name loads at this point of the text, or null when it is a member or a host
     * function, which are always readable. A name the text makes both a temp and a local answers
     * the ambiguous marker, which no state ever holds, so the read fails with its line.
     */
    private static String slot(String name, Set<String> locals, Set<String> temps) {
        if (temps.contains(name) && locals.contains(name)) {
            return AMBIGUOUS + name;
        }
        if (temps.contains(name)) {
            return TEMP + name;
        }
        if (locals.contains(name)) {
            return LOCAL + name;
        }
        return null;
    }

    /** Sends the state along the instruction's outgoing edges, refining the target's state. */
    private void propagate(
            int index, Set<String> out, List<Set<String>> assigned, Deque<Integer> work) {
        GrirInstr instruction = body.get(index);
        switch (instruction.op) {
            case GOTO:
                visit(labels.get(instruction.name), out, assigned, work);
                break;
            case IF:
                visit(index + 1, out, assigned, work);
                visit(labels.get(instruction.name), out, assigned, work);
                break;
            default:
                if (instruction.op != GrirInstr.Op.RETURN) {
                    visit(index + 1, out, assigned, work);
                }
                break;
        }
    }

    /**
     * Adds a target that was unreachable, or shrinks one whose state this edge removed a slot from.
     */
    private void visit(
            int target, Set<String> out, List<Set<String>> assigned, Deque<Integer> work) {
        if (target >= body.size()) {
            return;
        }
        Set<String> state = assigned.get(target);
        if (state == null) {
            assigned.set(target, new HashSet<String>(out));
            work.add(target);
        } else if (state.retainAll(out)) {
            work.add(target);
        }
    }

    private static String message(String slot) {
        if (slot.startsWith(AMBIGUOUS)) {
            return GrirBody.ambiguous(slot.substring(AMBIGUOUS.length()));
        }
        String name = slot.substring(slot.indexOf(':') + 1);
        String kind = slot.startsWith(LOCAL) ? "local " : "temp ";
        return kind + name + " is read before every path writes it";
    }
}
