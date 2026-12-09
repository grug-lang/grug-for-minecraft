package net.grug.minecraft.core.grir;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the text form of grug IR into {@link GrirFile}.
 *
 * <p>The facts the format does not imply are these. A line that computes something starts with its
 * destination, as a temp and its storage class ({@code t<number>: <type> = ...}); a call whose
 * result nobody wants is just the callee, with no keyword and no destination. The grug source
 * position is a {@code @line:column} suffix that a line prints only when it differs from the
 * previous line's, so the reader carries the last one forward. A function header is {@code export},
 * {@code helper} or {@code host} followed by the name and the parameters, and it is what decides
 * which function a body belongs to, never indentation, because a label sits in the leftmost column
 * while the instructions around it are indented.
 *
 * <p>A callee's leading underscore decides where it lives: grug-ir#45 makes a local function's name
 * start with one and a host function's name never do, so the parser keeps the name and the compiler
 * resolves it.
 */
final class GrirParser {
    private static final Pattern POSITION = Pattern.compile(" @(\\d+):(\\d+)$");
    private static final Pattern NUMBER = Pattern.compile("-?[0-9]+(\\.[0-9]+)?([eE][+-]?[0-9]+)?");
    private static final int MAX_PARAMETER_SLOTS = 255;

    private final String sourceName;
    private final String[] lines;
    private int lastLine;
    private int lastColumn;

    private GrirParser(String sourceName, String text) {
        this.sourceName = sourceName;
        this.lines = text.split("\n", -1);
    }

    static GrirFile parse(String sourceName, String text) {
        return new GrirParser(sourceName, text).parse();
    }

