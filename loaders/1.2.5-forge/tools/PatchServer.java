import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Hooks Forge Mod Loader into the vanilla 1.2.5 dedicated server, in searge names.
 *
 * <p>FML ships its server hooks as source patches against a Fernflower decompile, and this build
 * never decompiles the server (the client's MCP snapshot already holds a compiled client, but the
 * server was never built). The few calls those patches add to {@code MinecraftServer} are inserted
 * into the bytecode here instead, at the same places:
 *
 * <ul>
 *   <li>{@code FMLServerHandler.onPreLoad(this)} right after the "Starting minecraft server
 *       version" line of {@code startServer}, which finds and loads every mod;
 *   <li>{@code FMLServerHandler.onLoadComplete()} just before the server builds its {@code
 *       ServerConfigurationManager}, which initialises them;
 *   <li>{@code rescheduleTicks()} then {@code onPreServerTick()} and {@code onPostServerTick()}
 *       around the per-tick method.
 * </ul>
 *
 * <p>FML's patches also add a few public methods to vanilla classes, which FML's own sources call
 * (the registration tables a mod's {@code registerTileEntity} and {@code registerEntityID} reach,
 * {@code StatBase.getName}, the language getters). Those are added here as forwarders to the
 * private members the patches forwarded to. {@code WorldType.addNewBiome} and {@code removeBiome}
 * are empty: the patched world type keeps a biome array that the vanilla server's does not have,
 * and nothing here adds a biome.
 *
 * <p>The other FML server patches (login and packet handling, spawn tables, and so on) are for
 * features a mod using them needs; nothing here reaches them.
 *
 * <p>The joined client's dimension travel is tolerated too: a client that replaces its player at
 * the new level's world spawn after it answered the destination position would be kicked for moving
 * too quickly, so a far move after a test travel is answered with the destination again until the
 * client's moves are inside the limit, with a small budget after which the game's own kick happens,
 * and only the test's travel arms it (#2241). See {@link #tolerateDimensionMove(Map)}.
 *
 * <p>Usage: PatchServer &lt;in.jar&gt; &lt;out.jar&gt;, both in searge names.
 */
public final class PatchServer {

    private static final String SERVER = "net/minecraft/server/MinecraftServer";
    private static final String HANDLER = "cpw/mods/fml/server/FMLServerHandler";
    private static final String START = "func_6008_d";
    private static final String TICK = "func_6018_h";
    private static final String STARTING = "Starting minecraft server version 1.2.5";
    private static final String MANAGER = "net/minecraft/src/ServerConfigurationManager";
    private static final int TRAVEL_MOVES = 20;
    private static final int TRAVEL_CALM = 20;
    private static final String MOVE_ARMING = "net/grug/minecraft/forge125/GrugDimensionMoveArming";

