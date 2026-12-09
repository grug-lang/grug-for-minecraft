package net.grug.minecraft.core.grir;

import java.util.ArrayList;
import java.util.List;

/**
 * A grug error raised while generated code runs, carrying the call sites that led to it so the text
 * can name them the way grug-rs's interpreter does.
 *
 * <p>Every generated method wraps its body in a {@code try}/{@code catch} that appends its own call
 * site as the exception leaves it, so the frames are collected innermost first: frame zero is where
 * the failing host call was made, and the last frame is the export the game called. A host function
 * that throws anything becomes this error, which is the containment #3078 asks for: a mod's failure
 * is reported with its grug positions and never escapes as an arbitrary Java exception.
 *
 * <p>{@link #getMessage()} renders grug's own text, which grug-tests pins in each {@code
 * err_runtime/<name>/expected_error.txt}: one {@code called from} line per frame, outermost first
 * and indented four spaces, then the {@code Runtime Error:} line. A host entry that called
 * generated code is one of those frames without a position, as the interpreter prints it. The final
 * {@code <line> $ <source>} line quotes the failing grug source line, which only the caller holding
 * the {@code .grug} text can produce, so the game's error path appends it.
 *
 * <p>A frame carries its own file, because a host entry may call generated code from another {@code
 * .grir} file and the chain then spans two of them.
 *
 * <p>An instruction's position travels as one long, because it is also the value of the generated
 * {@code pos} local that a handler reads; the line is its high half and the column its low half.
 */
public final class GrirRuntimeError extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /**
     * One call site in the chain: a file, a function and the grug position it was at, or a host
     * entry, which is a function name and no position at all.
     */
    public static final class Frame {
        private final String sourceName;
        private final String function;
        private final int line;
        private final int column;

        Frame(String sourceName, String function, int line, int column) {
            this.sourceName = sourceName;
            this.function = function;
            this.line = line;
            this.column = column;
        }

        /** A host entry: grug-rs pushes one with no file path and no source span. */
        private Frame(String function) {
            this(null, function, 0, 0);
        }

        /**
         * The {@code .grir} file the function belongs to, or null for a host entry, which the
         * interpreter records without a file.
         */
        public String sourceName() {
            return sourceName;
        }

        /** Whether this frame is a host entry, which prints without a position. */
        public boolean isHost() {
            return sourceName == null;
        }

        /** The function that was running, which is {@code init_globals} for the module body. */
        public String function() {
            return function;
        }

        /** The grug source line the instruction carries, or 0 for a host entry. */
        public int line() {
            return line;
        }

        /** The grug source column, or 0 for a host entry. */
        public int column() {
            return column;
        }
    }

    private final List<Frame> frames = new ArrayList<Frame>();

    /**
     * Wraps the failure of a host call, taking the innermost call site at the same time: this
     * constructor is what the generated handler for a plain throwable runs.
     */
    public GrirRuntimeError(String sourceName, Throwable cause, String function, long position) {
        // The message is getMessage(), so the cause's own text is never rendered: a toString that
        // throws must not replace the grug error this class exists to report.
        super(null, cause);
        addFrame(sourceName, function, position);
    }

    /** Copies an existing error so its frames belong to the copy and not to the original. */
    private GrirRuntimeError(GrirRuntimeError original) {
        super(null, original.getCause());
        frames.addAll(original.frames);
    }

    /**
     * What a generated handler calls: a grug error passing through gains a frame on a copy, so the
     * same error object thrown through two different call chains does not keep the first chain's
     * frames in the second report, and anything else becomes one with this call site as its
     * innermost frame.
     */
    public static GrirRuntimeError frame(
            Throwable throwable, String sourceName, String function, long position) {
        if (throwable instanceof GrirRuntimeError) {
            return new GrirRuntimeError((GrirRuntimeError) throwable)
                    .addFrame(sourceName, function, position);
        }
        return new GrirRuntimeError(sourceName, throwable, function, position);
    }

    /**
     * What a host entry that called generated code calls when that call failed: the error gains a
     * position-less frame named after the host entry, on a copy, since grug-rs's interpreter pushes
     * exactly that frame for a host function and prints it without a position.
     */
    public static GrirRuntimeError hostFrame(GrirRuntimeError error, String function) {
        return new GrirRuntimeError(error).addHostFrame(function);
    }

    /** Packs a grug position the way the generated {@code pos} local carries it. */
    public static long position(int line, int column) {
        return ((long) line << 32) | (column & 0xffffffffL);
    }

    /** The line of a packed position. */
    static int lineOf(long position) {
        return (int) (position >>> 32);
    }

    /** The column of a packed position. */
    static int columnOf(long position) {
        return (int) position;
    }

    /**
     * Appends a call site as the error leaves a generated method and answers the error itself, so
     * the handler can throw what the frame was added to.
     */
    public GrirRuntimeError addFrame(String sourceName, String function, long position) {
        frames.add(new Frame(sourceName, function, lineOf(position), columnOf(position)));
        return this;
    }

    /** Appends a host entry, which has no position, and answers the error itself. */
    private GrirRuntimeError addHostFrame(String function) {
        frames.add(new Frame(function));
        return this;
    }

    /** How many call sites the error has collected, innermost first. */
    public int frameCount() {
        return frames.size();
    }

    /** The call site at {@code index}, zero being the innermost. */
    public Frame frame(int index) {
        return frames.get(index);
    }

    /**
     * The text grug prints: a {@code called from} line per frame, outermost first, then the {@code
     * Runtime Error:} line naming the failing host call. The {@code <line> $ <source>} tail belongs
     * to the caller, which has the {@code .grug} text and appends it.
     */
    @Override
    public String getMessage() {
        StringBuilder text = new StringBuilder();
        for (int index = frames.size() - 1; index >= 0; index--) {
            Frame frame = frames.get(index);
            text.append("    called from ").append(frame.function());
            if (!frame.isHost()) {
                text.append(" (")
                        .append(frame.sourceName())
                        .append(':')
                        .append(frame.line())
                        .append(':')
                        .append(frame.column())
                        .append(')');
            }
            text.append('\n');
        }
        text.append("Runtime Error: ").append(String.valueOf(getCause().getMessage()));
        return text.toString();
    }
}