    private GrirFile parse() {
        GrirFile file = new GrirFile();
        List<GrirInstr> body = file.module;
        for (int index = 0; index < lines.length; index++) {
            int textLine = index + 1;
            String raw = lines[index];
            if (raw.endsWith("\r")) {
                raw = raw.substring(0, raw.length() - 1);
            }
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("export ")
                    || line.startsWith("helper ")
                    || line.startsWith("host ")) {
                GrirFunction function = function(line, textLine);
                file.functions.add(function);
                body = function.body;
                lastLine = 0;
                lastColumn = 0;
                continue;
            }
            body.add(instruction(line, textLine));
        }
        return file;
    }

    private GrirFunction function(String line, int textLine) {
        int space = line.indexOf(' ');
        int open = line.indexOf('(', space);
        int close = line.lastIndexOf(')');
        if (open < space || close < open) {
            throw error(
                    textLine,
                    "function header is not 'export|helper|host name(parameters) return'");
        }
        String name = line.substring(space + 1, open);
        if (!isName(name)) {
            throw error(textLine, "not a function name: " + name);
        }
        List<String> names = new ArrayList<String>();
        List<GrirStorage> types = new ArrayList<GrirStorage>();
        int slots = 0;
        String parameters = line.substring(open + 1, close).trim();
        if (!parameters.isEmpty()) {
            for (String parameter : parameters.split(", ")) {
                int colon = parameter.indexOf(": ");
                if (colon < 0) {
                    throw error(textLine, "parameter is not 'name: type'");
                }
                String parameterName = parameter.substring(0, colon);
                if (!isName(parameterName)) {
                    throw error(textLine, "not a parameter name: " + parameterName);
                }
                GrirStorage type = storage(parameter.substring(colon + 2), textLine);
                slots += type.slots();
                if (slots > MAX_PARAMETER_SLOTS) {
                    throw error(
                            textLine,
                            "a function takes at most "
                                    + MAX_PARAMETER_SLOTS
                                    + " parameter slots, and this header takes more");
                }
                names.add(parameterName);
                types.add(type);
            }
        }
        String rest = line.substring(close + 1).trim();
        GrirStorage returnType =
                rest.isEmpty() || "void".equals(rest) ? null : storage(rest, textLine);
        return new GrirFunction(
                name, textLine, line.startsWith("export "), names, types, returnType);
    }

    private GrirInstr instruction(String line, int textLine) {
        if (line.startsWith("call ")) {
            throw error(
                    textLine, "'call' is not an instruction: write the callee alone, as f(...)");
        }
        Matcher position = POSITION.matcher(line);
        if (position.find()) {
            lastLine = positionNumber(position.group(1), textLine);
            lastColumn = positionNumber(position.group(2), textLine);
            line = line.substring(0, position.start());
        }
        long at = GrirRuntimeError.position(lastLine, lastColumn);
        if (isLabel(line)) {
            return GrirInstr.label(line.substring(0, line.length() - 1), at, textLine);
        }
        if ("return".equals(line)) {
            return GrirInstr.ret(null, at, textLine);
        }
        if (line.startsWith("return ")) {
            return GrirInstr.ret(value(line.substring(7), textLine), at, textLine);
        }
        if (line.startsWith("goto ")) {
            return GrirInstr.jump(
                    GrirInstr.Op.GOTO, line.substring(5).trim(), null, false, at, textLine);
        }
        if (line.startsWith("ifnot ")) {
            return conditional(line.substring(6), true, at, textLine);
        }
        if (line.startsWith("if ")) {
            return conditional(line.substring(3), false, at, textLine);
        }
        int equals = separator(line);
        if (equals >= 0) {
            return store(
                    line.substring(0, equals),
                    value(line.substring(equals + 3), textLine),
                    at,
                    textLine);
        }
        GrirValue call = value(line, textLine);
        if (call.kind != GrirValue.Kind.CALL) {
            throw error(textLine, "unknown instruction: " + line);
        }
        return GrirInstr.call(call.name, call.generics, call.args, at, textLine);
    }

    private GrirInstr conditional(String rest, boolean inverted, long at, int textLine) {
        int split = rest.indexOf(" goto ");
        if (split < 0) {
            throw error(textLine, "a conditional is 'if|ifnot value goto label'");
        }
        return GrirInstr.jump(
                GrirInstr.Op.IF,
                rest.substring(split + 6).trim(),
                value(rest.substring(0, split), textLine),
                inverted,
                at,
                textLine);
    }

    private GrirInstr store(String left, GrirValue value, long at, int textLine) {
        if (left.startsWith("member ")) {
            return declaration(GrirInstr.Store.MEMBER, left.substring(7), value, at, textLine);
        }
        if (left.startsWith("local ")) {
            return declaration(GrirInstr.Store.LOCAL, left.substring(6), value, at, textLine);
        }
        if (left.indexOf(": ") >= 0) {
            return declaration(GrirInstr.Store.TEMP, left, value, at, textLine);
        }
        if (!isName(left)) {
            throw error(textLine, "not a name: " + left);
        }
        return GrirInstr.store(GrirInstr.Store.ASSIGN, left, null, value, at, textLine);
    }

    private GrirInstr declaration(
            GrirInstr.Store store, String left, GrirValue value, long at, int textLine) {
        int colon = left.indexOf(": ");
        if (colon < 0) {
            throw error(textLine, "a declaration is 'name: type'");
        }
        String name = left.substring(0, colon);
        if (!isName(name)) {
            throw error(textLine, "not a name: " + name);
        }
        return GrirInstr.store(
                store, name, storage(left.substring(colon + 2), textLine), value, at, textLine);
    }

    private GrirStorage storage(String name, int textLine) {
        GrirStorage storage = GrirStorage.ofTypeName(name);
        if (storage == null) {
            throw error(textLine, "unknown type name: " + name);
        }
        return storage;
    }

    /**
     * The index of the {@code " = "} that separates a destination from its value, or -1 when the
     * line has none. A string literal may itself contain {@code " = "}, so the scan skips the
     * inside of one, including an escaped quote or backslash; a call whose only separator is inside
     * an argument is therefore a call and not a store.
     */
    private static int separator(String line) {
        boolean inString = false;
        for (int index = 0; index < line.length(); index++) {
            char character = line.charAt(index);
            if (inString) {
                if (character == '\\') {
                    index++;
                } else if (character == '"') {
                    inString = false;
                }
            } else if (character == '"') {
                inString = true;
            } else if (character == ' '
                    && index + 2 < line.length()
                    && line.charAt(index + 1) == '='
                    && line.charAt(index + 2) == ' ') {
                return index;
            }
        }
        return -1;
    }

    /** One half of an {@code @line:column} suffix, which must fit in 32 bits and start at 1. */
    private int positionNumber(String digits, int textLine) {
        int number;
        try {
            number = Integer.parseInt(digits);
        } catch (NumberFormatException exception) {
            throw error(textLine, "a position is out of range: " + digits);
        }
        if (number < 1) {
            throw error(textLine, "a position must be at least 1: " + digits);
        }
        return number;
    }

    private GrirValue value(String text, int textLine) {
        String value = text.trim();
        if (value.isEmpty()) {
            throw error(textLine, "missing value");
        }
        if (value.startsWith("\"") || value.startsWith("r\"") || value.startsWith("e\"")) {
            return string(value, textLine);
        }
        if ("true".equals(value)) {
            return GrirValue.bool(true, textLine);
        }
        if ("false".equals(value)) {
            return GrirValue.bool(false, textLine);
        }
        int space = value.indexOf(' ');
        if (space > 0) {
            String operation = value.substring(0, space);
            GrirValue.BinOp binary = GrirValue.BinOp.ofName(operation);
            if (binary != null) {
                List<String> operands = operands(value.substring(space + 1), 2, textLine);
                return GrirValue.binary(
                        binary,
                        value(operands.get(0), textLine),
                        value(operands.get(1), textLine),
                        textLine);
            }
            GrirValue.UnOp unary = GrirValue.UnOp.ofName(operation);
            if (unary != null) {
                List<String> operands = operands(value.substring(space + 1), 1, textLine);
                return GrirValue.unary(unary, value(operands.get(0), textLine), textLine);
            }
        }
        int paren = value.indexOf('(');
        if (paren >= 0 && value.endsWith(")")) {
            return call(value, paren, textLine);
        }
        if (NUMBER.matcher(value).matches()) {
            return GrirValue.number(Double.parseDouble(value), textLine);
        }
        if (!isName(value)) {
            throw error(textLine, "unknown instruction: " + value);
        }
        return GrirValue.ref(value, textLine);
    }

    private GrirValue call(String text, int paren, int textLine) {
        String callee = text.substring(0, paren);
        String arguments = text.substring(paren + 1, text.length() - 1);
        List<String> generics = new ArrayList<String>();
        int bracket = callee.indexOf('[');
        if (bracket >= 0) {
            if (!callee.endsWith("]")) {
                throw error(textLine, "a generic instance is 'name[type, ...]'");
            }
            generics = generics(callee.substring(bracket + 1, callee.length() - 1), textLine);
            callee = callee.substring(0, bracket);
        }
        if (!isName(callee)) {
            throw error(textLine, "not a function name: " + callee);
        }
        List<GrirValue> args = new ArrayList<GrirValue>();
        int depth = 0;
        int start = 0;
        for (int index = 0; index < arguments.length(); index++) {
            char character = arguments.charAt(index);
            if (character == '"') {
                index = skipString(arguments, index + 1, textLine);
            } else if (character == '[') {
                depth++;
            } else if (character == ']') {
                depth--;
            } else if (character == ',' && depth == 0) {
                args.add(value(arguments.substring(start, index), textLine));
                start = index + 1;
            }
        }
        if (!arguments.trim().isEmpty()) {
            args.add(value(arguments.substring(start), textLine));
        }
        return GrirValue.call(callee, generics, args, textLine);
    }

    private List<String> generics(String text, int textLine) {
        List<String> generics = new ArrayList<String>();
        int depth = 0;
        int start = 0;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == '[') {
                depth++;
            } else if (character == ']') {
                depth--;
                if (depth < 0) {
                    throw error(textLine, "unbalanced ']' in a generic instance");
                }
            } else if (character == ',' && depth == 0) {
                generics.add(typeExpression(text.substring(start, index), textLine));
                start = index + 1;
            }
        }
        if (depth != 0) {
            throw error(textLine, "unbalanced '[' in a generic instance");
        }
        generics.add(typeExpression(text.substring(start), textLine));
        return generics;
    }

    private String typeExpression(String text, int textLine) {
        String expression = text.replace(" ", "");
        if (expression.isEmpty()) {
            throw error(textLine, "empty type in a generic instance");
        }
        return expression;
    }

    /**
     * Splits an operation's operands on the spaces that are not inside a quoted string, so a string
     * literal with a space stays one operand. An escaped quote does not end the literal.
     */
    private List<String> operands(String text, int count, int textLine) {
        List<String> operands = new ArrayList<String>();
        int index = 0;
        while (index < text.length()) {
            if (text.charAt(index) == ' ') {
                index++;
                continue;
            }
            int start = index;
            boolean quoted = false;
            while (index < text.length()) {
                char character = text.charAt(index);
                if (quoted && character == '\\' && index + 1 < text.length()) {
                    index += 2;
                } else if (character == '"') {
                    quoted = !quoted;
                    index++;
                } else if (!quoted && character == ' ') {
                    break;
                } else {
                    index++;
                }
            }
            operands.add(text.substring(start, index));
        }
        if (operands.size() != count) {
            throw error(textLine, "an operation takes " + count + " operands");
        }
        return operands;
    }

    private GrirValue string(String text, int textLine) {
        int quote = text.indexOf('"');
        if (!text.endsWith("\"") || text.length() < quote + 2) {
            throw error(textLine, "unterminated string literal");
        }
        return GrirValue.string(
                unescape(text.substring(quote + 1, text.length() - 1), textLine), textLine);
    }

    private String unescape(String text, int textLine) {
        StringBuilder unescaped = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character != '\\') {
                unescaped.append(character);
                continue;
            }
            if (index + 1 == text.length()) {
                throw error(textLine, "string ends with a backslash");
            }
            char escaped = text.charAt(++index);
            if (escaped == '"') {
                unescaped.append('"');
            } else if (escaped == '\\') {
                unescaped.append('\\');
            } else if (escaped == 't') {
                unescaped.append('\t');
            } else if (escaped == 'n') {
                unescaped.append('\n');
            } else if (escaped == 'r') {
                unescaped.append('\r');
            } else {
                throw error(textLine, "unknown string escape: \\" + escaped);
            }
        }
        return unescaped.toString();
    }

    private int skipString(String text, int from, int textLine) {
        int index = from;
        while (index < text.length()) {
            char character = text.charAt(index);
            if (character == '\\') {
                index += 2;
            } else if (character == '"') {
                return index;
            } else {
                index++;
            }
        }
        throw error(textLine, "unterminated string literal");
    }

    private static boolean isLabel(String line) {
        return line.length() > 1 && line.endsWith(":") && line.indexOf(' ') < 0;
    }

    private static boolean isName(String text) {
        if (text.isEmpty() || !Character.isLetter(text.charAt(0)) && text.charAt(0) != '_') {
            return false;
        }
        for (int index = 1; index < text.length(); index++) {
            char character = text.charAt(index);
            if (!Character.isLetterOrDigit(character) && character != '_') {
                return false;
            }
        }
        return true;
    }

    private GrirCompileException error(int textLine, String message) {
        return new GrirCompileException(sourceName, textLine, message);
    }
}