    public static void main(String[] args) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]))) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = in.getNextEntry()) != null) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                int read;
                while ((read = in.read(buffer)) != -1) {
                    bytes.write(buffer, 0, read);
                }
                entries.put(entry.getName(), bytes.toByteArray());
            }
        }
        String target = SERVER + ".class";
        byte[] original = entries.get(target);
        if (original == null) {
            throw new IllegalStateException("No " + target + " in " + args[0]);
        }
        entries.put(target, patch(original));
        addForwarders(entries);
        tolerateDimensionMove(entries);
        traceAppliedMoves(entries);
        traceDamageCalls(entries);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
    }

    private static void addForwarders(Map<String, byte[]> entries) {
        String src = "net/minecraft/src/";
        String cls = "Ljava/lang/Class;";
        String str = "Ljava/lang/String;";
        // StatBase.getName(): the stat's name field.
        edit(
                entries,
                src + "StatBase",
                node -> {
                    InsnList code = new InsnList();
                    code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    code.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_25062_e", str));
                    code.add(new InsnNode(Opcodes.ARETURN));
                    add(node, Opcodes.ACC_PUBLIC, "getName", "()" + str, code);
                });
        edit(
                entries,
                src + "StringTranslate",
                node -> {
                    InsnList language = new InsnList();
                    language.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    language.add(
                            new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_44012_d", str));
                    language.add(new InsnNode(Opcodes.ARETURN));
                    add(node, Opcodes.ACC_PUBLIC, "getCurrentLanguage", "()" + str, language);
                    InsnList table = new InsnList();
                    table.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    table.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD,
                                    node.name,
                                    "field_25081_b",
                                    "Ljava/util/Properties;"));
                    table.add(new InsnNode(Opcodes.ARETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC,
                            "getCurrentLanguageTable",
                            "()Ljava/util/Properties;",
                            table);
                });
        edit(
                entries,
                src + "TileEntity",
                node -> {
                    InsnList code = new InsnList();
                    code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    code.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    code.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    node.name,
                                    "func_187_a",
                                    "(" + cls + str + ")V",
                                    false));
                    code.add(new InsnNode(Opcodes.RETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                            "addNewTileEntityMapping",
                            "(" + cls + str + ")V",
                            code);
                });
        edit(
                entries,
                src + "EntityList",
                node -> {
                    InsnList plain = new InsnList();
                    plain.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    plain.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    plain.add(new VarInsnNode(Opcodes.ILOAD, 2));
                    plain.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    node.name,
                                    "func_563_a",
                                    "(" + cls + str + "I)V",
                                    false));
                    plain.add(new InsnNode(Opcodes.RETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                            "addNewEntityListMapping",
                            "(" + cls + str + "I)V",
                            plain);
                    InsnList egg = new InsnList();
                    egg.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    egg.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    for (int i = 2; i <= 4; i++) {
                        egg.add(new VarInsnNode(Opcodes.ILOAD, i));
                    }
                    egg.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    node.name,
                                    "func_46122_a",
                                    "(" + cls + str + "III)V",
                                    false));
                    egg.add(new InsnNode(Opcodes.RETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                            "addNewEntityListMapping",
                            "(" + cls + str + "III)V",
                            egg);
                    InsnList map = new InsnList();
                    map.add(
                            new FieldInsnNode(
                                    Opcodes.GETSTATIC,
                                    node.name,
                                    "field_849_a",
                                    "Ljava/util/Map;"));
                    map.add(new InsnNode(Opcodes.ARETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                            "getEntityToClassMapping",
                            "()Ljava/util/Map;",
                            map);
                    // The vanilla field is a raw Map, and FML's source reads it as a Map of
                    // classes.
                    ((MethodNode) node.methods.get(node.methods.size() - 1)).signature =
                            "()Ljava/util/Map<Ljava/lang/String;Ljava/lang/Class<+L"
                                    + src
                                    + "Entity;>;>;";
                });
        edit(
                entries,
                src + "WorldType",
                node -> {
                    String biome = "(L" + src + "BiomeGenBase;)V";
                    for (String name : new String[] {"addNewBiome", "removeBiome"}) {
                        InsnList code = new InsnList();
                        code.add(new InsnNode(Opcodes.RETURN));
                        add(node, Opcodes.ACC_PUBLIC, name, biome, code);
                    }
                });
    }

    /**
     * Tolerates the client position a dimension travel of the joined client leaves behind.
     *
     * <p>{@code ServerConfigurationManager.sendPlayerToOtherDimension} (searge {@code
     * func_28168_f}) sends a respawn packet and then the destination position. The joined client
     * reads the respawn first, replaces its player at the new level's world spawn and reports that
     * position every tick. Those moves are farther than the ten-block limit from the connection's
     * last position, and a run slow enough to keep them in flight past the teleport's answer read
     * the burst as a hack and kicked the test player (#2241).
     *
     * <p>{@code NetServerHandler.handleFlying} (searge {@code func_18_a}) now answers, rather than
     * kicks for, a move over the limit while a travel is armed, with the same {@code teleportTo}
     * the vanilla resync uses: the destination goes to the client again and the method returns.
     * Each queued spawn move therefore gets the destination, so the burst converges instead of
     * being swallowed. The arming lasts at most {@value #TRAVEL_MOVES} answered moves, after which
     * the game's own kick happens, and {@value #TRAVEL_CALM} in-limit moves in a row disarm it,
     * whether or not a far move was answered. A far move resets that run. The answer to the
     * travel's own teleport is itself an in-limit move, and a racing client's queued spawn moves
     * follow it, so a single in-limit move cannot end the travel. The first answered move per
     * travel logs one line, so a run's log shows this branch ran.
     *
     * <p>Only a test travel arms it. {@code Grug125ServerAdapter.setDimensionForTest} calls the
     * injected {@code grugArmDimensionTravel} on the player's handler immediately before the
     * server's travel, and no other path sets the field, so a normal client's distance check is
     * unchanged and a portal travel never sees the tolerance.
     *
     * <p>The fall a stalled arrival would book is cleared too (#2516). The handler books every
     * applied move's own Y delta into the player's fall, and a landing move charges the health of
     * what the tick accumulated, so a client that kept falling while the server was stalled turns
     * the batch into one lethal charge when it resumes. A tick that applies more than one of the
     * test player's moves is such a batch, and its moves, plus the first move of the tick after it
     * (the batch's last move can arrive past that tick's packet drain), have the fall cleared
     * before the game books it. A lone move of an ordinary tick is left alone, so a real fall is
     * booked the way the game books it.
     */
    private static void tolerateDimensionMove(Map<String, byte[]> entries) {
        String src = "net/minecraft/src/";
        String handler = src + "NetServerHandler";
        String entity = src + "Entity";
        String player = src + "EntityPlayerMP";
        String state = "grugDimensionMove";
        String budget = "grugDimensionMoves";
        String calm = "grugDimensionCalm";
        String arm = "grugArmDimensionTravel";
        edit(
                entries,
                handler,
                node -> {
                    node.interfaces.add(MOVE_ARMING);
                    node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, state, "I", null, null));
                    node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, budget, "I", null, null));
                    node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, calm, "I", null, null));
                    InsnList set = new InsnList();
                    set.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    set.add(new InsnNode(Opcodes.ICONST_1));
                    set.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, state, "I"));
                    set.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    set.add(new IntInsnNode(Opcodes.BIPUSH, TRAVEL_MOVES));
                    set.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, budget, "I"));
                    set.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    set.add(new InsnNode(Opcodes.ICONST_0));
                    set.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, calm, "I"));
                    set.add(new InsnNode(Opcodes.RETURN));
                    add(node, Opcodes.ACC_PUBLIC, arm, "()V", set);

                    MethodNode flying =
                            find(node, "func_18_a", "(L" + src + "Packet10Flying;)V", handler);
                    JumpInsnNode limit = null;
                    for (AbstractInsnNode i = flying.instructions.getFirst();
                            i != null;
                            i = i.getNext()) {
                        if (i instanceof LdcInsnNode && ((LdcInsnNode) i).cst.equals(100.0d)) {
                            AbstractInsnNode compare = nextOpcode(i);
                            AbstractInsnNode jump = compare == null ? null : nextOpcode(compare);
                            if (compare == null
                                    || (compare.getOpcode() != Opcodes.DCMPL
                                            && compare.getOpcode() != Opcodes.DCMPG)
                                    || !(jump instanceof JumpInsnNode)
                                    || jump.getOpcode() != Opcodes.IFLE) {
                                throw new IllegalStateException(
                                        handler + "." + flying.name + " no longer tests 100.0");
                            }
                            limit = (JumpInsnNode) jump;
                            break;
                        }
                    }
                    if (limit == null) {
                        throw new IllegalStateException(
                                handler + "." + flying.name + " no longer tests 100.0");
                    }

                    // The fall a landing move charges is cleared before the game books it when
                    // this tick is applying a batch of the test player's moves, which only a
                    // stall or a control freeze creates (#2516). The handler books each move's
                    // own Y delta here, and a landing move charges the health of everything the
                    // tick's moves accumulated. A running client sends one move per client tick,
                    // so a running server applies one move per server tick; clearing on a batch's
                    // moves, and on the first move of the tick after it because the batch's last
                    // move can arrive past the packet drain, leaves a lone move booking the way
                    // the game books it. The decisions are core's
                    // GrugForge125Arms#clearsBatchedFall and #stallBatchPendingAfter.
                    MethodInsnNode book = null;
                    for (AbstractInsnNode i = flying.instructions.getFirst();
                            i != null;
                            i = i.getNext()) {
                        if (i instanceof MethodInsnNode) {
                            MethodInsnNode call = (MethodInsnNode) i;
                            if (call.getOpcode() == Opcodes.INVOKEVIRTUAL
                                    && call.owner.equals(player)
                                    && call.name.equals("func_9153_b")
                                    && call.desc.equals("(DZ)V")) {
                                book = call;
                            }
                        }
                    }
                    if (book == null) {
                        throw new IllegalStateException(
                                handler + "." + flying.name + " no longer books the move's fall");
                    }
                    // The call's arguments are the move itself: the player's world Y before the
                    // move, the Y after it and the packet's on-ground flag. The clear goes in
                    // front of them, where the stack is empty and each branch of it is well
                    // formed.
                    AbstractInsnNode[] fall = new AbstractInsnNode[9];
                    AbstractInsnNode after = book;
                    for (int i = fall.length - 1; i >= 0; i--) {
                        after = after.getPrevious();
                        while (after != null && after.getOpcode() < 0) {
                            after = after.getPrevious();
                        }
                        if (after == null) {
                            throw new IllegalStateException(
                                    handler
                                            + "."
                                            + flying.name
                                            + " no longer loads the move's fall arguments");
                        }
                        fall[i] = after;
                    }
                    String playerDesc = "L" + player + ";";
                    boolean loadsFall =
                            isVariable(fall[0], Opcodes.ALOAD, 0)
                                    && isField(
                                            fall[1],
                                            Opcodes.GETFIELD,
                                            node.name,
                                            "field_16_e",
                                            playerDesc)
                                    && isVariable(fall[2], Opcodes.ALOAD, 0)
                                    && isField(
                                            fall[3],
                                            Opcodes.GETFIELD,
                                            node.name,
                                            "field_16_e",
                                            playerDesc)
                                    && isField(
                                            fall[4], Opcodes.GETFIELD, player, "field_321_m", "D")
                                    && isVariable(fall[5], Opcodes.DLOAD, 3)
                                    && fall[6].getOpcode() == Opcodes.DSUB
                                    && isVariable(fall[7], Opcodes.ALOAD, 1)
                                    && isField(
                                            fall[8],
                                            Opcodes.GETFIELD,
                                            src + "Packet10Flying",
                                            "field_67_g",
                                            "Z");
                    if (!loadsFall) {
                        throw new IllegalStateException(
                                handler
                                        + "."
                                        + flying.name
                                        + " no longer books the move's fall from its arguments");
                    }
                    InsnList fallClear = new InsnList();
                    fallClear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    fallClear.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD, node.name, "field_16_e", playerDesc));
                    fallClear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    fallClear.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD, node.name, "field_16_e", playerDesc));
                    fallClear.add(new FieldInsnNode(Opcodes.GETFIELD, player, "field_321_m", "D"));
                    fallClear.add(new VarInsnNode(Opcodes.DLOAD, 3));
                    fallClear.add(new InsnNode(Opcodes.DSUB));
                    fallClear.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    "net/grug/minecraft/forge125/GrugServerRun",
                                    "clearTestPlayerFall",
                                    "(" + playerDesc + "D)V",
                                    false));
                    flying.instructions.insertBefore(fall[0], fallClear);

                    // Inside the branch the limit took: a far move after a travel is answered
                    // with the destination, and the game's own kick is left for the budget's end.
                    LabelNode kick = new LabelNode();
                    LabelNode logged = new LabelNode();
                    InsnList drop = new InsnList();
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, state, "I"));
                    drop.add(new JumpInsnNode(Opcodes.IFEQ, kick));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, budget, "I"));
                    drop.add(new JumpInsnNode(Opcodes.IFLE, kick));
                    // One line per travel, in the leg's log, so a run shows this branch ran.
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, state, "I"));
                    drop.add(new InsnNode(Opcodes.ICONST_1));
                    drop.add(new JumpInsnNode(Opcodes.IF_ICMPNE, logged));
                    drop.add(
                            new FieldInsnNode(
                                    Opcodes.GETSTATIC,
                                    node.name,
                                    "field_20_a",
                                    "Ljava/util/logging/Logger;"));
                    drop.add(
                            new LdcInsnNode(
                                    "answered a move over the limit for a test dimension travel"
                                            + " (#2241)"));
                    drop.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKEVIRTUAL,
                                    "java/util/logging/Logger",
                                    "info",
                                    "(Ljava/lang/String;)V",
                                    false));
                    drop.add(logged);
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new InsnNode(Opcodes.DUP));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, budget, "I"));
                    drop.add(new InsnNode(Opcodes.ICONST_1));
                    drop.add(new InsnNode(Opcodes.ISUB));
                    drop.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, budget, "I"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new InsnNode(Opcodes.ICONST_2));
                    drop.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, state, "I"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new InsnNode(Opcodes.ICONST_0));
                    drop.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, calm, "I"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_9009_g", "D"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_9008_h", "D"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_9007_i", "D"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD, node.name, "field_16_e", "L" + player + ";"));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, entity, "field_316_r", "F"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD, node.name, "field_16_e", "L" + player + ";"));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, entity, "field_315_s", "F"));
                    drop.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKEVIRTUAL,
                                    node.name,
                                    "func_41_a",
                                    "(DDDFF)V",
                                    false));
                    drop.add(new InsnNode(Opcodes.RETURN));
                    drop.add(kick);
                    flying.instructions.insertBefore(nextOpcode(limit), drop);

                    // An in-limit move ends the travel after a run of them in a row. The first
                    // one after arming can be the answer to the travel's own teleport, and a
                    // racing client's queued spawn moves follow that answer, so a single in-limit
                    // move proves nothing; a far move resets the run, and a run of in-limit moves
                    // ends it. This also disarms a travel that never raced, so the tolerance
                    // cannot outlive it.
                    LabelNode inLimit = new LabelNode();
                    InsnList clear = new InsnList();
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, state, "I"));
                    clear.add(new JumpInsnNode(Opcodes.IFEQ, inLimit));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new InsnNode(Opcodes.DUP));
                    clear.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, calm, "I"));
                    clear.add(new InsnNode(Opcodes.ICONST_1));
                    clear.add(new InsnNode(Opcodes.IADD));
                    clear.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, calm, "I"));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, calm, "I"));
                    clear.add(new IntInsnNode(Opcodes.BIPUSH, TRAVEL_CALM));
                    clear.add(new JumpInsnNode(Opcodes.IF_ICMPLT, inLimit));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new InsnNode(Opcodes.ICONST_0));
                    clear.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, state, "I"));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new InsnNode(Opcodes.ICONST_0));
                    clear.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, budget, "I"));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new InsnNode(Opcodes.ICONST_0));
                    clear.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, calm, "I"));
                    clear.add(inLimit);
                    flying.instructions.insertBefore(limit.label.getNext(), clear);
                });
    }

    /**
     * Throwaway diagnostic for #2516: reports every move the server applies for a player, with the
     * Y delta and onGround the game's fall accounting sees, and the state after it ran.
     */
    private static void traceAppliedMoves(Map<String, byte[]> entries) {
        String src = "net/minecraft/src/";
        String player = src + "EntityPlayerMP";
        String run = "net/grug/minecraft/forge125/GrugServerRun";
        edit(
                entries,
                player,
                node -> {
                    MethodNode move = find(node, "func_9153_b", "(DZ)V", player);
                    InsnList before = new InsnList();
                    before.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    before.add(new VarInsnNode(Opcodes.DLOAD, 1));
                    before.add(new VarInsnNode(Opcodes.ILOAD, 3));
                    before.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    run,
                                    "traceMoveBefore",
                                    "(L" + player + ";DZ)V",
                                    false));
                    move.instructions.insert(before);
                    InsnList after = new InsnList();
                    after.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    after.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    run,
                                    "traceMoveAfter",
                                    "(L" + player + ";)V",
                                    false));
                    for (AbstractInsnNode i = move.instructions.getFirst();
                            i != null;
                            i = i.getNext()) {
                        if (i.getOpcode() == Opcodes.RETURN) {
                            move.instructions.insertBefore(i, after);
                        }
                    }
                });
    }

    /**
     * Throwaway diagnostic for #2516: every damage call on a player, with the source the game
     * passes, so a health loss the move clamp did not book names what dealt it.
     */
    private static void traceDamageCalls(Map<String, byte[]> entries) {
        String src = "net/minecraft/src/";
        String player = src + "EntityPlayerMP";
        String source = src + "DamageSource";
        String run = "net/grug/minecraft/forge125/GrugServerRun";
        edit(
                entries,
                player,
                node -> {
                    MethodNode damage = find(node, "func_121_a", "(L" + source + ";I)Z", player);
                    InsnList before = new InsnList();
                    before.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    before.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    before.add(new VarInsnNode(Opcodes.ILOAD, 2));
                    before.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    run,
                                    "traceDamage",
                                    "(L" + player + ";L" + source + ";I)V",
                                    false));
                    damage.instructions.insert(before);
                    MethodNode death = find(node, "func_142_f", "(L" + source + ";)V", player);
                    InsnList died = new InsnList();
                    died.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    died.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    died.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    run,
                                    "traceDeath",
                                    "(L" + player + ";L" + source + ";)V",
                                    false));
                    death.instructions.insert(died);
                });
    }

    private static void edit(
            Map<String, byte[]> entries,
            String name,
            java.util.function.Consumer<ClassNode> change) {
        byte[] original = entries.get(name + ".class");
        if (original == null) {
            throw new IllegalStateException("No " + name + ".class in the server jar");
        }
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        change.accept(node);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        entries.put(name + ".class", writer.toByteArray());
    }

    private static void add(ClassNode node, int access, String name, String desc, InsnList code) {
        MethodNode method = new MethodNode(access, name, desc, null, null);
        method.instructions = code;
        node.methods.add(method);
    }

    private static byte[] patch(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        MethodNode start = find(node, START, "()Z");
        MethodNode tick = find(node, TICK, "()V");

        // After the info call that follows the "Starting minecraft server version" constant.
        AbstractInsnNode starting = null;
        for (AbstractInsnNode i = start.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof LdcInsnNode && STARTING.equals(((LdcInsnNode) i).cst)) {
                starting = i;
                break;
            }
        }
        if (starting == null) {
            throw new IllegalStateException(START + " never logs \"" + STARTING + "\"");
        }
        AbstractInsnNode info = starting.getNext();
        if (!(info instanceof MethodInsnNode) || !((MethodInsnNode) info).name.equals("info")) {
            throw new IllegalStateException(
                    START + " does not call info after \"" + STARTING + "\"");
        }
        InsnList preLoad = new InsnList();
        preLoad.add(
                new MethodInsnNode(
                        Opcodes.INVOKESTATIC, HANDLER, "instance", "()L" + HANDLER + ";", false));
        preLoad.add(new VarInsnNode(Opcodes.ALOAD, 0));
        preLoad.add(
                new MethodInsnNode(
                        Opcodes.INVOKEVIRTUAL, HANDLER, "onPreLoad", "(L" + SERVER + ";)V", false));
        start.instructions.insert(info, preLoad);

        // Before `new ServerConfigurationManager(this)`.
        AbstractInsnNode manager = null;
        for (AbstractInsnNode i = start.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() == Opcodes.NEW && ((TypeInsnNode) i).desc.equals(MANAGER)) {
                manager = i;
                break;
            }
        }
        if (manager == null) {
            throw new IllegalStateException(START + " never creates a " + MANAGER);
        }
        start.instructions.insertBefore(manager, handlerCall("onLoadComplete"));

        tick.instructions.insert(handlerCall("onPreServerTick"));
        // FML's own patch schedules the tick handlers first; without it none is ever due.
        InsnList reschedule = new InsnList();
        reschedule.add(
                new MethodInsnNode(
                        Opcodes.INVOKESTATIC,
                        "cpw/mods/fml/common/FMLCommonHandler",
                        "instance",
                        "()Lcpw/mods/fml/common/FMLCommonHandler;",
                        false));
        reschedule.add(
                new MethodInsnNode(
                        Opcodes.INVOKEVIRTUAL,
                        "cpw/mods/fml/common/FMLCommonHandler",
                        "rescheduleTicks",
                        "()V",
                        false));
        tick.instructions.insert(reschedule);
        for (AbstractInsnNode i = tick.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() == Opcodes.RETURN) {
                tick.instructions.insertBefore(i, handlerCall("onPostServerTick"));
            }
        }

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static InsnList handlerCall(String name) {
        InsnList list = new InsnList();
        list.add(
                new MethodInsnNode(
                        Opcodes.INVOKESTATIC, HANDLER, "instance", "()L" + HANDLER + ";", false));
        list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, HANDLER, name, "()V", false));
        return list;
    }

    /**
     * The next instruction that runs, skipping the line numbers and labels a decompiled method
     * carries.
     */
    private static AbstractInsnNode nextOpcode(AbstractInsnNode node) {
        AbstractInsnNode next = node.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next;
    }

    /** Whether {@code node} is a local variable load of that kind and slot. */
    private static boolean isVariable(AbstractInsnNode node, int opcode, int index) {
        return node.getOpcode() == opcode
                && node instanceof VarInsnNode
                && ((VarInsnNode) node).var == index;
    }

    /** Whether {@code node} is a field access of that owner, name, type and kind. */
    private static boolean isField(
            AbstractInsnNode node, int opcode, String owner, String name, String desc) {
        if (node.getOpcode() != opcode || !(node instanceof FieldInsnNode)) {
            return false;
        }
        FieldInsnNode field = (FieldInsnNode) node;
        return field.owner.equals(owner) && field.name.equals(name) && field.desc.equals(desc);
    }

    private static MethodNode find(ClassNode node, String name, String desc, String owner) {
        for (Object o : node.methods) {
            MethodNode method = (MethodNode) o;
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method;
            }
        }
        throw new IllegalStateException(owner + "." + name + desc + " not found");
    }

    private static MethodNode find(ClassNode node, String name, String desc) {
        for (Object o : node.methods) {
            MethodNode method = (MethodNode) o;
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method;
            }
        }
        throw new IllegalStateException(SERVER + "." + name + desc + " not found");
    }
}
