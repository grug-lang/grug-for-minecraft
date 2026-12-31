package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.grug.GrugErrors;
import net.grug.minecraft.grug.GrugTestContexts;
import net.grug.minecraft.grug.HostFunctions;
import net.grug.minecraft.grug.Vec3;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

/** Both ends of the test-control channel, wired to each other the way a loader's packets do. */
class GrugControlTest {
    private static final String PLAYER = "alice";

    /** The eye a capture names; these tests are about the wire, not about where it was drawn. */
    private static final Vec3 EYE = new Vec3(0.5, 65.62, 0.5);

    /** A client whose frame is a solid colour, and that answers on the calling thread. */
    private static class Loopback implements GrugControlServer.Link, GrugControlClient.Link {
        GrugControlServer server;
        GrugControlClient client;
        boolean connected = true;
        boolean mayStart = true;
        final List<byte[]> toClient = new ArrayList<>();
        boolean flushed = false;
        final List<byte[]> toServer = new ArrayList<>();

        /**
         * The server's flushes and asks in the order it made them, so a test can tell a flush that
         * came before its question from one that came after.
         */
        final List<String> order = new ArrayList<>();

        /** What was sent to a player other than {@link #PLAYER}, as "player type". */
        final List<String> others = new ArrayList<>();

        @Override
        public boolean sendToStarter(Object starter, byte[] message) {
            if (!connected) return false;
            if (!PLAYER.equals(starter)) {
                others.add(starter + " " + GrugControlWire.decode(message).type);
                return true;
            }
            order.add("ask");
            toClient.add(message);
            client.onMessage(message);
            return true;
        }

        @Override
        public void flushWorld() {
            flushed = true;
            order.add("flush");
        }

        /** How many times the server asked the loader to apply the client's queued work. */
        int drained = 0;

        @Override
        public void applyClientWork() {
            drained++;
        }

        /** The gives the server applied, as {@code item x count}, in the order it applied them. */
        final List<String> given = new ArrayList<>();

        @Override
        public void applyGive(String item, int count) {
            given.add(item + "x" + count);
        }

        /**
         * The clears of the server's cursor the server applied (#1389), in order with the gives.
         */
        @Override
        public void applyDeleteCarried() {
            given.add("deleteCarried");
        }

        /**
         * The block entity changes the server applied (#1759), in order with the gives. A refusal
         * is answered so a test can see what the sender was told.
         */
        String refusal;

        @Override
        public String applyDropInventory(Object player, double x, double y, double z) {
            given.add("drop " + player + " " + x + "," + y + "," + z);
            return refusal;
        }

        @Override
        public String applySetItemInSlot(
                Object player, double x, double y, double z, double slot, String item, int count) {
            given.add(
                    "slot " + player + " " + x + "," + y + "," + z + " " + slot + " " + item + "x"
                            + count);
            return refusal;
        }

        @Override
        public boolean mayStartRun(Object sender) {
            return mayStart;
        }

        @Override
        public void send(byte[] message) {
            toServer.add(message);
            server.onMessage(PLAYER, message);
        }
    }

    private static Loopback wire(long timeoutMillis, int dropWidth, GrugControlClient.Capturer c) {
        return wire(timeoutMillis, dropWidth, -1, c);
    }

    private static Loopback wire(
            long timeoutMillis, int dropWidth, int lateWidth, GrugControlClient.Capturer c) {
        Loopback loop = new Loopback();
        loop.server = new GrugControlServer(loop, timeoutMillis);
        loop.client = new GrugControlClient(loop, c, NO_CALLS, dropWidth, lateWidth);
        return loop;
    }

    /** A caller that fails the test if a call reaches it. */
    private static final GrugControlClient.Caller NO_CALLS =
            new GrugControlClient.Caller() {
                @Override
                public boolean hasSound(String path) {
                    throw new AssertionError("no call was expected");
                }

                @Override
                public void playUiSound(String path, double volume, double pitch) {
                    throw new AssertionError("no call was expected");
                }

                @Override
                public boolean holdsBlocks(GrugBlockRegion.Expected expected) {
                    return true;
                }

                @Override
                public boolean isWorldSettled() {
                    throw new AssertionError("no settle ask was expected");
                }

                @Override
                public void forgetSettledFrames() {
                    throw new AssertionError("no settle ask was expected");
                }

                @Override
                public long screenIdentity() {
                    throw new AssertionError("no screen call was expected");
                }

                @Override
                public double screenRead(String read) {
                    throw new AssertionError("no screen call was expected");
                }

                @Override
                public boolean pressScreenKey(
                        int key, boolean ctrl, boolean shift, boolean release) {
                    throw new AssertionError("no screen call was expected");
                }

                @Override
                public boolean pressScreenKeyAltgr(int key) {
                    throw new AssertionError("no screen call was expected");
                }

                @Override
                public boolean scrollScreen(double x, double y, double delta) {
                    throw new AssertionError("no screen call was expected");
                }

                @Override
                public void closeScreen() {
                    throw new AssertionError("no screen call was expected");
                }

                @Override
                public double camera(int axis) {
                    throw new AssertionError("no camera call was expected");
                }

                @Override
                public boolean clickScreen(double x, double y, int button) {
                    throw new AssertionError("no screen call was expected");
                }

                @Override
                public void openInventory() {
                    throw new AssertionError("no screen call was expected");
                }

                @Override
                public double savedNumber(double x, double y, double z, String name) {
                    throw new AssertionError("no saved-number call was expected");
                }

                @Override
                public boolean clientBlockEntityPresent(double x, double y, double z) {
                    throw new AssertionError("no client block entity call was expected");
                }

                @Override
                public long clientLightFingerprint(double x, double y, double z) {
                    throw new AssertionError("no light call was expected");
                }

                @Override
                public boolean overlaySupported() {
                    throw new AssertionError("no overlay call was expected");
                }

                @Override
                public boolean overlayDrawn(String mod) {
                    throw new AssertionError("no overlay call was expected");
                }

                @Override
                public boolean overlayFirstFrameCleared(String mod) {
                    throw new AssertionError("no overlay call was expected");
                }

                @Override
                public boolean worldOverlaySupported() {
                    throw new AssertionError("no overlay call was expected");
                }

                @Override
                public boolean worldOverlayDrawn(String mod) {
                    throw new AssertionError("no overlay call was expected");
                }

                @Override
                public void pressWorldKey(String mod, int key, boolean ctrl) {
                    throw new AssertionError("no overlay call was expected");
                }

                @Override
                public boolean miningCrack(double x, double y, double z) {
                    throw new AssertionError("no call was expected");
                }

                @Override
                public void modFileState(String path, int stateIndex) {
                    throw new AssertionError("no call was expected");
                }

                @Override
                public boolean normalization(int operation) {
                    throw new AssertionError("no call was expected");
                }

                @Override
                public double inventoryCount(String itemName) {
                    return 0;
                }

                @Override
                public double reloadCount(String path, boolean loaderReloads) {
                    throw new AssertionError("no call was expected");
                }

                @Override
                public boolean blockSelectionContains(
                        double x, double y, double z, double pointX, double pointY, double pointZ) {
                    throw new AssertionError("no call was expected");
                }
            };

    private static Loopback wireCalls(long timeoutMillis, GrugControlClient.Caller caller) {
        Loopback loop = new Loopback();
        loop.server = new GrugControlServer(loop, timeoutMillis);
        loop.client = new GrugControlClient(loop, solid(0), caller, -1, -1);
        return loop;
    }

    /**
     * A loader whose game thread handles at most {@code batch} packets per drain, with the press's
     * click packet and the client's barrier queued behind {@code ahead} packets the client wrote
     * earlier. A pass is bounded exactly as the game's own connection tick is on a1 and b1.7.3 (101
     * packets), so one drain cannot reach a barrier that sits behind more than that (#1393). The
     * queue is what proves the order: a barrier can only be handled after the click packet in front
     * of it, and the click only after the packets in front of that.
     */
    private static final class BoundedClickLink
            implements GrugControlServer.Link, GrugControlClient.Link {
        final GrugControlServer server;
        final GrugControlClient client;
        final int batch;
        final List<String> queued = new ArrayList<>();
        int drains;
        int clicksApplied;
        boolean barrierHandled;

        /** A client whose barrier is lost, which is the report arm: no message ever arrives. */
        boolean dropBarrier;

        BoundedClickLink(int batch, int ahead) {
            this.batch = batch;
            for (int at = 0; at < ahead; at++) {
                queued.add("other " + at);
            }
            ScreenCalls screens = new ScreenCalls();
            screens.onPress = () -> queued.add("click");
            server = new GrugControlServer(this, 1000);
            client = new GrugControlClient(this, solid(0), screens, -1, -1);
        }

        @Override
        public boolean sendToStarter(Object starter, byte[] message) {
            client.onMessage(message);
            return true;
        }

        @Override
        public void flushWorld() {}

        @Override
        public void applyClientWork() {
            drains++;
            for (int handled = 0; handled < batch && !queued.isEmpty(); handled++) {
                String next = queued.remove(0);
                if (next.equals("click")) {
                    clicksApplied++;
                } else if (next.equals("barrier")) {
                    barrierHandled = true;
                    server.onMessage(PLAYER, GrugControlWire.clickWritten());
                }
            }
        }

        @Override
        public boolean mayStartRun(Object sender) {
            return true;
        }

        @Override
        public void send(byte[] message) {
            if (message.length == 1 && message[0] == GrugControlWire.CLICK_WRITTEN) {
                // Left to the game thread, as every loader's onRead leaves it: it waits in the
                // connection's queue behind the click packet the press wrote.
                if (!dropBarrier) {
                    queued.add("barrier");
                }
                return;
            }
            // An answer is taken on the reader thread, as every loader's onRead takes it.
            server.onMessage(PLAYER, message);
        }
    }

    /** A caller that knows the sound "random.click" and records what it was asked to play. */
    private static final class Sounds implements GrugControlClient.Caller {
        final List<String> played = new ArrayList<>();

        @Override
        public boolean hasSound(String path) {
            return path.equals("random.click");
        }

        @Override
        public void playUiSound(String path, double volume, double pitch) {
            played.add(path + " " + volume + " " + pitch);
        }

        @Override
        public boolean holdsBlocks(GrugBlockRegion.Expected expected) {
            return true;
        }

        @Override
        public boolean isWorldSettled() {
            throw new AssertionError("no settle ask was expected");
        }

        @Override
        public void forgetSettledFrames() {
            throw new AssertionError("no settle ask was expected");
        }

        @Override
        public long screenIdentity() {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public double screenRead(String read) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public boolean pressScreenKeyAltgr(int key) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public boolean scrollScreen(double x, double y, double delta) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public void closeScreen() {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public double camera(int axis) {
            throw new AssertionError("no camera call was expected");
        }

        @Override
        public boolean clickScreen(double x, double y, int button) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public void openInventory() {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public double savedNumber(double x, double y, double z, String name) {
            throw new AssertionError("no saved-number call was expected");
        }

        @Override
        public boolean clientBlockEntityPresent(double x, double y, double z) {
            throw new AssertionError("no client block entity call was expected");
        }

        @Override
        public long clientLightFingerprint(double x, double y, double z) {
            throw new AssertionError("no light call was expected");
        }

        @Override
        public boolean overlaySupported() {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean overlayDrawn(String mod) {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean overlayFirstFrameCleared(String mod) {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean worldOverlaySupported() {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean worldOverlayDrawn(String mod) {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public void pressWorldKey(String mod, int key, boolean ctrl) {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean miningCrack(double x, double y, double z) {
            throw new AssertionError("no call was expected");
        }

        @Override
        public void modFileState(String path, int stateIndex) {
            throw new AssertionError("no call was expected");
        }

        @Override
        public boolean normalization(int operation) {
            throw new AssertionError("no call was expected");
        }

        @Override
        public double inventoryCount(String itemName) {
            return 0;
        }

        @Override
        public double reloadCount(String path, boolean loaderReloads) {
            throw new AssertionError("no call was expected");
        }

        @Override
        public boolean blockSelectionContains(
                double x, double y, double z, double pointX, double pointY, double pointZ) {
            throw new AssertionError("no call was expected");
        }
    }

    /** A client whose settle answer the test decides, and which counts the frames it forgets. */
    private static final class Settled implements GrugControlClient.Caller {
        boolean settled;
        int forgotten;
        int askedSettled;
        long screen;
        boolean holds = true;
        GrugBlockRegion.Expected asked;

        @Override
        public boolean holdsBlocks(GrugBlockRegion.Expected expected) {
            asked = expected;
            return expected == null || holds;
        }

        @Override
        public boolean hasSound(String path) {
            throw new AssertionError("no sound call was expected");
        }

        @Override
        public void playUiSound(String path, double volume, double pitch) {
            throw new AssertionError("no sound call was expected");
        }

        @Override
        public boolean isWorldSettled() {
            askedSettled++;
            return settled;
        }

        @Override
        public void forgetSettledFrames() {
            forgotten++;
        }

        @Override
        public long screenIdentity() {
            return screen;
        }

        @Override
        public double screenRead(String read) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public boolean pressScreenKeyAltgr(int key) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public boolean scrollScreen(double x, double y, double delta) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public void closeScreen() {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public double camera(int axis) {
            throw new AssertionError("no camera call was expected");
        }

        @Override
        public boolean clickScreen(double x, double y, int button) {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public void openInventory() {
            throw new AssertionError("no screen call was expected");
        }

        @Override
        public double savedNumber(double x, double y, double z, String name) {
            throw new AssertionError("no saved-number call was expected");
        }

        @Override
        public boolean clientBlockEntityPresent(double x, double y, double z) {
            throw new AssertionError("no client block entity call was expected");
        }

        @Override
        public long clientLightFingerprint(double x, double y, double z) {
            throw new AssertionError("no light call was expected");
        }

        @Override
        public boolean overlaySupported() {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean overlayDrawn(String mod) {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean overlayFirstFrameCleared(String mod) {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean worldOverlaySupported() {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean worldOverlayDrawn(String mod) {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public void pressWorldKey(String mod, int key, boolean ctrl) {
            throw new AssertionError("no overlay call was expected");
        }

        @Override
        public boolean miningCrack(double x, double y, double z) {
            throw new AssertionError("no call was expected");
        }

        @Override
        public void modFileState(String path, int stateIndex) {
            throw new AssertionError("no call was expected");
        }

        @Override
        public boolean normalization(int operation) {
            throw new AssertionError("no call was expected");
        }

        @Override
        public double inventoryCount(String itemName) {
            return 0;
        }

        @Override
        public double reloadCount(String path, boolean loaderReloads) {
            throw new AssertionError("no call was expected");
        }

        @Override
        public boolean blockSelectionContains(
                double x, double y, double z, double pointX, double pointY, double pointZ) {
            throw new AssertionError("no call was expected");
        }
    }

    /** A client whose screen answers the test decides, and which records the calls it gets. */
    private static final class ScreenCalls implements GrugControlClient.Caller {
        final List<String> seen = new ArrayList<>();
        boolean open = true;

        /** The identity an open screen answers, so a screen replaced by another one can be told. */
        long identity = 7;

        boolean keyTaken = true;
        boolean scrollTaken = false;
        boolean clickTaken = false;

        /** Runs when the click reaches the game, before this client answers (#1393). */
        Runnable onPress = () -> {};

        double read = 176.0;
        double saved = 5.0;
        boolean savedFails;
        long light = 12;
        boolean overlaySupported = true;
        boolean overlayDrawn = true;
        boolean overlayFirstFrameCleared = true;
        boolean miningCrackAnswer = true;
        boolean blockEntityPresent = true;
        boolean overlayFails;
        boolean closed;
        boolean opened;

        @Override
        public boolean hasSound(String path) {
            throw new AssertionError("no sound call was expected");
        }

        @Override
        public void playUiSound(String path, double volume, double pitch) {
            throw new AssertionError("no sound call was expected");
        }

        @Override
        public boolean holdsBlocks(GrugBlockRegion.Expected expected) {
            return true;
        }

        @Override
        public boolean isWorldSettled() {
            throw new AssertionError("no settle ask was expected");
        }

        @Override
        public void forgetSettledFrames() {
            throw new AssertionError("no settle ask was expected");
        }

        @Override
        public long screenIdentity() {
            seen.add("screenOpen");
            return open ? identity : 0;
        }

        @Override
        public double screenRead(String read) {
            seen.add("read " + read);
            // Each measurement answers its own value, so a batch's order can be told from a
            // single read's, and the panel's width stays the 176 its tests assert.
            switch (read) {
                case GrugScreenCalls.GUI_LEFT:
                    return 71;
                case GrugScreenCalls.GUI_TOP:
                    return 40;
                case GrugScreenCalls.GUI_HEIGHT:
                    return 166;
                case GrugScreenCalls.SCREEN_WIDTH:
                    return 320;
                case GrugScreenCalls.SCREEN_HEIGHT:
                    return 240;
                case GrugScreenCalls.TERMINAL_ROWS:
                    return 3;
                default:
                    return this.read;
            }
        }

        @Override
        public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
            seen.add("key " + key + " " + ctrl + " " + shift + " " + release);
            return keyTaken;
        }

        @Override
        public boolean pressScreenKeyAltgr(int key) {
            seen.add("altgr " + key);
            return keyTaken;
        }

        @Override
        public boolean scrollScreen(double x, double y, double delta) {
            seen.add("scroll " + x + " " + y + " " + delta);
            return scrollTaken;
        }

        @Override
        public void closeScreen() {
            seen.add("close");
            closed = true;
            open = false;
        }

        @Override
        public double camera(int axis) {
            seen.add("camera " + axis);
            return 70.62;
        }

        @Override
        public boolean clickScreen(double x, double y, int button) {
            seen.add("click " + x + " " + y + " " + button);
            onPress.run();
            return clickTaken;
        }

        @Override
        public void openInventory() {
            seen.add("openInventory");
            opened = true;
            open = true;
        }

        @Override
        public double savedNumber(double x, double y, double z, String name) {
            if (savedFails) {
                throw new IllegalStateException("this client has no world");
            }
            seen.add("savedNumber " + x + " " + y + " " + z + " " + name);
            return saved;
        }

        @Override
        public boolean clientBlockEntityPresent(double x, double y, double z) {
            seen.add("clientBlockEntityPresent " + x + " " + y + " " + z);
            return blockEntityPresent;
        }

        @Override
        public long clientLightFingerprint(double x, double y, double z) {
            seen.add("clientLightFingerprint " + x + " " + y + " " + z);
            return light;
        }

        @Override
        public boolean overlaySupported() {
            seen.add("overlaySupported");
            if (overlayFails) {
                throw new IllegalStateException("this client has no overlay host");
            }
            return overlaySupported;
        }

        @Override
        public boolean overlayDrawn(String mod) {
            seen.add("overlayDrawn " + mod);
            if (overlayFails) {
                throw new IllegalStateException("this client has no overlay host");
            }
            return overlayDrawn;
        }

        @Override
        public boolean overlayFirstFrameCleared(String mod) {
            seen.add("overlayFirstFrameCleared " + mod);
            if (overlayFails) {
                throw new IllegalStateException("this client has no overlay host");
            }
            return overlayFirstFrameCleared;
        }

        @Override
        public boolean worldOverlaySupported() {
            seen.add("worldOverlaySupported");
            if (overlayFails) {
                throw new IllegalStateException("this client has no overlay host");
            }
            return overlaySupported;
        }

        @Override
        public boolean worldOverlayDrawn(String mod) {
            seen.add("worldOverlayDrawn " + mod);
            if (overlayFails) {
                throw new IllegalStateException("this client has no overlay host");
            }
            return overlayDrawn;
        }

        @Override
        public void pressWorldKey(String mod, int key, boolean ctrl) {
            seen.add("pressWorldKey " + mod + " " + key + " " + ctrl);
            if (overlayFails) {
                throw new IllegalStateException("this client has no overlay host");
            }
        }

        @Override
        public boolean miningCrack(double x, double y, double z) {
            seen.add("miningCrack " + x + " " + y + " " + z);
            return miningCrackAnswer;
        }

        @Override
        public void modFileState(String path, int stateIndex) {
            seen.add("modFileState " + path + " " + stateIndex);
        }

        /** What the client answers to a normalization question. */
        boolean normalizationAnswer = true;

        @Override
        public boolean normalization(int operation) {
            seen.add("normalization " + operation);
            return normalizationAnswer;
        }

        @Override
        public double inventoryCount(String itemName) {
            seen.add("inventoryCount " + itemName);
            return 3;
        }

        @Override
        public double reloadCount(String path, boolean loaderReloads) {
            seen.add((loaderReloads ? "reloadCount " : "hotReloadCount ") + path);
            return loaderReloads ? 7 : 5;
        }

        /** What this client answers for a block's selection box. */
        boolean blockSelectionAnswer = true;

        @Override
        public boolean blockSelectionContains(
                double x, double y, double z, double pointX, double pointY, double pointZ) {
            seen.add(
                    "blockSelection "
                            + x
                            + " "
                            + y
                            + " "
                            + z
                            + " "
                            + pointX
                            + " "
                            + pointY
                            + " "
                            + pointZ);
            return blockSelectionAnswer;
        }
    }

    private static GrugControlClient.Capturer solid(int rgb) {
        return (eye, x1, y1, x2, y2, done, failed) -> {
            BufferedImage image = new BufferedImage(x2 - x1, y2 - y1, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    image.setRGB(x, y, rgb);
                }
            }
            done.accept(image);
        };
    }

    private static String capture(Runnable body) {
        PrintStream original = System.out;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        System.setOut(new PrintStream(bytes));
        try {
            body.run();
        } finally {
            System.setOut(original);
        }
        return bytes.toString();
    }

    @Test
    void aSettleAskWaitsForTheClientToHoldTheBlocksTheTestPlaced() throws Exception {
        Settled settled = new Settled();
        Loopback loop = new Loopback() {};
        loop.server = new GrugControlServer(loop, 1000);
        loop.client = new GrugControlClient(loop, solid(0), settled, -1, -1);
        loop.client.beginRun();
        settled.settled = true;
        settled.holds = false;

        GrugBlockRegion placed = new GrugBlockRegion();
        placed.note(3, 64, 3);
        placed.note(2, 64, 3);
        String ask = placed.ask((x, y, z) -> 54, (cx, cz) -> true);

        // The first ask is a new revision and always unsettled; the next finds the blocks missing.
        assertFalse(loop.server.worldSettled(ask));
        assertFalse(loop.server.worldSettled(ask));
        assertArrayEquals(new int[] {2, 64, 3, 3, 64, 3}, settled.asked.boxes.get(0));

        // The packets arrive, but the client has not drawn its frames: holding the blocks is not
        // settled.
        settled.holds = true;
        settled.settled = false;
        assertFalse(loop.server.worldSettled(ask));
        // Both hold: settled.
        settled.settled = true;
        assertTrue(loop.server.worldSettled(ask));
        // An ask with no placements replaces the expectation.
        loop.server.worldSettled("");
    }

    @Test
    void aSettleAnswerTellsADrainingClientFromOneWhoseBlocksDiffer() throws Exception {
        Settled settled = new Settled();
        Loopback loop = new Loopback() {};
        loop.server = new GrugControlServer(loop, 1000);
        loop.client = new GrugControlClient(loop, solid(0), settled, -1, -1);
        loop.client.beginRun();
        GrugBlockRegion placed = new GrugBlockRegion();
        placed.note(3, 64, 3);
        String ask = placed.ask((x, y, z) -> 54, (cx, cz) -> true);

        // A revision the client has not seen is draining, and so is a client still owing frames,
        // whatever its blocks say: the frame it owes may be the one that applies them.
        settled.settled = false;
        settled.holds = false;
        assertEquals(GrugSettleState.DRAINING, loop.server.worldSettledState(ask));
        settled.settled = false;
        settled.holds = true;
        assertEquals(GrugSettleState.DRAINING, loop.server.worldSettledState(ask));

        // The frames are idle and the blocks still differ, so the answer is a mismatch and not a
        // drain: no later ask repairs a block the client lost or had overwritten (#1664).
        settled.settled = true;
        settled.holds = false;
        assertEquals(GrugSettleState.BLOCK_MISMATCH, loop.server.worldSettledState(ask));
        assertFalse(loop.server.worldSettled(ask), "a mismatch is not settled");

        // A mismatch is not remembered as settled, so the next ask is a fresh question.
        int asked = loop.toClient.size();
        assertEquals(GrugSettleState.BLOCK_MISMATCH, loop.server.worldSettledState(ask));
        assertEquals(asked + 1, loop.toClient.size());

        // Both hold: settled, and the answer is remembered for its revision.
        settled.holds = true;
        assertEquals(GrugSettleState.SETTLED, loop.server.worldSettledState(ask));
        asked = loop.toClient.size();
        assertEquals(GrugSettleState.SETTLED, loop.server.worldSettledState(ask));
        assertEquals(
                asked,
                loop.toClient.size(),
                "a settled answer holds while the world does not move");

        // An ask that names no blocks cannot mismatch: a client whose frames are idle is settled
        // however its last region compared.
        settled.holds = false;
        GrugWorldRevision.bump();
        assertEquals(GrugSettleState.DRAINING, loop.server.worldSettledState(""));
        assertEquals(GrugSettleState.SETTLED, loop.server.worldSettledState(""));
    }

    @Test
    void aCaptureRoundTripsAcrossTheFreezeAndSaysSo() throws Exception {
        Loopback loop = wire(1000, -1, solid(0x123456));
        loop.client.beginRun();
        assertTrue(loop.server.hasStarter());
        assertEquals(PLAYER, loop.server.starter());

        BufferedImage[] got = new BufferedImage[1];
        String printed =
                capture(
                        () -> {
                            try {
                                got[0] = loop.server.capture(EYE, 10, 20, 30, 50);
                            } catch (GrugControlServer.ControlException e) {
                                throw new AssertionError(e);
                            }
                        });

        assertEquals(20, got[0].getWidth());
        assertEquals(30, got[0].getHeight());
        assertEquals(0x123456, got[0].getRGB(3, 3) & 0xFFFFFF);
        assertTrue(loop.flushed);
        assertTrue(printed.contains("request 1: capture (10,20,30,50) from the eye"), printed);
        assertTrue(printed.contains("sent to alice"), printed);
        assertTrue(printed.contains("request 1 received, capturing"), printed);
        assertTrue(printed.contains("answered with a 20x30 capture in 1 packet(s)"), printed);
        assertTrue(printed.contains("the world was frozen for about"), printed);
        assertTrue(printed.contains("is running again"), printed);
    }

    @Test
    void aLargeCaptureTravelsInSeveralPacketsAndComesBackWhole() throws Exception {
        // Noise does not compress, so the PNG is larger than one chunk.
        Random random = new Random(1);
        GrugControlClient.Capturer noise =
                (eye, x1, y1, x2, y2, done, failed) -> {
                    BufferedImage image =
                            new BufferedImage(x2 - x1, y2 - y1, BufferedImage.TYPE_INT_RGB);
                    for (int y = 0; y < image.getHeight(); y++) {
                        for (int x = 0; x < image.getWidth(); x++) {
                            image.setRGB(x, y, random.nextInt(0x1000000));
                        }
                    }
                    done.accept(image);
                };
        Loopback loop = wire(1000, -1, noise);
        loop.client.beginRun();
        loop.toServer.clear();

        BufferedImage image = loop.server.capture(EYE, 0, 0, 100, 100);

        assertEquals(100, image.getWidth());
        assertTrue(loop.toServer.size() > 1, "chunks: " + loop.toServer.size());
        for (byte[] packet : loop.toServer) {
            assertTrue(packet.length < 32767);
        }
    }

    @Test
    void aClientThatNeverStartedARunRefusesAndNothingIsCaptured() {
        boolean[] captured = {false};
        Loopback loop =
                wire(
                        1000,
                        -1,
                        (eye, x1, y1, x2, y2, done, failed) -> {
                            captured[0] = true;
                        });
        // The server has a starter, as if a malicious client had sent the start for it, but this
        // client's own player did not start anything.
        loop.server.onMessage(PLAYER, GrugControlWire.runStart());

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.capture(EYE, 0, 0, 10, 10));

        assertTrue(e.getMessage().contains("refused"), e.getMessage());
        assertTrue(e.getMessage().contains("no run was started by this player"), e.getMessage());
        assertFalse(captured[0]);
        assertFalse(loop.client.runActive());
    }

    @Test
    void aRunThatEndedIsNoLongerObeyed() {
        Loopback loop = wire(1000, -1, solid(0));
        loop.client.beginRun();
        assertTrue(loop.client.runActive());
        loop.client.endRun();

        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.capture(EYE, 0, 0, 10, 10));
    }

    @Test
    void withoutAStarterThereIsNoScreenToCapture() {
        Loopback loop = wire(1000, -1, solid(0));

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.capture(EYE, 0, 0, 10, 10));

        assertTrue(e.getMessage().contains("No client has started a run"), e.getMessage());
        assertFalse(loop.server.hasStarter());
        assertNull(loop.server.starter());
    }

    @Test
    void aStarterWhoLeftIsReported() {
        Loopback loop = wire(1000, -1, solid(0));
        loop.client.beginRun();
        loop.connected = false;

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.capture(EYE, 0, 0, 10, 10));

        assertTrue(e.getMessage().contains("not connected any more"), e.getMessage());
    }

    @Test
    void anUnansweredRequestTimesOutWithAClearError() {
        Loopback loop = wire(50, 7, solid(0));
        loop.client.beginRun();

        String[] printed = new String[1];
        GrugControlServer.ControlException[] error = new GrugControlServer.ControlException[1];
        printed[0] =
                capture(
                        () ->
                                error[0] =
                                        assertThrows(
                                                GrugControlServer.ControlException.class,
                                                () -> loop.server.capture(EYE, 0, 0, 7, 10)));

        assertTrue(error[0].getMessage().contains("did not answer request 1 within 50 ms"));
        assertTrue(printed[0].contains("fault injection: request 1 is never answered"), printed[0]);
        assertTrue(printed[0].contains("is running again"), printed[0]);
    }

    @Test
    void aStaleAnswerLandingWhileTheNextRequestWaitsIsIgnoredAndTheNextIsAnsweredByItsOwn() {
        // The 9 wide request is answered only when the next request reaches the client, so the
        // stale 9x10 red answer is sent after the server gave up and while request 2 is pending.
        Loopback loop = wire(50, -1, 9, solid(0xFF0000));
        loop.client.beginRun();

        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.capture(EYE, 0, 0, 9, 10));
        int before = loop.toServer.size();
        BufferedImage next = captureOrFail(loop.server, 0, 0, 10, 10);

        assertEquals(10, next.getWidth());
        assertEquals(0xFF0000, next.getRGB(0, 0) & 0xFFFFFF);
        // The stale answer was sent (before the new one), and the server did not take it.
        GrugControlWire.Message first = GrugControlWire.decode(loop.toServer.get(before));
        assertEquals(1, first.id);
        assertEquals(2, GrugControlWire.decode(loop.toServer.get(before + 1)).id);
    }

    @Test
    void ifAStaleAnswerWereAcceptedTheNextRequestWouldGetTheWrongImage() {
        // The control for the test above: a server that took any answer while one request waits
        // would complete request 2 with request 1's 9x10 image, which the size check refuses.
        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> answeredWithAPngOf(9, 10).capture(EYE, 0, 0, 10, 10));
        assertTrue(e.getMessage().contains("9x10, but 10x10 was asked for"), e.getMessage());
    }

    @Test
    void aCaptureWithTheRightWidthButTheWrongHeightIsRefused() {
        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> answeredWithAPngOf(10, 9).capture(EYE, 0, 0, 10, 10));
        assertTrue(e.getMessage().contains("10x9, but 10x10 was asked for"), e.getMessage());
    }

    /** A server whose request 1 is answered with a PNG of the given size. */
    private static GrugControlServer answeredWithAPngOf(int w, int h) {
        try {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", png);
            return lyingServer(
                    GrugControlWire.answerChunks(1, png.toByteArray()).toArray(new byte[0][]));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private static BufferedImage captureOrFail(
            GrugControlServer server, int x1, int y1, int x2, int y2) {
        try {
            return server.capture(EYE, x1, y1, x2, y2);
        } catch (GrugControlServer.ControlException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void aCaptureTheClientCannotTakeIsAnErrorWithItsReason() {
        Loopback loop =
                wire(
                        1000,
                        -1,
                        (eye, x1, y1, x2, y2, done, failed) ->
                                failed.accept("the window is 800x600"));
        loop.client.beginRun();

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.capture(EYE, 0, 0, 10, 10));

        assertTrue(e.getMessage().contains("the window is 800x600"), e.getMessage());
    }

    @Test
    void messagesFromSomeoneElseOrForAFinishedRequestAreSilentlyIgnored() {
        Loopback loop = wire(1000, -1, solid(0));
        loop.client.beginRun();

        String printed =
                capture(
                        () -> {
                            loop.server.onMessage("mallory", GrugControlWire.answerError(1, "x"));
                            loop.server.onMessage("mallory", new byte[] {99});
                            loop.server.onMessage(PLAYER, GrugControlWire.answerError(99, "x"));
                        });

        assertEquals("", printed);
        // A START is the one exception to the silence: the client says it sent its start whether or
        // not the server accepted it, so the run script reads this line to know a second real START
        // arrived and was refused (#1027). It never moves the run to that sender.
        String ignored =
                capture(() -> loop.server.onMessage("mallory", GrugControlWire.runStart()));
        assertEquals("[GRUG CONTROL] mallory sent a start, which was ignored\n", ignored);
        assertEquals(PLAYER, loop.server.starter());
        // Its client began a run before asking, so it is told to end it (#3226).
        assertEquals(List.of("mallory " + GrugControlWire.RUN_END), loop.others);
        // The starter's own repeated start must not end the run it owns.
        capture(() -> loop.server.onMessage(PLAYER, GrugControlWire.runStart()));
        assertEquals(1, loop.others.size());
        assertTrue(loop.client.runActive(), "the starter's run is still on");
    }

    @Test
    void aStartIsAcceptedOnlyFromAnAuthorisedSenderAndOnlyOnce() {
        Loopback loop = wire(1000, -1, solid(0));
        loop.mayStart = false;
        loop.server.onMessage("mallory", GrugControlWire.runStart());
        assertFalse(loop.server.hasStarter());

        loop.mayStart = true;
        loop.server.onMessage("alice", GrugControlWire.runStart());
        loop.server.onMessage("bob", GrugControlWire.runStart());
        assertEquals("alice", loop.server.starter());
    }

    @Test
    void twoSimultaneousStartsLeaveExactlyOneStarter() throws Exception {
        for (int round = 0; round < 50; round++) {
            Loopback loop = wire(1000, -1, solid(0));
            Thread[] threads = new Thread[8];
            for (int i = 0; i < threads.length; i++) {
                String name = "p" + i;
                threads[i] =
                        new Thread(() -> loop.server.onMessage(name, GrugControlWire.runStart()));
            }
            for (Thread t : threads) t.start();
            for (Thread t : threads) t.join();
            Object winner = loop.server.starter();
            assertNotNull(winner);
            loop.server.onMessage("late", GrugControlWire.runStart());
            assertEquals(winner, loop.server.starter());
        }
    }

    @Test
    void anUnattributableSenderFailsTheWaitingCall() {
        GrugControlServer.ControlException e =
                failFrom((server) -> server.onMessage(null, GrugControlWire.answerError(1, "x")));
        assertTrue(e.getMessage().contains("could not identify"), e.getMessage());
        // A malformed message cannot be told apart from an answer, so it fails what waits, as it
        // always did. A decodable message that is not an answer waits for nothing and is dropped.
        e = failFrom((server) -> server.onMessage(null, new byte[] {99}));
        assertTrue(e.getMessage().contains("malformed control message"), e.getMessage());
    }

    @Test
    void aMalformedMessageFromTheStarterFailsTheCallButOneFromSomeoneElseDoesNot() {
        GrugControlServer.ControlException e =
                failFrom((server) -> server.onMessage(PLAYER, new byte[] {99}));
        assertTrue(e.getMessage().contains("malformed control message"), e.getMessage());
        e =
                failFrom(
                        (server) ->
                                server.onMessage(
                                        PLAYER,
                                        GrugControlWire.captureRequest(
                                                1, 0, 0, 1, 1, 0.5, 65.62, 0.5)));
        assertTrue(e.getMessage().contains("control message of type 2"), e.getMessage());
    }

    @Test
    void aRunWhoseStarterLeftHasNoPlayerUntilItEnds() {
        Loopback loop = silentLoop();
        assertEquals("starter", loop.server.runPlayer(owner -> "starter", () -> "first"));
        loop.server.onDisconnect(PLAYER);
        assertNull(loop.server.runPlayer(owner -> "starter", () -> "first"));
        loop.server.endRun();
        assertEquals("first", loop.server.runPlayer(owner -> "starter", () -> "first"));
    }

    @Test
    void theRunEndingOrTheStarterLeavingFailsTheCallAndClearsTheStarter() {
        Loopback ended = silentLoop();
        GrugControlServer.ControlException e = waitingCallFails(ended, () -> ended.server.endRun());
        assertTrue(e.getMessage().contains("run ended"), e.getMessage());
        assertFalse(ended.server.hasStarter());
        assertEquals(
                GrugControlWire.RUN_END,
                GrugControlWire.decode(ended.toClient.get(ended.toClient.size() - 1)).type);

        Loopback left = silentLoop();
        e = waitingCallFails(left, () -> left.server.onDisconnect(PLAYER));
        assertTrue(e.getMessage().contains("disconnected"), e.getMessage());
        assertFalse(left.server.hasStarter());

        Loopback other = silentLoop();
        other.server.onDisconnect("mallory");
        other.server.onDisconnect(null);
        assertTrue(other.server.hasStarter());

        Loopback idle = wire(1000, -1, solid(0));
        idle.server.endRun();
        assertTrue(idle.toClient.isEmpty());
    }

    @Test
    void theClientStopsObeyingWhenTheServerEndsTheRunOrItDisconnects() {
        Loopback loop = wire(1000, -1, solid(0));
        loop.client.beginRun();
        loop.server.endRun();
        assertFalse(loop.client.runActive());
        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.capture(EYE, 0, 0, 10, 10));
    }

    private static Loopback silentLoop() {
        Loopback loop = wire(60_000, -1, (eye, x1, y1, x2, y2, done, failed) -> {});
        loop.client.beginRun();
        return loop;
    }

    private static GrugControlServer.ControlException waitingCallFails(
            Loopback loop, Runnable interruption) {
        GrugControlServer.ControlException[] error = new GrugControlServer.ControlException[1];
        Thread caller =
                new Thread(
                        () ->
                                error[0] =
                                        assertThrows(
                                                GrugControlServer.ControlException.class,
                                                () -> loop.server.capture(EYE, 0, 0, 10, 10)));
        caller.start();
        try {
            long deadline = System.nanoTime() + 5_000_000_000L;
            while (loop.toClient.isEmpty() && System.nanoTime() < deadline) {
                Thread.sleep(2);
            }
            Thread.sleep(20);
            interruption.run();
            caller.join(5000);
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
        assertFalse(caller.isAlive());
        return error[0];
    }

    private static GrugControlServer.ControlException failFrom(
            java.util.function.Consumer<GrugControlServer> hostile) {
        Loopback loop = silentLoop();
        return waitingCallFails(loop, () -> hostile.accept(loop.server));
    }

    /** A server whose client, instead of capturing, sends these messages as the answer. */
    private static GrugControlServer lyingServer(byte[]... answers) {
        Loopback sender =
                new Loopback() {
                    @Override
                    public boolean sendToStarter(Object starter, byte[] message) {
                        for (byte[] answer : answers) {
                            server.onMessage(PLAYER, answer);
                        }
                        return true;
                    }
                };
        GrugControlServer server = new GrugControlServer(sender, 1000);
        sender.server = server;
        server.onMessage(PLAYER, GrugControlWire.runStart());
        return server;
    }

    @Test
    void inconsistentChunksAreErrorsNotHangs() {
        byte[] one = {1};
        byte[][][] scenarios = {
            {chunk(1, 0, 2, one), chunk(1, 0, 2, one)},
            {chunk(1, 0, 2, one), chunk(1, 1, 3, one)},
        };
        for (byte[][] answers : scenarios) {
            GrugControlServer server = lyingServer(answers);
            GrugControlServer.ControlException e =
                    assertThrows(
                            GrugControlServer.ControlException.class,
                            () -> server.capture(EYE, 0, 0, 1, 1));
            assertTrue(e.getMessage().contains("inconsistent chunk"), e.getMessage());
        }
    }

    @Test
    void aChunkOutsideItsCountIsMalformedAndFailsTheCall() {
        byte[] one = {1};
        for (byte[] bad :
                new byte[][] {
                    chunk(1, 5, 2, one),
                    chunk(1, -1, 2, one),
                    chunk(1, 0, 0, one),
                    chunk(1, 0, -3, one),
                    chunk(1, 0, GrugControlWire.MAX_CHUNKS + 1, one),
                }) {
            GrugControlServer server = lyingServer(bad);
            GrugControlServer.ControlException e =
                    assertThrows(
                            GrugControlServer.ControlException.class,
                            () -> server.capture(EYE, 0, 0, 1, 1));
            assertTrue(e.getMessage().contains("malformed control message"), e.getMessage());
        }
    }

    @Test
    void anAnswerWhoseChunksAddUpToMoreThanTheCapIsRefusedBeforeItIsJoined() {
        byte[] full = new byte[GrugControlWire.MAX_CHUNK];
        int total = GrugControlWire.MAX_CHUNKS;
        byte[][] answers = new byte[total][];
        for (int i = 0; i < total; i++) {
            answers[i] = chunk(1, i, total, full);
        }
        // MAX_CHUNKS full chunks is just over MAX_PNG_BYTES.
        assertTrue((long) total * full.length > GrugControlWire.MAX_PNG_BYTES);
        GrugControlServer server = lyingServer(answers);
        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.capture(EYE, 0, 0, 1, 1));
        assertTrue(e.getMessage().contains("bytes of PNG"), e.getMessage());
    }

    @Test
    void aCaptureOfAnotherSizeThanAskedForIsRefusedBeforeItIsDecoded() throws Exception {
        // A PNG header can claim any size: this one claims 60000x60000 and holds no pixels.
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", png);
        byte[] bytes = png.toByteArray();
        java.nio.ByteBuffer.wrap(bytes).putInt(16, 60000).putInt(20, 60000);
        GrugControlServer server =
                lyingServer(GrugControlWire.answerChunks(1, bytes).toArray(new byte[0][]));
        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.capture(EYE, 0, 0, 8, 8));
        assertTrue(e.getMessage().contains("60000x60000, but 8x8 was asked for"), e.getMessage());
    }

    @Test
    void aTruncatedPngIsAnErrorAndSoIsOneThatIsNotAnImage() throws Exception {
        for (byte[] bad : new byte[][] {new byte[] {1, 2, 3}, truncatedPng()}) {
            GrugControlServer server =
                    lyingServer(GrugControlWire.answerChunks(1, bad).toArray(new byte[0][]));

            GrugControlServer.ControlException e =
                    assertThrows(
                            GrugControlServer.ControlException.class,
                            () -> server.capture(EYE, 0, 0, 40, 40));

            assertTrue(e.getMessage().contains("is not a PNG"), e.getMessage());
        }
    }

    @Test
    void anInterruptedWaitIsAnError() {
        Loopback loop = wire(60_000, -1, (eye, x1, y1, x2, y2, done, failed) -> {});
        loop.client.beginRun();
        Thread.currentThread().interrupt();
        try {
            GrugControlServer.ControlException e =
                    assertThrows(
                            GrugControlServer.ControlException.class,
                            () -> loop.server.capture(EYE, 0, 0, 1, 1));
            assertTrue(e.getMessage().contains("interrupted"), e.getMessage());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void theClientAnswersNothingItCannotUse() {
        Loopback loop = wire(1000, -1, solid(0));

        String printed =
                capture(
                        () -> {
                            loop.client.onMessage(new byte[] {});
                            loop.client.onMessage(GrugControlWire.runStart());
                        });

        assertTrue(
                printed.startsWith("[GRUG CONTROL] wire: request 0 could not be decoded"), printed);
        assertEquals(1, printed.trim().split("\n").length, printed);
        assertTrue(loop.toServer.isEmpty());
    }

    @Test
    void anAnswerOverTheCapIsAnErrorTheServerReports() {
        Loopback loop =
                wire(
                        1000,
                        -1,
                        (eye, x1, y1, x2, y2, done, failed) -> {
                            // Noise does not compress, so this PNG is far over the cap.
                            int side = 2400;
                            BufferedImage big =
                                    new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
                            Random random = new Random(1);
                            for (int y = 0; y < side; y++) {
                                for (int x = 0; x < side; x++) {
                                    big.setRGB(x, y, random.nextInt());
                                }
                            }
                            done.accept(big);
                        });
        loop.client.beginRun();
        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.capture(EYE, 0, 0, 2400, 2400));
        assertTrue(e.getMessage().contains("a control answer may hold"), e.getMessage());
    }

    @Test
    void theWireRoundTripsEveryMessage() {
        GrugControlWire.Message request =
                GrugControlWire.decode(
                        GrugControlWire.captureRequest(7, 1, 2, 3, 4, 0.5, 65.62, -0.5));
        assertEquals(GrugControlWire.CAPTURE_REQUEST, request.type);
        assertEquals(7, request.id);
        assertEquals(4, request.y2);
        // The eye travels in the three numbers, which is what the client compares its camera with.
        assertEquals(0.5, request.volume, 0.0);
        assertEquals(65.62, request.pitch, 1e-9);
        assertEquals(-0.5, request.third, 0.0);

        GrugControlWire.Message error =
                GrugControlWire.decode(GrugControlWire.answerError(8, "no é"));
        assertEquals("no é", error.text);

        List<byte[]> none = GrugControlWire.answerChunks(9, new byte[0]);
        assertEquals(1, none.size());
        GrugControlWire.Message empty = GrugControlWire.decode(none.get(0));
        assertEquals(1, empty.total);
        assertArrayEquals(new byte[0], empty.data);

        assertEquals(
                GrugControlWire.RUN_START, GrugControlWire.decode(GrugControlWire.runStart()).type);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(new byte[] {42}));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(new byte[] {GrugControlWire.CAPTURE_REQUEST, 1}));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        GrugControlWire.decode(
                                java.nio.ByteBuffer.allocate(13)
                                        .put(GrugControlWire.ANSWER_ERROR)
                                        .putLong(1)
                                        .putInt(-5)
                                        .array()));
        assertNotNull(request);
    }

    @Test
    void theWireRefusesEveryLengthThatLiesBeforeAllocatingFromIt() {
        java.nio.ByteBuffer hugeText =
                java.nio.ByteBuffer.allocate(13)
                        .put(GrugControlWire.ANSWER_ERROR)
                        .putLong(1)
                        .putInt(Integer.MAX_VALUE);
        assertThrows(
                IllegalArgumentException.class, () -> GrugControlWire.decode(hugeText.array()));
        byte[] overText =
                java.nio.ByteBuffer.allocate(13 + GrugControlWire.MAX_TEXT + 1)
                        .put(GrugControlWire.ANSWER_ERROR)
                        .putLong(1)
                        .putInt(GrugControlWire.MAX_TEXT + 1)
                        .array();
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(overText));
        // A length that fits the cap but not the bytes that came.
        byte[] shortText =
                java.nio.ByteBuffer.allocate(13 + 2)
                        .put(GrugControlWire.ANSWER_ERROR)
                        .putLong(1)
                        .putInt(10)
                        .array();
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(shortText));
        byte[] overChunk = chunk(1, 0, 1, new byte[GrugControlWire.MAX_CHUNK + 1]);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(overChunk));
        byte[] shortChunk = chunk(1, 0, 1, new byte[5]);
        byte[] cut = java.util.Arrays.copyOf(shortChunk, shortChunk.length - 1);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(cut));
        byte[] negative = chunk(1, 0, 1, new byte[5]);
        java.nio.ByteBuffer.wrap(negative).putInt(1 + 8 + 8, -1);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(negative));
        byte[] trailing = java.util.Arrays.copyOf(GrugControlWire.runStart(), 3);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(trailing));
        assertEquals(
                GrugControlWire.RUN_END, GrugControlWire.decode(GrugControlWire.runEnd()).type);
        // The largest chunk the writer produces is accepted.
        assertEquals(
                GrugControlWire.MAX_CHUNK,
                GrugControlWire.decode(chunk(1, 0, 1, new byte[GrugControlWire.MAX_CHUNK]))
                        .data
                        .length);
    }

    @Test
    void theWireRefusesAnInventoryChangeThatIsNotOne() {
        // A position the game cannot hold names no block: the server must not hand one to the game.
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(dropAt(Double.NaN, 64, 10)));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(dropAt(11, Double.NaN, 10)));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(dropAt(11, 64, Double.POSITIVE_INFINITY)));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(Double.NaN, 64, 10, 0, 1, "stone")));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(11, Double.NaN, 10, 0, 1, "stone")));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(11, 64, Double.NaN, 0, 1, "stone")));

        // A write with no name cannot name an item, so there is nothing to write.
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(11, 64, 10, 0, 1, "")));

        // A slot outside the message's range, or one that is not a whole number, is not a slot.
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(11, 64, 10, Double.NaN, 1, "stone")));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(11, 64, 10, 2.5, 1, "stone")));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(11, 64, 10, -1, 1, "stone")));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        GrugControlWire.decode(
                                slotWrite(11, 64, 10, GrugControlWire.MAX_SLOT + 1, 1, "stone")));

        // The same for a count: a fraction, a negative and one past the message's cap are refused.
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(11, 64, 10, 0, Double.NaN, "stone")));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(11, 64, 10, 0, 2.5, "stone")));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(slotWrite(11, 64, 10, 0, -1, "stone")));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        GrugControlWire.decode(
                                slotWrite(
                                        11,
                                        64,
                                        10,
                                        0,
                                        GrugControlWire.MAX_ITEM_COUNT + 1,
                                        "stone")));

        // The edges are messages: zero clears the slot, and the caps themselves are accepted.
        GrugControlWire.Message clear =
                GrugControlWire.decode(slotWrite(11, 64, 10, 0, 0, "stone"));
        assertEquals(0.0, clear.fifth, 0.0);
        GrugControlWire.Message largest =
                GrugControlWire.decode(
                        slotWrite(
                                11,
                                64,
                                10,
                                GrugControlWire.MAX_SLOT,
                                GrugControlWire.MAX_ITEM_COUNT,
                                "stone"));
        assertEquals(GrugControlWire.MAX_SLOT, largest.fourth, 0.0);
        assertEquals(GrugControlWire.MAX_ITEM_COUNT, largest.fifth, 0.0);
    }

    /** A drop request's bytes, so a test can name a position the writer would never produce. */
    private static byte[] dropAt(double x, double y, double z) {
        return java.nio.ByteBuffer.allocate(1 + 24)
                .put(GrugControlWire.DROP_INVENTORY_REQUEST)
                .putDouble(x)
                .putDouble(y)
                .putDouble(z)
                .array();
    }

    /**
     * A slot write's bytes, so a test can name a slot or a count the writer would never produce.
     */
    private static byte[] slotWrite(
            double x, double y, double z, double slot, double count, String item) {
        byte[] name = item.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return java.nio.ByteBuffer.allocate(1 + 4 + name.length + 40)
                .put(GrugControlWire.SET_ITEM_IN_SLOT_REQUEST)
                .putInt(name.length)
                .put(name)
                .putDouble(x)
                .putDouble(y)
                .putDouble(z)
                .putDouble(slot)
                .putDouble(count)
                .array();
    }

    private static byte[] chunk(long id, int index, int total, byte[] data) {
        return java.nio.ByteBuffer.allocate(1 + 8 + 12 + data.length)
                .put(GrugControlWire.ANSWER_CHUNK)
                .putLong(id)
                .putInt(index)
                .putInt(total)
                .putInt(data.length)
                .put(data)
                .array();
    }

    private static byte[] truncatedPng() throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB), "png", png);
        byte[] all = png.toByteArray();
        byte[] cut = new byte[all.length / 2];
        System.arraycopy(all, 0, cut, 0, cut.length);
        return cut;
    }

    @Test
    void theMeanColourOfAnImageIsLoggedAsHex() {
        java.awt.image.BufferedImage image =
                new java.awt.image.BufferedImage(2, 1, java.awt.image.BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0x102030);
        image.setRGB(1, 0, 0x304050);
        org.junit.jupiter.api.Assertions.assertEquals(
                "#203040", GrugControlServer.meanColour(image));
    }

    @Test
    void aForwardedSoundCallReturnsTheClientsAnswerAndAnAck() throws Exception {
        Sounds sounds = new Sounds();
        Loopback loop = wireCalls(1000, sounds);
        loop.client.beginRun();

        String printed =
                capture(
                        () -> {
                            try {
                                assertTrue(loop.server.hasSound("random.click"));
                                assertFalse(loop.server.hasSound("no_such"));
                                loop.server.playUiSound("random.click", 0.5, 2);
                            } catch (GrugControlServer.ControlException e) {
                                throw new AssertionError(e);
                            }
                        });

        assertEquals(List.of("random.click 0.5 2.0"), sounds.played);
        assertFalse(loop.flushed);
        assertTrue(printed.contains("the world is frozen until the client answers"), printed);
        assertTrue(printed.contains("and the world is running again"), printed);
    }

    @Test
    void aCallWithoutAStarterOrFromAClientThatDidNotStartIsAClearError() {
        Loopback loop = wireCalls(1000, new Sounds());
        GrugControlServer.ControlException none =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.hasSound("random.click"));
        assertTrue(none.getMessage().contains("No client has started a run"), none.getMessage());

        loop.server.onMessage(PLAYER, GrugControlWire.runStart());
        GrugControlServer.ControlException refused =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.playUiSound("random.click", 1, 1));
        assertTrue(refused.getMessage().contains("refused"), refused.getMessage());
        assertTrue(refused.getMessage().contains("no run was started"), refused.getMessage());

        loop.connected = false;
        GrugControlServer.ControlException gone =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.hasSound("random.click"));
        assertTrue(gone.getMessage().contains("not connected"), gone.getMessage());
    }

    @Test
    void aCallTheWireCannotCarryNeverLeavesTheServer() {
        Loopback loop = wireCalls(1000, new Sounds());
        loop.client.beginRun();
        String longName = "a".repeat(GrugControlWire.MAX_NAME + 1);
        assertThrows(
                GrugControlServer.ControlException.class, () -> loop.server.hasSound(longName));
        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.playUiSound("x", Double.NaN, 1));
        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.playUiSound("x", 1, Double.NaN));
        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.playUiSound("x", Double.POSITIVE_INFINITY, 1));
        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.playUiSound("x", 1.5, 1));
        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.playUiSound("x", 1, 0.25));
        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.playUiSound("x", 1, Double.NEGATIVE_INFINITY));
        assertThrows(
                GrugControlServer.ControlException.class, () -> loop.server.hasSound("Not A Name"));
        assertTrue(loop.toClient.isEmpty());
        assertTrue(GrugControlServer.failed());
    }

    @Test
    void anUnansweredCallTimesOutAndTheWrongKindOfAnswerIsRefused() {
        List<byte[]> sent = java.util.Collections.synchronizedList(new ArrayList<>());
        GrugControlServer.Link link =
                new GrugControlServer.Link() {
                    @Override
                    public boolean sendToStarter(Object starter, byte[] message) {
                        sent.add(message);
                        return true;
                    }

                    @Override
                    public void flushWorld() {}

                    @Override
                    public void applyClientWork() {}

                    @Override
                    public boolean mayStartRun(Object sender) {
                        return true;
                    }
                };
        GrugControlServer server = new GrugControlServer(link, 40);
        server.onMessage(PLAYER, GrugControlWire.runStart());

        GrugControlServer.ControlException timeout =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.hasSound("random.click"));
        assertTrue(timeout.getMessage().contains("did not answer"), timeout.getMessage());

        // A chunk answering a call, and a value answering a capture, are each the wrong kind.
        GrugControlServer chunky = new GrugControlServer(link, 5000);
        chunky.onMessage(PLAYER, GrugControlWire.runStart());
        int sentBefore = sent.size();
        Thread answerer =
                new Thread(
                        () -> {
                            awaitSent(sent, sentBefore + 1);
                            long id = GrugControlWire.decode(sent.get(sent.size() - 1)).id;
                            chunky.onMessage(
                                    PLAYER, GrugControlWire.answerChunks(id, new byte[1]).get(0));
                        });
        answerer.start();
        GrugControlServer.ControlException wrong =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> chunky.hasSound("random.click"));
        assertTrue(wrong.getMessage().contains("wrong kind of answer"), wrong.getMessage());

        GrugControlServer valued = new GrugControlServer(link, 5000);
        valued.onMessage(PLAYER, GrugControlWire.runStart());
        int before = sent.size();
        Thread valuer =
                new Thread(
                        () -> {
                            awaitSent(sent, before + 1);
                            long id = GrugControlWire.decode(sent.get(sent.size() - 1)).id;
                            valued.onMessage(PLAYER, GrugControlWire.answerValue(id, (byte) 1));
                        });
        valuer.start();
        GrugControlServer.ControlException wrongToo =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> valued.capture(EYE, 0, 0, 4, 4));
        assertTrue(wrongToo.getMessage().contains("wrong kind of answer"), wrongToo.getMessage());

        // A number answering a value call, and a value answering a number call, are each the wrong
        // kind too.
        GrugControlServer numbered = new GrugControlServer(link, 5000);
        numbered.onMessage(PLAYER, GrugControlWire.runStart());
        int numberedBefore = sent.size();
        Thread numberer =
                new Thread(
                        () -> {
                            awaitSent(sent, numberedBefore + 1);
                            long id = GrugControlWire.decode(sent.get(sent.size() - 1)).id;
                            numbered.onMessage(PLAYER, GrugControlWire.answerNumber(id, 176.0));
                        });
        numberer.start();
        GrugControlServer.ControlException wrongValue =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> numbered.hasSound("random.click"));
        assertTrue(
                wrongValue.getMessage().contains("wrong kind of answer"), wrongValue.getMessage());

        GrugControlServer measured = new GrugControlServer(link, 5000);
        measured.onMessage(PLAYER, GrugControlWire.runStart());
        int measuredBefore = sent.size();
        Thread measuredValuer =
                new Thread(
                        () -> {
                            awaitSent(sent, measuredBefore + 1);
                            long id = GrugControlWire.decode(sent.get(sent.size() - 1)).id;
                            measured.onMessage(PLAYER, GrugControlWire.answerValue(id, (byte) 1));
                        });
        measuredValuer.start();
        GrugControlServer.ControlException wrongNumber =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> measured.screenRead(GrugScreenCalls.SCREEN_WIDTH));
        assertTrue(
                wrongNumber.getMessage().contains("wrong kind of answer"),
                wrongNumber.getMessage());

        // One number answering the geometry batch, and a batch answering a one-number call, are
        // each the wrong kind too.
        GrugControlServer batched = new GrugControlServer(link, 5000);
        batched.onMessage(PLAYER, GrugControlWire.runStart());
        int batchedBefore = sent.size();
        Thread batcher =
                new Thread(
                        () -> {
                            awaitSent(sent, batchedBefore + 1);
                            long id = GrugControlWire.decode(sent.get(sent.size() - 1)).id;
                            batched.onMessage(PLAYER, GrugControlWire.answerNumber(id, 176.0));
                        });
        batcher.start();
        GrugControlServer.ControlException wrongGeometry =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> batched.screenRead(GrugScreenCalls.GUI_WIDTH));
        assertTrue(
                wrongGeometry.getMessage().contains("wrong kind of answer"),
                wrongGeometry.getMessage());

        GrugControlServer answeredWithGeometry = new GrugControlServer(link, 5000);
        answeredWithGeometry.onMessage(PLAYER, GrugControlWire.runStart());
        int geometryBefore = sent.size();
        Thread geometryAnswerer =
                new Thread(
                        () -> {
                            awaitSent(sent, geometryBefore + 1);
                            long id = GrugControlWire.decode(sent.get(sent.size() - 1)).id;
                            answeredWithGeometry.onMessage(
                                    PLAYER,
                                    GrugControlWire.answerNumbers(
                                            id, new double[] {71, 40, 176, 166, 320, 240, 3}));
                        });
        geometryAnswerer.start();
        GrugControlServer.ControlException wrongValueAgain =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> answeredWithGeometry.hasSound("random.click"));
        assertTrue(
                wrongValueAgain.getMessage().contains("wrong kind of answer"),
                wrongValueAgain.getMessage());

        // A one-number call answered with a value is the wrong kind, as a screen read used to
        // prove before it became a batch.
        GrugControlServer oneNumber = new GrugControlServer(link, 5000);
        oneNumber.onMessage(PLAYER, GrugControlWire.runStart());
        int oneBefore = sent.size();
        Thread oneValuer =
                new Thread(
                        () -> {
                            awaitSent(sent, oneBefore + 1);
                            long id = GrugControlWire.decode(sent.get(sent.size() - 1)).id;
                            oneNumber.onMessage(PLAYER, GrugControlWire.answerValue(id, (byte) 1));
                        });
        oneValuer.start();
        GrugControlServer.ControlException wrongSingleNumber =
                assertThrows(GrugControlServer.ControlException.class, () -> oneNumber.camera(0));
        assertTrue(
                wrongSingleNumber.getMessage().contains("wrong kind of answer"),
                wrongSingleNumber.getMessage());
    }

    private static void awaitSent(List<byte[]> sent, int count) {
        long until = System.nanoTime() + 5_000_000_000L;
        while (System.nanoTime() < until) {
            if (sent.size() >= count) {
                return;
            }
            Thread.yield();
        }
        throw new AssertionError("nothing was sent");
    }

    @Test
    void theWireRoundTripsACallAndItsValueAndRefusesWhatLies() {
        GrugControlWire.Message call =
                GrugControlWire.decode(
                        GrugControlWire.callRequest(
                                5,
                                GrugControlWire.CALL_PLAY_UI_SOUND,
                                "random.click",
                                0.25,
                                1.5,
                                0));
        assertEquals(GrugControlWire.CALL_REQUEST, call.type);
        assertEquals(5, call.id);
        assertEquals(GrugControlWire.CALL_PLAY_UI_SOUND, call.call);
        assertEquals("random.click", call.text);
        assertEquals(0.25, call.volume);
        assertEquals(1.5, call.pitch);

        GrugControlWire.Message value =
                GrugControlWire.decode(GrugControlWire.answerValue(6, (byte) 1));
        assertEquals(GrugControlWire.ANSWER_VALUE, value.type);
        assertEquals(1, value.value);

        // A measurement comes back as its own kind of answer, a whole double in eight bytes.
        GrugControlWire.Message number =
                GrugControlWire.decode(GrugControlWire.answerNumber(7, 123.5));
        assertEquals(GrugControlWire.ANSWER_NUMBER, number.type);
        assertEquals(7, number.id);
        assertEquals(123.5, number.number);

        // A whole screen comes back in one message, its seven measurements in the order the calls
        // name them, so a server can answer a dozen reads from one round trip (#1277).
        GrugControlWire.Message geometry =
                GrugControlWire.decode(
                        GrugControlWire.answerNumbers(
                                9, new double[] {71, 40, 176, 166, 320, 240, 3}));
        assertEquals(GrugControlWire.ANSWER_NUMBERS, geometry.type);
        assertEquals(9, geometry.id);
        assertArrayEquals(new double[] {71, 40, 176, 166, 320, 240, 3}, geometry.numbers);
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.answerNumbers(9, new double[] {1, 2, 3, 4, 5, 6}));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        GrugControlWire.decode(
                                GrugControlWire.answerNumbers(
                                        9, new double[] {1, 2, 3, 4, 5, 6, Double.NaN})));

        // A screen call carries its arguments in the call's number slots: a press puts its key,
        // control, release and shift in the first four, in that order (#1748).
        GrugControlWire.Message press =
                GrugControlWire.decode(
                        GrugControlWire.callRequest(
                                8, GrugControlWire.CALL_PRESS_SCREEN_KEY, "", 75, 1, 0, 1, 0, 0));
        assertEquals(75, press.volume);
        assertEquals(1, press.pitch);
        assertEquals(0, press.third);

        // A block selection names the block in the first three slots and the block-local point in
        // the last three, and a call with only three numbers carries zeros there (#1441).
        GrugControlWire.Message selection =
                GrugControlWire.decode(
                        GrugControlWire.callRequest(
                                8,
                                GrugControlWire.CALL_BLOCK_SELECTION,
                                "",
                                4,
                                5,
                                6,
                                0.25,
                                0.5,
                                0.75));
        assertEquals(4, selection.volume);
        assertEquals(5, selection.pitch);
        assertEquals(6, selection.third);
        assertEquals(0.25, selection.fourth);
        assertEquals(0.5, selection.fifth);
        assertEquals(0.75, selection.sixth);
        assertEquals(1, press.fourth);
        assertEquals(0, press.fifth);
        assertEquals(0, press.sixth);
        // Each of the point's three numbers is checked, not only the first.
        for (double[] point :
                new double[][] {
                    {Double.NaN, 0.5, 0.75}, {0.25, Double.NaN, 0.75}, {0.25, 0.5, Double.NaN}
                }) {
            assertThrows(
                    IllegalArgumentException.class,
                    () ->
                            GrugControlWire.decode(
                                    GrugControlWire.callRequest(
                                            8,
                                            GrugControlWire.CALL_BLOCK_SELECTION,
                                            "",
                                            4,
                                            5,
                                            6,
                                            point[0],
                                            point[1],
                                            point[2])));
        }

        assertTrue(GrugControlWire.isAnswer(GrugControlWire.ANSWER_ERROR));
        assertTrue(GrugControlWire.isAnswer(GrugControlWire.ANSWER_CHUNK));
        assertTrue(GrugControlWire.isAnswer(GrugControlWire.ANSWER_VALUE));
        assertTrue(GrugControlWire.isAnswer(GrugControlWire.ANSWER_NUMBER));
        assertTrue(GrugControlWire.isAnswer(GrugControlWire.ANSWER_NUMBERS));
        assertFalse(GrugControlWire.isAnswer(GrugControlWire.CALL_REQUEST));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_HAS_SOUND));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_SCREEN_OPEN));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_SCREEN_READ));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_PRESS_SCREEN_KEY));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_SCROLL_SCREEN));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_CLOSE_SCREEN));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_CLICK_SCREEN));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_OPEN_INVENTORY));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_SAVED_NUMBER));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_CLIENT_LIGHT));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_CLIENT_BLOCK_ENTITY));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_SAVED_DATA_APPLIED));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_OVERLAY_SUPPORTED));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_OVERLAY_DRAWN));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_SCREEN_GEOMETRY));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_OVERLAY_FIRST_FRAME));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_BLOCK_SELECTION));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_WORLD_OVERLAY));
        assertFalse(GrugControlWire.isCall((byte) 0));
        // Above the last call the wire carries, so a code added there is not silently accepted as
        // one of these.
        assertFalse(GrugControlWire.isCall((byte) (GrugControlWire.CALL_INVENTORY_COUNT + 1)));

        // A give names its item and the count the client computed, and a count no host function
        // can ask for, or a message that names no item, is refused rather than applied.
        GrugControlWire.Message give =
                GrugControlWire.decode(GrugControlWire.giveRequest("minecraft:stone", 64));
        assertEquals(GrugControlWire.GIVE_REQUEST, give.type);
        assertEquals("minecraft:stone", give.text);
        assertEquals(64, give.x1);
        assertFalse(GrugControlWire.isAnswer(GrugControlWire.GIVE_REQUEST));
        // A give and an answer are taken on the connection's reader thread, so neither waits for
        // the game thread to reach its connection drain; everything else waits for the game thread,
        // and a start must, because the player of a connection is learnt there (#1280).
        //
        // These assertions pin the wire's predicate, not a loader's use of it: the onRead method
        // that consults it is @GrugGenerated in each loader and is not on core's test classpath, so
        // nothing here reaches the reader-thread path. The dispatch-only multiplayer job is the
        // real regression guard, since it runs a give through a live server and client (#1288).
        assertTrue(GrugControlWire.handledOnRead(GrugControlWire.GIVE_REQUEST));
        assertTrue(GrugControlWire.handledOnRead(GrugControlWire.ANSWER_ERROR));
        assertTrue(GrugControlWire.handledOnRead(GrugControlWire.ANSWER_CHUNK));
        assertTrue(GrugControlWire.handledOnRead(GrugControlWire.ANSWER_VALUE));
        assertTrue(GrugControlWire.handledOnRead(GrugControlWire.ANSWER_NUMBER));
        assertFalse(GrugControlWire.handledOnRead(GrugControlWire.RUN_START));
        assertFalse(GrugControlWire.handledOnRead(GrugControlWire.RUN_END));
        assertFalse(GrugControlWire.handledOnRead(GrugControlWire.CALL_REQUEST));
        assertFalse(GrugControlWire.handledOnRead(GrugControlWire.CAPTURE_REQUEST));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_OVERLAY_DRAWN));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_OVERLAY_FIRST_FRAME));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(GrugControlWire.giveRequest("", 1)));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(GrugControlWire.giveRequest("minecraft:stone", 0)));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        GrugControlWire.decode(
                                GrugControlWire.giveRequest(
                                        "minecraft:stone", GrugControlWire.MAX_GIVE_COUNT + 1)));

        // Only the calls that can make the client send a packet ask the server to drain.
        assertTrue(GrugControlWire.sendsPacket(GrugControlWire.CALL_CLICK_SCREEN));
        assertTrue(GrugControlWire.sendsPacket(GrugControlWire.CALL_PRESS_SCREEN_KEY));
        assertTrue(GrugControlWire.sendsPacket(GrugControlWire.CALL_SCROLL_SCREEN));
        assertTrue(GrugControlWire.sendsPacket(GrugControlWire.CALL_CLOSE_SCREEN));
        assertTrue(GrugControlWire.sendsPacket(GrugControlWire.CALL_OPEN_INVENTORY));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_SCREEN_OPEN));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_SCREEN_READ));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_SCREEN_GEOMETRY));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_HAS_SOUND));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_WORLD_SETTLED));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_CAMERA));

        // A settle ask carries its revision in the volume slot, whole for every revision a run
        // reaches.
        GrugControlWire.Message settled =
                GrugControlWire.decode(GrugControlWire.worldSettledRequest(10, 1_234_567_890_123L));
        assertEquals(GrugControlWire.CALL_REQUEST, settled.type);
        assertEquals(10, settled.id);
        assertEquals(GrugControlWire.CALL_WORLD_SETTLED, settled.call);
        assertEquals("", settled.text);
        assertEquals(1_234_567_890_123L, (long) settled.volume);

        // A capture's eye has to be a finite position: a NaN or infinite component is refused
        // rather than compared with a camera, where NaN would never match and infinity could.
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        GrugControlWire.decode(
                                GrugControlWire.captureRequest(1, 0, 0, 1, 1, Double.NaN, 0, 0)));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        GrugControlWire.decode(
                                GrugControlWire.captureRequest(
                                        1, 0, 0, 1, 1, 0, Double.POSITIVE_INFINITY, 0)));

        byte[] unknown =
                GrugControlWire.callRequest(
                        1, (byte) (GrugControlWire.CALL_INVENTORY_COUNT + 1), "x", 0, 0, 0);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(unknown));
        byte[] nan =
                GrugControlWire.callRequest(
                        1, GrugControlWire.CALL_HAS_SOUND, "x", Double.NaN, 0, 0);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(nan));
        byte[] nanPitch =
                GrugControlWire.callRequest(
                        1, GrugControlWire.CALL_HAS_SOUND, "x", 0, Double.NaN, 0);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(nanPitch));
        byte[] nanThird =
                GrugControlWire.callRequest(
                        1, GrugControlWire.CALL_PRESS_SCREEN_KEY, "", 0, 0, Double.NaN);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(nanThird));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(GrugControlWire.answerNumber(1, Double.NaN)));
        byte[] longName =
                GrugControlWire.callRequest(
                        1,
                        GrugControlWire.CALL_HAS_SOUND,
                        "a".repeat(GrugControlWire.MAX_NAME + 1),
                        0,
                        0,
                        0);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(longName));
        byte[] atCap =
                GrugControlWire.callRequest(
                        1,
                        GrugControlWire.CALL_HAS_SOUND,
                        "a".repeat(GrugControlWire.MAX_NAME),
                        0,
                        0,
                        0);
        assertEquals(GrugControlWire.MAX_NAME, GrugControlWire.decode(atCap).text.length());
        byte[] cut = java.util.Arrays.copyOf(atCap, atCap.length - 1);
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(cut));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(java.util.Arrays.copyOf(atCap, atCap.length + 1)));
    }

    @Test
    void anAdapterThatWiresNoRegionCheckHoldsEveryRegion() throws Throwable {
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) ->
                                        java.lang.reflect.InvocationHandler.invokeDefault(
                                                proxy, method, args));
        assertTrue(adapter.holdsBlockRegion(null));
    }

    @Test
    void theAdapterCallerHandsTheCallsToTheAdapterItIsGiven() {
        List<String> seen = new ArrayList<>();
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    seen.add(
                                            method.getName()
                                                    + (args == null || args.length == 0
                                                            ? ""
                                                            : " " + args[0]));
                                    return method.getReturnType() == boolean.class
                                            ? Boolean.TRUE
                                            : method.getReturnType() == double.class
                                                    ? 0.0
                                                    : method.getReturnType() == int.class
                                                            ? 0
                                                            : method.getReturnType() == long.class
                                                                    ? 0L
                                                                    : method.getReturnType()
                                                                                    == Vec3.class
                                                                            ? new Vec3(1, 2, 3)
                                                                            : null;
                                });
        GrugControlClient.Caller caller = GrugControlClient.adapterCaller(() -> adapter);
        // The screen calls share whether a screen was already open, so start from closed.
        GrugScreenCalls.closeScreen(adapter);
        seen.clear();
        assertTrue(caller.hasSound("a"));
        caller.playUiSound("b", 1, 1);
        assertTrue(caller.isWorldSettled());
        assertTrue(caller.holdsBlocks(null));
        caller.forgetSettledFrames();
        assertEquals(0L, caller.screenIdentity());
        assertEquals(0.0, caller.screenRead(GrugScreenCalls.GUI_LEFT));
        assertTrue(caller.pressScreenKey(1, true, false, false));
        assertTrue(caller.pressScreenKeyAltgr(64));
        assertTrue(caller.scrollScreen(2, 3, -1));
        caller.closeScreen();
        assertTrue(caller.clickScreen(4, 5, 0));
        caller.openInventory();
        assertEquals(2.0, caller.camera(1));
        // The stand-in adapter has no level, so the read answers the default a client without a
        // world has and still goes through the adapter's own savedNumberOnClient.
        assertEquals(0.0, caller.savedNumber(1, 2, 3, "frame_marker"));
        assertEquals(0L, caller.clientLightFingerprint(7, 8, 9));
        assertTrue(caller.clientBlockEntityPresent(4, 5, 6));
        assertEquals(0L, caller.savedDataApplied());
        assertTrue(caller.overlaySupported());
        assertTrue(caller.overlayDrawn("coverage"));
        assertTrue(caller.overlayFirstFrameCleared("coverage"));
        assertTrue(caller.worldOverlaySupported());
        assertTrue(caller.worldOverlayDrawn("coverage"));
        caller.pressWorldKey("coverage", 89, true);
        // The mark and the press are about the mod the server says owns the running test.
        assertEquals("coverage", net.grug.minecraft.grug.GrugTestState.currentTestMod);
        // The mining crack is asked of the client's own level, which the stand-in has none of.
        assertTrue(caller.miningCrack(1, 2, 3));
        // The selection box is asked of the client's own copy of the world, which the stand-in has
        // none of either.
        assertTrue(caller.blockSelectionContains(1, 2, 3, 0.25, 0.5, 0.75));
        // No change has been reported for a path nothing touched, by the engine or a loader.
        assertEquals(0.0, caller.reloadCount("coverage/assets/none.png", false));
        assertEquals(0.0, caller.reloadCount("coverage/assets/none.png", true));
        assertTrue(caller.normalization(GrugControlWire.NORMALIZATION_CAN_FORCE));
        assertTrue(caller.normalization(GrugControlWire.NORMALIZATION_FORCE));
        // Answered from the moment the force finished, so it asks the adapter nothing more.
        assertTrue(caller.normalization(GrugControlWire.NORMALIZATION_ENABLED));
        assertTrue(caller.normalization(GrugControlWire.NORMALIZATION_RESTORE));
        assertEquals(
                List.of(
                        "hasSound a",
                        "playUiSound b",
                        "isWorldSettled",
                        "holdsBlockRegion null",
                        "forgetSettledFrames",
                        "screenIdentityForTest",
                        "guiLeftForTest",
                        "pressScreenKey 1",
                        "pressScreenKeyAltgr 64",
                        "scrollScreen 2.0",
                        "closeOpenScreenForTest",
                        "clickScreen 4.0",
                        "testPlayer",
                        "openInventory null",
                        "testCamera",
                        "savedNumberOnClient 1.0",
                        "clientLightFingerprint 7.0",
                        "clientBlockEntityPresent 4.0",
                        "savedDataApplied",
                        "overlaySupportedForTest",
                        "overlayDrawnForTest coverage",
                        "overlayFirstFrameClearedForTest coverage",
                        "worldOverlaySupportedForTest",
                        "worldOverlayDrawnForTest",
                        "pressWorldKey 89",
                        "clientLevel",
                        "miningCrackForTest null",
                        "clientLevel",
                        "blockSelectionContains null",
                        "canForceNormalizationForTest",
                        "forceNormalizationForTest",
                        "normalizationEnabledForTest",
                        "restoreNormalizationAfterTest"),
                seen);

        // The interface's own fallbacks: a loader that cannot read light answers -1, and a test's
        // light wait is true rather than blocking on a loader that has nothing to compare.
        ModLoaderAdapter bare =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) ->
                                        java.lang.reflect.InvocationHandler.invokeDefault(
                                                proxy, method, args));
        assertEquals(GrugClientLight.CANNOT_VERIFY, bare.clientLightFingerprint(1, 2, 3));
        // A loader whose travel keeps the client's level in process resends nothing, so it
        // answers that it applied no tagged saved data.
        assertEquals(0L, bare.savedDataApplied());
        assertTrue(bare.lightApplied(1, 2, 3));
        // A client forwards nothing, so its mod file calls and its crack are its own.
        assertNull(bare.forwardedClientTestCalls());
    }

    @Test
    void theClientPutsItsOwnModFileIntoTheStateAForwardedCallNames(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path mods) throws Exception {
        java.nio.file.Path file = mods.resolve("coverage/assets/grug/textures/block/a.png");
        java.nio.file.Files.createDirectories(file.getParent());
        java.nio.file.Files.writeString(file, "shipped");
        java.nio.file.Files.writeString(file.resolveSibling("a.swap.png"), "swapped");
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> mods.toFile());
        GrugControlClient.Caller caller = GrugControlClient.adapterCaller(() -> adapter);
        String path = "coverage/assets/grug/textures/block/a.png";

        caller.modFileState(path, net.grug.minecraft.grug.GrugModFileStates.indexOf("swapped"));
        assertEquals("swapped", java.nio.file.Files.readString(file));
        caller.modFileState(path, net.grug.minecraft.grug.GrugModFileStates.indexOf("normal"));
        assertEquals("shipped", java.nio.file.Files.readString(file));

        // A file the client does not have is an unchecked failure, which the client answers as an
        // error instead of acking a state it did not set.
        IllegalStateException missing =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                caller.modFileState(
                                        "coverage/assets/none.png",
                                        net.grug.minecraft.grug.GrugModFileStates.indexOf(
                                                "swapped")));
        assertTrue(missing.getMessage().contains("coverage/assets/none.png"), missing.getMessage());
        assertEquals(-1, net.grug.minecraft.grug.GrugModFileStates.indexOf("bogus"));
    }

    @Test
    void aForwardedModFilePathCannotLeaveTheClientsModsDirectory(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path root) throws Exception {
        java.nio.file.Path mods = java.nio.file.Files.createDirectories(root.resolve("mods"));
        // A sibling that shares the directory's name as a prefix, and a file outside it.
        java.nio.file.Path evil =
                java.nio.file.Files.createDirectories(root.resolve("mods-evil/assets"));
        java.nio.file.Path victim = evil.resolve("victim.png");
        java.nio.file.Files.writeString(victim, "keep");
        java.nio.file.Path outside = root.resolve("outside.png");
        java.nio.file.Files.writeString(outside, "keep");
        // A link inside the mods tree that points out of it.
        java.nio.file.Files.createDirectories(mods.resolve("m"));
        java.nio.file.Files.createSymbolicLink(mods.resolve("m/assets"), evil);
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> mods.toFile());
        GrugControlClient.Caller caller = GrugControlClient.adapterCaller(() -> adapter);
        int swapped = net.grug.minecraft.grug.GrugModFileStates.indexOf("deleted");

        for (String path :
                new String[] {
                    "x/assets/../../outside.png",
                    "x/assets/../../../mods-evil/assets/victim.png",
                    "/" + outside,
                    "x\\assets\\a.png",
                    "../mods-evil/assets/victim.png",
                    "m/assets//victim.png",
                    "m/other/a.png",
                    "m/assets/./victim.png"
                }) {
            assertThrows(RuntimeException.class, () -> caller.modFileState(path, swapped), path);
            assertThrows(RuntimeException.class, () -> caller.reloadCount(path, false), path);
            assertNotNull(
                    GrugControlServer.callProblem(
                            GrugControlWire.CALL_MOD_FILE_STATE, path, 0, 0, 0),
                    path);
            assertNotNull(
                    GrugControlServer.callProblem(GrugControlWire.CALL_RELOAD_COUNT, path, 0, 0, 0),
                    path);
        }
        // Well formed, but the link under the mods tree leads out of it, so only the client's
        // resolution of the path can refuse it.
        assertThrows(
                IllegalStateException.class,
                () -> caller.modFileState("m/assets/victim.png", swapped));
        assertNotNull(net.grug.minecraft.grug.GrugModFileStates.clientPathProblem(null));
        assertNotNull(net.grug.minecraft.grug.GrugModFileStates.clientPathProblem(""));
        assertNotNull(net.grug.minecraft.grug.GrugModFileStates.clientPathProblem("m/assets/a\0"));
        assertNull(net.grug.minecraft.grug.GrugModFileStates.clientPathProblem("m/assets/a.png"));
        // An overlay script is read by a client alone (#1500); a block's script is the server's.
        assertNull(
                net.grug.minecraft.grug.GrugModFileStates.clientPathProblem(
                        "m/code/o-Overlay.grug"));
        assertNotNull(
                net.grug.minecraft.grug.GrugModFileStates.clientPathProblem("m/code/b-Block.grug"));
        assertNotNull(
                net.grug.minecraft.grug.GrugModFileStates.clientPathProblem(
                        "m/code/sub/o-Overlay.grug"));
        assertEquals("keep", java.nio.file.Files.readString(victim));
        assertEquals("keep", java.nio.file.Files.readString(outside));
        assertTrue(
                java.nio.file.Files.notExists(root.resolve("mods-evil/assets/victim.png.grugbak")));
    }

    @Test
    void anInventoryCountIsAskedOfTheJoinedClientByTheItemsName() {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();
        List<String> failed = new ArrayList<>();
        GrugClientTestCalls.Forwarded forwarded =
                new GrugClientTestCalls.Forwarded(() -> loop.server, failed::add);
        Object item = new Object();

        assertEquals(3.0, forwarded.inventoryCount(oneItemLoader(item, "stone"), item));
        assertEquals(List.of("inventoryCount stone"), client.seen);
        assertTrue(failed.isEmpty(), failed.toString());

        // A loader that cannot name the item has nothing to ask for, which is reported.
        assertEquals(0.0, forwarded.inventoryCount(oneItemLoader(item, null), item));
        assertEquals(0.0, forwarded.inventoryCount(oneItemLoader(item, ""), item));
        assertEquals(2, failed.size(), failed.toString());
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_INVENTORY_COUNT));
    }

    @Test
    void theClientCountsItsOwnInventoryForTheNamedItem() {
        Object item = new Object();
        GrugControlClient.Caller caller =
                GrugControlClient.adapterCaller(() -> oneItemLoader(item, "stone"));
        assertEquals(2.0, caller.inventoryCount("stone"));
        assertThrows(IllegalArgumentException.class, () -> caller.inventoryCount("dirt"));
    }

    /** A loader that lists one item under {@code name} and whose player holds two of it. */
    private static ModLoaderAdapter oneItemLoader(Object item, String name) {
        return (ModLoaderAdapter)
                java.lang.reflect.Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "itemCount":
                                    return 1;
                                case "itemByIndex":
                                    return item;
                                case "itemName":
                                    return name;
                                case "countInventoryItem":
                                    return 2.0;
                                default:
                                    return null;
                            }
                        });
    }

    @Test
    void aForwardedStateTheServerDoesNotKnowIsReportedNotSentAsMinusOne() {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();
        List<String> failed = new ArrayList<>();
        GrugClientTestCalls.Forwarded forwarded =
                new GrugClientTestCalls.Forwarded(() -> loop.server, failed::add);
        forwarded.modFileState("coverage/assets/a.png", "bogus");
        assertEquals(List.of("TestTickContext.set_mod_file_state: unknown state bogus"), failed);
        assertTrue(client.seen.isEmpty(), client.seen.toString());
    }

    @Test
    void theMiningCrackAndTheModFileCallsAreAskedOfTheJoinedClientAndAnswered() {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();
        List<String> failed = new ArrayList<>();
        GrugClientTestCalls.Forwarded forwarded =
                new GrugClientTestCalls.Forwarded(() -> loop.server, failed::add);

        assertTrue(forwarded.miningCrack(1, 2, 3));
        client.miningCrackAnswer = false;
        assertFalse(forwarded.miningCrack(4, 5, 6));
        // Each crack is asked after the world is sent, so a block placed this tick is there.
        assertEquals(List.of("flush", "ask", "flush", "ask"), loop.order);
        forwarded.modFileState("coverage/assets/a.png", "swapped");
        assertEquals(5.0, forwarded.hotReloadCount("coverage/assets/a.png"));
        assertEquals(7.0, forwarded.reloadCount("coverage/assets/a.png"));
        assertEquals(
                List.of(
                        "miningCrack 1.0 2.0 3.0",
                        "miningCrack 4.0 5.0 6.0",
                        "modFileState coverage/assets/a.png 4",
                        "hotReloadCount coverage/assets/a.png",
                        "reloadCount coverage/assets/a.png"),
                client.seen);
        assertTrue(failed.isEmpty(), failed.toString());

        // Nobody started a run on this client, so every call is refused and each failure names the
        // host function that made it, rather than answering a value a test would take as real.
        Loopback idle = wireCalls(1000, new ScreenCalls());
        List<String> reports = new ArrayList<>();
        GrugClientTestCalls.Forwarded refused =
                new GrugClientTestCalls.Forwarded(() -> idle.server, reports::add);
        assertFalse(refused.miningCrack(1, 2, 3));
        refused.modFileState("coverage/assets/a.png", "swapped");
        assertEquals(0.0, refused.hotReloadCount("coverage/assets/a.png"));
        assertEquals(0.0, refused.reloadCount("coverage/assets/a.png"));
        assertEquals(4, reports.size());
        assertTrue(reports.get(0).startsWith("TestTickContext.mining_crack: "), reports.get(0));
        assertTrue(
                reports.get(1).startsWith("TestTickContext.set_mod_file_state: "), reports.get(1));
        assertTrue(reports.get(2).startsWith("TestTickContext.hot_reload_count: "), reports.get(2));
        assertTrue(reports.get(3).startsWith("TestTickContext.reload_count: "), reports.get(3));
    }

    /**
     * A stand-in loader whose own block selection is the answer given, which records what it was
     * asked, and which forwards to {@code forwarded} when that is not null. The answer and the
     * whole {@code clientOnly} capability are the test's, so which side answered a call shows in
     * its result and in what each side recorded.
     */
    private static ModLoaderAdapter blockSelectionLoader(
            GrugClientTestCalls.Forwarded forwarded,
            boolean clientOnly,
            List<String> asked,
            boolean answer) {
        return (ModLoaderAdapter)
                java.lang.reflect.Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "forwardedClientTestCalls":
                                    return forwarded;
                                case "blockSelectionIsClientOnly":
                                    return clientOnly;
                                case "blockSelectionContains":
                                    asked.add(
                                            "own " + args[1] + " " + args[2] + " " + args[3] + " "
                                                    + args[4] + " " + args[5] + " " + args[6]);
                                    return answer;
                                default:
                                    return method.isDefault()
                                            ? java.lang.reflect.InvocationHandler.invokeDefault(
                                                    proxy, method, args)
                                            : null;
                            }
                        });
    }

    @Test
    void aBlockSelectionIsAskedOfTheJoinedClientRatherThanTheLoadersOwnGame() {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();
        List<String> failed = new ArrayList<>();
        GrugClientTestCalls.Forwarded forwarded =
                new GrugClientTestCalls.Forwarded(() -> loop.server, failed::add);
        List<String> asked = new ArrayList<>();

        // 1.2.5's server has no selection box of its own, so the joined client's answer is the one
        // that counts, both ways: the loader's own opposite answer is never asked for.
        assertTrue(
                GrugClientTestCalls.blockSelectionContains(
                        blockSelectionLoader(forwarded, true, asked, false),
                        "level",
                        4,
                        5,
                        6,
                        0.25,
                        0.5,
                        0.75));
        client.blockSelectionAnswer = false;
        assertFalse(
                GrugClientTestCalls.blockSelectionContains(
                        blockSelectionLoader(forwarded, true, asked, true),
                        "level",
                        4,
                        5,
                        6,
                        0.25,
                        0.5,
                        0.75));
        // The test's blocks are queued until the tick ends, so the client is only asked once they
        // have been sent: without that it would read the world as it was before the test built it.
        assertTrue(loop.flushed);
        assertEquals(List.of("flush", "ask", "flush", "ask"), loop.order);
        assertEquals(
                List.of(
                        "blockSelection 4.0 5.0 6.0 0.25 0.5 0.75",
                        "blockSelection 4.0 5.0 6.0 0.25 0.5 0.75"),
                client.seen);
        assertTrue(asked.isEmpty(), asked.toString());
        assertTrue(failed.isEmpty(), failed.toString());
    }

    @Test
    void aBlockSelectionIsTheLoadersOwnGameWhenNothingCanBeForwarded() {
        List<String> asked = new ArrayList<>();
        // A 1.2.5 server whose client never started a run has nobody to ask, so its own call runs
        // and refuses as it did before there was a channel: the world is not even flushed.
        ScreenCalls client = new ScreenCalls();
        Loopback idle = wireCalls(1000, client);
        GrugClientTestCalls.Forwarded unstarted =
                new GrugClientTestCalls.Forwarded(
                        () -> idle.server,
                        message -> {
                            throw new AssertionError(message);
                        });
        assertTrue(
                GrugClientTestCalls.blockSelectionContains(
                        blockSelectionLoader(unstarted, true, asked, true),
                        "level",
                        1,
                        2,
                        3,
                        0.25,
                        0.5,
                        0.75));
        assertFalse(idle.flushed);
        assertTrue(client.seen.isEmpty(), client.seen.toString());

        // A loader with a client but no channel, and a client process with no channel at all,
        // answer from their own game: their server's copy of the world is the one their tests
        // built, and forwarding it would read the client's copy before a flush.
        Loopback joined = wireCalls(1000, client);
        joined.client.beginRun();
        GrugClientTestCalls.Forwarded forwarded =
                new GrugClientTestCalls.Forwarded(() -> joined.server, failed -> {});
        assertTrue(
                GrugClientTestCalls.blockSelectionContains(
                        blockSelectionLoader(forwarded, false, asked, true),
                        "level",
                        1,
                        2,
                        3,
                        0.25,
                        0.5,
                        0.75));
        assertTrue(
                GrugClientTestCalls.blockSelectionContains(
                        blockSelectionLoader(null, false, asked, true),
                        "level",
                        1,
                        2,
                        3,
                        0.25,
                        0.5,
                        0.75));
        assertTrue(
                GrugClientTestCalls.blockSelectionContains(
                        blockSelectionLoader(null, true, asked, true),
                        "level",
                        1,
                        2,
                        3,
                        0.25,
                        0.5,
                        0.75));
        assertEquals(
                List.of(
                        "own 1.0 2.0 3.0 0.25 0.5 0.75",
                        "own 1.0 2.0 3.0 0.25 0.5 0.75",
                        "own 1.0 2.0 3.0 0.25 0.5 0.75",
                        "own 1.0 2.0 3.0 0.25 0.5 0.75"),
                asked);
        assertFalse(joined.flushed);
        assertTrue(client.seen.isEmpty(), client.seen.toString());
    }

    @Test
    void aBlockSelectionThatCannotBeAskedIsReportedAndAnswersFalse() {
        ScreenCalls client = new ScreenCalls();
        Loopback idle = wireCalls(1000, client);
        List<String> reports = new ArrayList<>();
        GrugClientTestCalls.Forwarded refused =
                new GrugClientTestCalls.Forwarded(() -> idle.server, reports::add);

        assertFalse(refused.blockSelectionContains(1, 2, 3, 0.25, 0.5, 0.75));
        assertEquals(
                List.of(
                        "TestTickContext.block_selection: No client has started a run, so there is"
                                + " no block selection to read. A client starts a run when its"
                                + " player starts one."),
                reports);
        assertFalse(idle.flushed);
        assertTrue(client.seen.isEmpty(), client.seen.toString());

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> idle.server.blockSelectionContains(1, 2, 3, 0.25, 0.5, 0.75));
        assertTrue(e.getMessage().contains("No client has started a run"), e.getMessage());
    }

    @Test
    void aClientBlockEntityReadIsAskedOfTheJoinedClientAndAnswered() throws Exception {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();

        client.blockEntityPresent = false;
        assertFalse(loop.server.clientBlockEntityPresent(1, 2, 3));
        client.blockEntityPresent = true;
        assertTrue(loop.server.clientBlockEntityPresent(4, 5, 6));

        assertTrue(loop.flushed);
        assertEquals(
                List.of(
                        "clientBlockEntityPresent 1.0 2.0 3.0",
                        "clientBlockEntityPresent 4.0 5.0 6.0"),
                client.seen);
    }

    /**
     * A travel asks its joined client which tagged saved-data packet it applied last, and a client
     * whose transport has no tag answers the default 0 (#2306). The number is the answer, so the
     * wait's own compare is what tells arrival from a resend the client has not handled yet.
     */
    @Test
    void aSavedDataAppliedReadIsAskedOfTheJoinedClientAndAnswered() throws Exception {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();

        assertEquals(0.0, loop.server.savedDataApplied());
        assertTrue(client.seen.isEmpty(), client.seen.toString());
    }

    @Test
    void aSavedDataAppliedReadThatCannotBeAskedIsReported() {
        ScreenCalls client = new ScreenCalls();
        Loopback idle = wireCalls(1000, client);

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> idle.server.savedDataApplied());
        assertTrue(e.getMessage().contains("No client has started a run"), e.getMessage());
        assertTrue(client.seen.isEmpty(), client.seen.toString());
    }

    @Test
    void aClientBlockEntityReadThatCannotBeAskedIsReportedAndAnswersFalse() {
        ScreenCalls client = new ScreenCalls();
        Loopback idle = wireCalls(1000, client);
        List<String> reports = new ArrayList<>();
        GrugClientTestCalls.Forwarded refused =
                new GrugClientTestCalls.Forwarded(() -> idle.server, reports::add);

        assertFalse(refused.clientBlockEntityPresent(1, 2, 3));
        assertEquals(
                List.of(
                        "TestTickContext.client_block_entity_present: No client has started a run,"
                            + " so there is no client block entity to read. A client starts a run"
                            + " when its player starts one."),
                reports);
        assertFalse(idle.flushed);
        assertTrue(client.seen.isEmpty(), client.seen.toString());
    }

    @Test
    void theNormalizationQuestionsAreAskedOfTheJoinedClientAndAnswered() {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();
        List<String> failed = new ArrayList<>();
        GrugClientTestCalls.Forwarded forwarded =
                new GrugClientTestCalls.Forwarded(() -> loop.server, failed::add);
        assertTrue(forwarded.normalization(GrugControlWire.NORMALIZATION_CAN_FORCE));
        client.normalizationAnswer = false;
        assertFalse(forwarded.normalization(GrugControlWire.NORMALIZATION_FORCE));
        assertFalse(forwarded.normalization(GrugControlWire.NORMALIZATION_RESTORE));
        assertFalse(forwarded.normalization(GrugControlWire.NORMALIZATION_ENABLED));
        assertEquals(
                List.of("normalization 0", "normalization 1", "normalization 2", "normalization 3"),
                client.seen);
        assertTrue(failed.isEmpty(), failed.toString());

        // A question the client could not be asked is reported and answers false.
        Loopback idle = wireCalls(1000, new ScreenCalls());
        List<String> reports = new ArrayList<>();
        GrugClientTestCalls.Forwarded refused =
                new GrugClientTestCalls.Forwarded(() -> idle.server, reports::add);
        assertFalse(refused.normalization(GrugControlWire.NORMALIZATION_FORCE));
        assertEquals(1, reports.size());
        assertTrue(reports.get(0).startsWith("The forced normalization: "), reports.get(0));

        assertNull(GrugControlServer.callProblem(GrugControlWire.CALL_NORMALIZATION, "", 3, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(GrugControlWire.CALL_NORMALIZATION, "", 4, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(GrugControlWire.CALL_NORMALIZATION, "", 0.5, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(GrugControlWire.CALL_NORMALIZATION, "", -1, 0, 0));
    }

    @Test
    void aControlMessageQueuedFromTheReaderThreadIsDrainedOnTheGameTick() {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();
        byte[] request =
                GrugControlWire.callRequest(
                        1,
                        GrugControlWire.CALL_NORMALIZATION,
                        "",
                        GrugControlWire.NORMALIZATION_CAN_FORCE,
                        0,
                        0);

        GrugControlClient.queueMessage(request);
        assertTrue(client.seen.isEmpty(), "queued messages are not handled until drain");

        GrugControlClient.drainPendingMessages();

        assertEquals(List.of("normalization 0"), client.seen);
    }

    @Test
    void queueingWithNoClientDoesNothing() throws Exception {
        java.lang.reflect.Field current = GrugControlClient.class.getDeclaredField("current");
        current.setAccessible(true);
        Object saved = current.get(null);
        current.set(null, null);
        try {
            byte[] request =
                    GrugControlWire.callRequest(
                            1,
                            GrugControlWire.CALL_NORMALIZATION,
                            "",
                            GrugControlWire.NORMALIZATION_CAN_FORCE,
                            0,
                            0);
            GrugControlClient.queueMessage(request);
            assertNull(current.get(null));
        } finally {
            current.set(null, saved);
        }
    }

    @Test
    void drainingWithNoClientDoesNothing() throws Exception {
        java.lang.reflect.Field current = GrugControlClient.class.getDeclaredField("current");
        current.setAccessible(true);
        Object saved = current.get(null);
        current.set(null, null);
        try {
            GrugControlClient.drainPendingMessages();
            assertNull(current.get(null));
        } finally {
            current.set(null, saved);
        }
    }

    @Test
    void handleOrQueueDefersOnAClientAndHandlesImmediatelyOnAServer() throws Exception {
        java.lang.reflect.Field current = GrugControlClient.class.getDeclaredField("current");
        current.setAccessible(true);
        Object saved = current.get(null);
        byte[] request =
                GrugControlWire.callRequest(
                        1,
                        GrugControlWire.CALL_NORMALIZATION,
                        "",
                        GrugControlWire.NORMALIZATION_CAN_FORCE,
                        0,
                        0);
        boolean[] immediate = {false};

        // Server-shaped: no current client; the packet's fallback runs immediately.
        current.set(null, null);
        try {
            GrugControlClient.handleOrQueue(request, () -> immediate[0] = true);
            assertTrue(immediate[0]);

            // Client-shaped: current client exists; the message is queued for drain.
            ScreenCalls client = new ScreenCalls();
            Loopback loop = wireCalls(1000, client);
            loop.client.beginRun();
            immediate[0] = false;
            GrugControlClient.handleOrQueue(request, () -> immediate[0] = true);
            assertFalse(immediate[0]);
            assertTrue(client.seen.isEmpty());
            GrugControlClient.drainPendingMessages();
            assertFalse(immediate[0]);
            assertEquals(List.of("normalization 0"), client.seen);
        } finally {
            current.set(null, saved);
        }
    }

    @Test
    void theNewCallsRefuseArgumentsTheClientCouldNotAct() {
        String longPath = "x".repeat(GrugControlWire.MAX_NAME + 1);
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_MINING_CRACK));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_MOD_FILE_STATE));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_RELOAD_COUNT));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_MINING_CRACK));
        assertNull(GrugControlServer.callProblem(GrugControlWire.CALL_MINING_CRACK, "", 1, 2, 3));
        assertNotNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_MINING_CRACK, "", Double.NaN, 2, 3));
        // A block selection adds a second position. Its point is a block-local offset, so a value
        // outside 0 to 1 is legal; only a number that is not finite is refused, in either position.
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_BLOCK_SELECTION));
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_WORLD_OVERLAY));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_BLOCK_SELECTION));
        assertNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_BLOCK_SELECTION, "", 1, 2, 3, 0.25, 0.5, 0.75));
        assertNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_BLOCK_SELECTION, "", 1, 2, 3, -2, 3, 4));
        assertNotNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_BLOCK_SELECTION,
                        "",
                        Double.NaN,
                        2,
                        3,
                        0.25,
                        0.5,
                        0.75));
        assertNotNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_BLOCK_SELECTION,
                        "",
                        1,
                        2,
                        3,
                        0.25,
                        Double.POSITIVE_INFINITY,
                        0.75));
        // The client block entity read is a position, so only a finite one is a call.
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_CLIENT_BLOCK_ENTITY));
        assertNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_CLIENT_BLOCK_ENTITY, "", 1, 2, 3));
        assertNotNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_CLIENT_BLOCK_ENTITY, "", Double.NaN, 2, 3));
        // The saved-data applied read names no block and no number: its one answer is the client's
        // own sequence, so any argument slot is ignored.
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_SAVED_DATA_APPLIED));
        assertNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_SAVED_DATA_APPLIED, "", 0, 0, 0));
        assertNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_MOD_FILE_STATE, "a/assets/b", 4, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(GrugControlWire.CALL_MOD_FILE_STATE, "", 0, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(GrugControlWire.CALL_MOD_FILE_STATE, null, 0, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_MOD_FILE_STATE, longPath, 0, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_MOD_FILE_STATE, "a/assets/b", -1, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_MOD_FILE_STATE, "a/assets/b", 5, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_MOD_FILE_STATE, "a/assets/b", 0.5, 0, 0));
        assertNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_RELOAD_COUNT, "a/assets/b", 0, 0, 0));
        assertNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_RELOAD_COUNT, "a/assets/b", 1, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_RELOAD_COUNT, "a/assets/b", 2, 0, 0));
        assertNotNull(
                GrugControlServer.callProblem(GrugControlWire.CALL_RELOAD_COUNT, "", 0, 0, 0));
    }

    @Test
    void aDedicatedServerForwardsOnlyTheFilesAClientReads(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path serverMods) throws Exception {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();
        GrugClientTestCalls.Forwarded forwarded =
                new GrugClientTestCalls.Forwarded(
                        () -> loop.server,
                        message -> {
                            throw new AssertionError(message);
                        });
        java.nio.file.Path code = serverMods.resolve("coverage/code/a.grug");
        java.nio.file.Files.createDirectories(code.getParent());
        java.nio.file.Files.writeString(code, "text\n");
        java.lang.reflect.Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        Object saved = field.get(null);
        field.set(
                null,
                java.lang.reflect.Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) ->
                                method.getName().equals("forwardedClientTestCalls")
                                        ? forwarded
                                        : method.getName().equals("getGrugModsDirectory")
                                                ? serverMods.toFile()
                                                : method.isDefault()
                                                        ? java.lang.reflect.InvocationHandler
                                                                .invokeDefault(proxy, method, args)
                                                        : null));
        try {
            // A texture is the client's alone: the server asks the client and writes nothing.
            String texture = "coverage/assets/grug/textures/block/a.png";
            HostFunctions.TestTickContext_set_mod_file_state(
                    GrugTestContexts.tick(), texture, "swapped");
            assertEquals(
                    5.0,
                    HostFunctions.TestTickContext_hot_reload_count(
                            GrugTestContexts.tick(), texture));
            assertEquals(
                    7.0,
                    HostFunctions.TestTickContext_reload_count(GrugTestContexts.tick(), texture));
            assertEquals(
                    List.of(
                            "modFileState " + texture + " 4",
                            "hotReloadCount " + texture,
                            "reloadCount " + texture),
                    client.seen);

            // A script is compiled and reloaded by the server itself, so it never leaves it.
            client.seen.clear();
            HostFunctions.TestTickContext_set_mod_file_state(
                    GrugTestContexts.tick(), "coverage/code/a.grug", "invalid");
            assertTrue(
                    java.nio.file.Files.readString(code).startsWith("!"),
                    "The server's own file was disturbed.");
            assertEquals(
                    0.0,
                    HostFunctions.TestTickContext_hot_reload_count(
                            GrugTestContexts.tick(), "coverage/code/a.grug"));
            assertEquals(
                    0.0,
                    HostFunctions.TestTickContext_reload_count(
                            GrugTestContexts.tick(), "coverage/code/a.grug"));
            assertTrue(client.seen.isEmpty(), client.seen.toString());
        } finally {
            field.set(null, saved);
        }
    }

    @Test
    void aJoinedClientEarnsEveryAchievementBeforeItTakesACapture() {
        List<String> order = new ArrayList<>();
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    if (method.getName().equals("markAchievementsEarnedForTest")) {
                                        order.add("earned");
                                    }
                                    return null;
                                });
        Loopback loop = new Loopback();
        loop.server = new GrugControlServer(loop, 1000);
        loop.client =
                new GrugControlClient(
                        loop,
                        (eye, x1, y1, x2, y2, done, failed) -> {
                            order.add("captured");
                            done.accept(
                                    new java.awt.image.BufferedImage(
                                            1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB));
                        },
                        GrugControlClient.adapterCaller(() -> adapter),
                        -1,
                        -1);
        loop.client.beginRun();
        loop.client.onMessage(GrugControlWire.captureRequest(1, 0, 0, 1, 1, 0.5, 65.62, 0.5));
        assertEquals(List.of("earned", "captured"), order);
    }

    @Test
    void theFourNormalizationQuestionsGoToTheJoinedClientOrTheLoaderItself() {
        ScreenCalls client = new ScreenCalls();
        Loopback loop = wireCalls(1000, client);
        loop.client.beginRun();
        GrugClientTestCalls.Forwarded forwarded =
                new GrugClientTestCalls.Forwarded(
                        () -> loop.server,
                        message -> {
                            throw new AssertionError(message);
                        });
        // The loader's own answers are the opposite of the client's, so which side was asked shows
        // in every result.
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) ->
                                        method.getName().equals("forwardedClientTestCalls")
                                                ? forwarded
                                                : method.getName()
                                                                .equals(
                                                                        "canForceNormalizationForTest")
                                                        ? Boolean.TRUE
                                                        : method.getName()
                                                                        .equals(
                                                                                "forceNormalizationForTest")
                                                                ? Boolean.TRUE
                                                                : method.getName()
                                                                                .equals(
                                                                                        "restoreNormalizationAfterTest")
                                                                        ? Boolean.FALSE
                                                                        : method.getName()
                                                                                        .equals(
                                                                                                "normalizationEnabledForTest")
                                                                                ? Boolean.TRUE
                                                                                : null);

        client.normalizationAnswer = true;
        assertTrue(GrugForcedNormalization.canForce(adapter));
        assertTrue(GrugForcedNormalization.force(adapter));
        assertTrue(GrugForcedNormalization.restore(adapter));
        assertTrue(GrugForcedNormalization.enabled(adapter));
        assertEquals(
                List.of("normalization 0", "normalization 1", "normalization 2", "normalization 3"),
                client.seen);

        // A loader with no client to ask answers with its own adapter, and nothing is sent.
        ModLoaderAdapter alone =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) ->
                                        method.getName().equals("forwardedClientTestCalls")
                                                ? null
                                                : method.getName()
                                                                .equals(
                                                                        "canForceNormalizationForTest")
                                                        ? Boolean.TRUE
                                                        : method.getName()
                                                                        .equals(
                                                                                "forceNormalizationForTest")
                                                                ? Boolean.TRUE
                                                                : method.getName()
                                                                                .equals(
                                                                                        "restoreNormalizationAfterTest")
                                                                        ? Boolean.FALSE
                                                                        : Boolean.TRUE);
        client.seen.clear();
        client.normalizationAnswer = false;
        assertTrue(GrugForcedNormalization.canForce(alone));
        assertTrue(GrugForcedNormalization.force(alone));
        assertFalse(GrugForcedNormalization.restore(alone));
        assertTrue(GrugForcedNormalization.enabled(alone));
        assertTrue(client.seen.isEmpty());
        loop.client.endRun();
    }

    @Test
    void aForwardedOverlayReadIsAskedOfTheJoinedClientAndAnswered() {
        ScreenCalls overlays = new ScreenCalls();
        Loopback loop = wireCalls(1000, overlays);
        loop.client.beginRun();
        GrugOverlayCalls.Forwarded forwarded =
                new GrugOverlayCalls.Forwarded(
                        () -> loop.server,
                        message -> {
                            throw new AssertionError(message);
                        });

        assertTrue(forwarded.supported());
        assertTrue(forwarded.drawn("coverage"));
        assertTrue(forwarded.firstFrameCleared("coverage"));
        // The other side of each answer, so a loader without the overlay and a frame that has not
        // drawn it yet are both answered rather than assumed.
        overlays.overlaySupported = false;
        overlays.overlayDrawn = false;
        overlays.overlayFirstFrameCleared = false;
        assertFalse(forwarded.supported());
        assertFalse(forwarded.drawn("jei"));
        assertFalse(forwarded.firstFrameCleared("jei"));
        assertEquals(
                List.of(
                        "overlaySupported",
                        "overlayDrawn coverage",
                        "overlayFirstFrameCleared coverage",
                        "overlaySupported",
                        "overlayDrawn jei",
                        "overlayFirstFrameCleared jei"),
                overlays.seen);

        // A read the client cannot answer is reported as the host function's error, not as a false
        // a test would take for a loader without the overlay.
        List<String> failed = new ArrayList<>();
        ScreenCalls broken = new ScreenCalls();
        broken.overlayFails = true;
        Loopback failing = wireCalls(1000, broken);
        failing.client.beginRun();
        GrugOverlayCalls.Forwarded reports =
                new GrugOverlayCalls.Forwarded(() -> failing.server, failed::add);
        assertFalse(reports.supported());
        assertFalse(reports.drawn("coverage"));
        assertFalse(reports.firstFrameCleared("coverage"));
        assertEquals(3, failed.size());
        assertTrue(failed.get(0).contains("Test.overlay_supported"), failed.get(0));
        assertTrue(failed.get(1).contains("TestTickContext.overlay_drawn"), failed.get(1));
        assertTrue(
                failed.get(2).contains("TestTickContext.overlay_first_frame_cleared"),
                failed.get(2));

        // A server nobody started a run on has no client to ask, and says so.
        List<String> noStarter = new ArrayList<>();
        GrugOverlayCalls.Forwarded without =
                new GrugOverlayCalls.Forwarded(
                        () -> wireCalls(1000, overlays).server, noStarter::add);
        assertFalse(without.supported());
        assertEquals(1, noStarter.size());
        assertTrue(noStarter.get(0).contains("No client has started a run"), noStarter.get(0));
        GrugControlServer.clearFailure();
    }

    @Test
    void aForwardedWorldOverlayCallIsAskedOfTheJoinedClientAndAnswered() {
        ScreenCalls overlays = new ScreenCalls();
        Loopback loop = wireCalls(1000, overlays);
        loop.client.beginRun();
        GrugOverlayCalls.Forwarded forwarded =
                new GrugOverlayCalls.Forwarded(
                        () -> loop.server,
                        message -> {
                            throw new AssertionError(message);
                        });

        assertTrue(forwarded.worldSupported());
        assertTrue(forwarded.worldDrawn("coverage"));
        forwarded.pressWorldKey("coverage", 89, true);
        overlays.overlaySupported = false;
        overlays.overlayDrawn = false;
        assertFalse(forwarded.worldSupported());
        assertFalse(forwarded.worldDrawn("jei"));
        forwarded.pressWorldKey("jei", 48, false);
        assertEquals(
                List.of(
                        "worldOverlaySupported",
                        "worldOverlayDrawn coverage",
                        "pressWorldKey coverage 89 true",
                        "worldOverlaySupported",
                        "worldOverlayDrawn jei",
                        "pressWorldKey jei 48 false"),
                overlays.seen);

        // A call the client cannot answer is reported as the host function's error.
        List<String> failed = new ArrayList<>();
        ScreenCalls broken = new ScreenCalls();
        broken.overlayFails = true;
        Loopback failing = wireCalls(1000, broken);
        failing.client.beginRun();
        GrugOverlayCalls.Forwarded reports =
                new GrugOverlayCalls.Forwarded(() -> failing.server, failed::add);
        assertFalse(reports.worldSupported());
        assertFalse(reports.worldDrawn("coverage"));
        reports.pressWorldKey("coverage", 89, false);
        assertEquals(3, failed.size());
        assertTrue(failed.get(0).contains("Test.world_overlay_supported"), failed.get(0));
        assertTrue(failed.get(1).contains("TestTickContext.world_overlay_drawn"), failed.get(1));
        assertTrue(failed.get(2).contains("TestTickContext.press_world_key"), failed.get(2));
        GrugControlServer.clearFailure();
    }

    @Test
    void aForwardedWorldOverlayCallSaysWhatItCannotCarry() {
        assertTrue(GrugControlWire.isCall(GrugControlWire.CALL_WORLD_OVERLAY));
        assertFalse(GrugControlWire.sendsPacket(GrugControlWire.CALL_WORLD_OVERLAY));
        byte call = GrugControlWire.CALL_WORLD_OVERLAY;
        assertNull(GrugControlServer.callProblem(call, "", 0, 0, 0));
        assertNull(GrugControlServer.callProblem(call, "coverage", 1, 0, 0));
        assertNull(GrugControlServer.callProblem(call, "coverage", 2, 89, 1));
        assertTrue(GrugControlServer.callProblem(call, "", 3, 0, 0).contains("0 to 2"));
        assertTrue(GrugControlServer.callProblem(call, "", -1, 0, 0).contains("0 to 2"));
        assertTrue(GrugControlServer.callProblem(call, "", 0.5, 0, 0).contains("0 to 2"));
        assertTrue(
                GrugControlServer.callProblem(call, null, 1, 0, 0).contains("names no test mod"));
        assertTrue(
                GrugControlServer.callProblem(call, null, 2, 89, 0).contains("names no test mod"));
        assertTrue(
                GrugControlServer.callProblem(call, "coverage", 2, -1, 0).contains("whole number"));
        assertTrue(GrugControlServer.callProblem(call, "coverage", 2, 89, 2).contains("0 or 1"));
    }

    @Test
    void aForwardedOverlayReadSaysWhatItCannotCarry() {
        assertEquals(
                null,
                GrugControlServer.callProblem(GrugControlWire.CALL_OVERLAY_SUPPORTED, "", 0, 0, 0),
                "the support read carries no name");
        assertEquals(
                null,
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_OVERLAY_DRAWN, "coverage", 0, 0, 0));
        assertEquals(
                null,
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_OVERLAY_FIRST_FRAME, "coverage", 0, 0, 0));

        // The drawn read names the mod whose overlay the test waits for, so a call with no name is
        // refused rather than answered about whichever overlay the client last drew.
        String missing =
                GrugControlServer.callProblem(GrugControlWire.CALL_OVERLAY_DRAWN, null, 0, 0, 0);
        assertTrue(missing.contains("names no test mod"), missing);
        String missingFirstFrame =
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_OVERLAY_FIRST_FRAME, null, 0, 0, 0);
        assertTrue(missingFirstFrame.contains("names no test mod"), missingFirstFrame);
        String tooLong =
                GrugControlServer.callProblem(
                        GrugControlWire.CALL_OVERLAY_DRAWN,
                        "x".repeat(GrugControlWire.MAX_NAME + 1),
                        0,
                        0,
                        0);
        assertTrue(tooLong.contains("over " + GrugControlWire.MAX_NAME + " bytes"), tooLong);
    }

    @Test
    void aGiveTheJoinedClientSendsIsAppliedOnTheNextDrain() {
        Loopback loop = wireCalls(1000, new ScreenCalls());
        // Empty frames, a start, and anything but an answer while no starter exists are left to
        // the game thread. The four loaders' onReads are their sender lookup and this call, so this
        // is the whole decision (#1418).
        assertFalse(loop.server.onRead(PLAYER, new byte[0]));
        assertFalse(loop.server.onRead(PLAYER, GrugControlWire.runStart()));
        assertFalse(loop.server.onRead(PLAYER, GrugControlWire.giveRequest("minecraft:stone", 1)));
        // An answer is taken either way: the game thread that would read it is the frozen one.
        assertTrue(loop.server.onRead(PLAYER, GrugControlWire.answerValue(1, (byte) 1)));
        loop.server.onMessage(PLAYER, GrugControlWire.runStart());
        // The starter's give is handled on the reader thread once a starter exists, where it only
        // joins the queue the next drain applies.
        assertTrue(loop.server.onRead(PLAYER, GrugControlWire.giveRequest("minecraft:stone", 1)));
        assertTrue(loop.given.isEmpty());
        loop.server.applyClientWork();
        assertEquals(1, loop.drained);
        assertEquals(List.of("minecraft:stonex1"), loop.given);

        // A run that ended drops what its client asked for and does not apply it later.
        loop.server.onMessage(PLAYER, GrugControlWire.giveRequest("minecraft:dirt", 64));
        loop.server.endRun();
        loop.server.applyClientWork();
        assertEquals(List.of("minecraft:stonex1"), loop.given);

        // A give from a player who is not the starter is ignored, the way every other message is.
        Loopback other = wireCalls(1000, new ScreenCalls());
        other.server.onMessage(PLAYER, GrugControlWire.runStart());
        other.server.onMessage("bob", GrugControlWire.giveRequest("minecraft:stone", 1));
        other.server.applyClientWork();
        assertTrue(other.given.isEmpty());
    }

    @Test
    void aGiveIsReadOnItsConnectionThreadOnlyFromAConnectionWhosePlayerIsKnown() throws Exception {
        // Stands in for a loader that gives to its sender and has learnt the players of some of its
        // connections: the read-thread question is asked of the same lookup the drain gives
        // through, so this is what a loader's onRead leaves to core (#1418).
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        List<String> given = new ArrayList<>();
        ModLoaderAdapter adapter =
                playerGiveAdapter(
                        new Object(),
                        given,
                        java.util.Set.of("player of alice", "player of bob", "player of carol"));
        loop.server.onMessage("alice", GrugControlWire.runStart());
        withAdapter(adapter, loop::runTasks);
        assertEquals("alice", loop.server.starter());
        byte[] give = GrugControlWire.giveRequest("grug:test", 1);

        // The loader has learnt bob's player, so his give is taken on his connection's thread and
        // applied by the next drain, which is the zero-delay give #1280 built.
        assertTrue(loop.server.onRead("bob", give));
        withAdapter(adapter, loop.server::applyClientWork);
        assertEquals(List.of("player of bob x1"), given);

        // A connection whose player the loader has not learnt is not: its give is left to the game
        // thread, which reads the start that came before it and learns the player there, so the
        // give is applied and nothing is lost (#1288, #1418).
        int tasksBefore = loop.tasks.size();
        loop.playerPresent = false;
        assertFalse(loop.server.onRead("carol", give));
        assertEquals(
                tasksBefore,
                loop.tasks.size(),
                "a give left to the game thread is not queued or drained there");
        loop.playerPresent = true;
        loop.server.onMessage("carol", GrugControlWire.runStart());
        loop.server.onMessage("carol", give);
        withAdapter(adapter, loop.server::applyClientWork);
        assertEquals(List.of("player of bob x1", "player of carol x1"), given);
    }

    @Test
    void aTransferIsSentOnlyWhileARunIsActiveAndRefusedWhenItNamesNothing() {
        Loopback loop = wireCalls(1000, new ScreenCalls());
        assertThrows(
                IllegalStateException.class, () -> GrugControlClient.transferToServer(1, 2, true));
        loop.client.beginRun();
        GrugControlClient.transferToServer(1, 2, true);
        GrugControlWire.Message sent =
                GrugControlWire.decode(loop.toServer.get(loop.toServer.size() - 1));
        assertEquals(GrugControlWire.TRANSFER_REQUEST, sent.type);
        assertEquals(1, sent.x1);
        assertEquals(2, sent.y1);
        assertEquals(1, sent.x2);
        assertTrue(GrugControlWire.handledOnRead(GrugControlWire.TRANSFER_REQUEST));
        loop.client.endRun();

        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(GrugControlWire.transferRequest(-1, 0, false)));
        assertThrows(
                IllegalArgumentException.class,
                () -> GrugControlWire.decode(GrugControlWire.transferRequest(0, -1, false)));
        byte[] badFlag = GrugControlWire.transferRequest(0, 0, false);
        badFlag[badFlag.length - 1] = 2;
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(badFlag));
    }

    @Test
    void aClearOfTheServersCursorKeepsItsOrderAmongTheGives() {
        Loopback loop = wireCalls(1000, new ScreenCalls());
        assertEquals(
                GrugControlWire.DELETE_CARRIED_REQUEST,
                GrugControlWire.decode(GrugControlWire.deleteCarriedRequest()).type);
        assertFalse(GrugControlWire.isAnswer(GrugControlWire.DELETE_CARRIED_REQUEST));
        assertTrue(GrugControlWire.handledOnRead(GrugControlWire.DELETE_CARRIED_REQUEST));
        assertFalse(loop.server.onRead(PLAYER, GrugControlWire.deleteCarriedRequest()));
        loop.server.onMessage(PLAYER, GrugControlWire.runStart());
        assertTrue(loop.server.handlesOnRead(GrugControlWire.DELETE_CARRIED_REQUEST, PLAYER));
        assertFalse(loop.server.handlesOnRead(GrugControlWire.DELETE_CARRIED_REQUEST, "bob"));
        assertFalse(loop.server.handlesOnRead(GrugControlWire.DELETE_CARRIED_REQUEST, null));

        loop.server.onMessage(PLAYER, GrugControlWire.giveRequest("minecraft:stone", 1));
        loop.server.onMessage(PLAYER, GrugControlWire.deleteCarriedRequest());
        assertTrue(loop.given.isEmpty());
        loop.server.applyClientWork();
        assertEquals(List.of("minecraft:stonex1", "deleteCarried"), loop.given);

        // Only the starter's clear counts, like every other message.
        loop.given.clear();
        loop.server.onMessage("bob", GrugControlWire.deleteCarriedRequest());
        loop.server.applyClientWork();
        assertTrue(loop.given.isEmpty());

        // The client sends it only while its run is active.
        assertThrows(IllegalStateException.class, GrugControlClient::deleteCarriedOnServer);
        loop.client.beginRun();
        GrugControlClient.deleteCarriedOnServer();
        assertEquals(
                GrugControlWire.DELETE_CARRIED_REQUEST,
                GrugControlWire.decode(loop.toServer.get(loop.toServer.size() - 1)).type);
        loop.client.endRun();
    }

    @Test
    void aDropAndASlotWriteTheJoinedClientNamesAreAppliedOnTheNextDrain() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        ModLoaderAdapter adapter =
                playerGiveAdapter(new Object(), loop.given, java.util.Set.of("player of alice"));
        byte[] drop = GrugControlWire.dropInventoryRequest(3, 64, -2);
        byte[] slot = GrugControlWire.setItemInSlotRequest(3, 64, -2, 7, 4, "minecraft:stone");
        GrugControlWire.Message dropped = GrugControlWire.decode(drop);
        GrugControlWire.Message written = GrugControlWire.decode(slot);
        assertEquals(GrugControlWire.DROP_INVENTORY_REQUEST, dropped.type);
        assertEquals(
                List.of(3.0, 64.0, -2.0), List.of(dropped.volume, dropped.pitch, dropped.third));
        assertEquals(GrugControlWire.SET_ITEM_IN_SLOT_REQUEST, written.type);
        assertEquals(
                List.of(3.0, 64.0, -2.0), List.of(written.volume, written.pitch, written.third));
        assertEquals(7.0, written.fourth, 0.0);
        assertEquals(4.0, written.fifth, 0.0);
        assertEquals("minecraft:stone", written.text);

        // Both are handled on the reader thread only once a starter exists, like every other
        // message that changes the world, and only from a connection whose player is known.
        assertFalse(GrugControlWire.isAnswer(GrugControlWire.DROP_INVENTORY_REQUEST));
        assertFalse(GrugControlWire.isAnswer(GrugControlWire.SET_ITEM_IN_SLOT_REQUEST));
        assertTrue(GrugControlWire.handledOnRead(GrugControlWire.DROP_INVENTORY_REQUEST));
        assertTrue(GrugControlWire.handledOnRead(GrugControlWire.SET_ITEM_IN_SLOT_REQUEST));
        assertFalse(loop.server.onRead("alice", drop));
        loop.server.onMessage("alice", GrugControlWire.runStart());
        withAdapter(adapter, loop::runTasks);
        assertTrue(loop.server.handlesOnRead(GrugControlWire.DROP_INVENTORY_REQUEST, "alice"));
        // A connection whose player the loader knows is read on its own thread, like a give, and
        // the starter check then drops what that read queued.
        assertTrue(loop.server.handlesOnRead(GrugControlWire.DROP_INVENTORY_REQUEST, "bob"));
        assertFalse(loop.server.handlesOnRead(GrugControlWire.DROP_INVENTORY_REQUEST, null));

        // They join the give queue in the order the client sent them, so a slot write a click made
        // before its drop applies first.
        loop.server.onMessage("alice", GrugControlWire.giveRequest("grug:test", 1));
        loop.server.onMessage("alice", slot);
        loop.server.onMessage("alice", drop);
        assertTrue(loop.given.isEmpty(), "the network thread applies nothing");
        withAdapter(adapter, loop.server::applyClientWork);
        assertEquals(
                List.of(
                        "player of alice x1",
                        "slot player of alice 3.0,64.0,-2.0 7.0 minecraft:stonex4",
                        "drop player of alice 3.0,64.0,-2.0"),
                loop.given);

        // Only the starter's requests count, like every other message.
        loop.given.clear();
        loop.server.onMessage("bob", drop);
        loop.server.onMessage("bob", slot);
        loop.server.applyClientWork();
        assertTrue(loop.given.isEmpty());
    }

    @Test
    void aDropOrASlotWriteIsSentOnlyWhileThisClientsOwnRunIsActive() {
        Loopback loop = wireCalls(1000, new ScreenCalls());
        assertThrows(
                IllegalStateException.class,
                () -> GrugControlClient.dropInventoryOnServer(0, 0, 0));
        assertThrows(
                IllegalStateException.class,
                () -> GrugControlClient.setItemInSlotOnServer(0, 0, 0, 0, "minecraft:stone", 1));

        loop.client.beginRun();
        loop.toServer.clear();
        GrugControlClient.dropInventoryOnServer(3, 64, -2);
        GrugControlClient.setItemInSlotOnServer(3, 64, -2, 7, "minecraft:stone", 4);
        GrugControlWire.Message clientDrop = GrugControlWire.decode(loop.toServer.get(0));
        GrugControlWire.Message clientSlot = GrugControlWire.decode(loop.toServer.get(1));
        assertEquals(GrugControlWire.DROP_INVENTORY_REQUEST, clientDrop.type);
        assertEquals(
                List.of(3.0, 64.0, -2.0),
                List.of(clientDrop.volume, clientDrop.pitch, clientDrop.third));
        assertEquals(GrugControlWire.SET_ITEM_IN_SLOT_REQUEST, clientSlot.type);
        assertEquals(
                List.of(3.0, 64.0, -2.0),
                List.of(clientSlot.volume, clientSlot.pitch, clientSlot.third));
        assertEquals("minecraft:stone", clientSlot.text);
        assertEquals(7.0, clientSlot.fourth, 0.0);
        assertEquals(4.0, clientSlot.fifth, 0.0);
        loop.client.endRun();
    }

    @Test
    void aRefusedInventoryChangeIsToldToTheSenderTheWayARefusedGiveIs() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        ModLoaderAdapter adapter =
                playerGiveAdapter(
                        new Object(), new ArrayList<>(), java.util.Set.of("player of alice"));
        loop.server.onMessage("alice", GrugControlWire.runStart());
        withAdapter(adapter, loop::runTasks);
        assertEquals("alice", loop.server.starter());

        loop.refusal = "You can only change a block entity within 8 blocks of yourself.";
        loop.server.onMessage("alice", GrugControlWire.dropInventoryRequest(3, 64, -2));
        loop.server.onMessage(
                "alice", GrugControlWire.setItemInSlotRequest(3, 64, -2, 7, 4, "minecraft:stone"));
        withAdapter(adapter, loop.server::applyClientWork);

        assertEquals(
                List.of(
                        "drop player of alice 3.0,64.0,-2.0",
                        "slot player of alice 3.0,64.0,-2.0 7.0 minecraft:stonex4"),
                loop.given,
                "both changes reached the server with what the client named");
        assertEquals(
                List.of("alice: " + loop.refusal, "alice: " + loop.refusal),
                loop.told,
                "each refusal is shown to the player who asked");
    }

    @Test
    void aGiveQueuedAsATestEndedIsDroppedWhenTheRunnerResetsBetweenTests() {
        // The drain that follows a give can be the next test's first one, which runs after the
        // runner reset the state that test starts from. The reset drops the queue, so the item the
        // last test left in flight cannot become the next test's starting inventory (#1144).
        Loopback loop = wireCalls(1000, new ScreenCalls());
        loop.server.onMessage(PLAYER, GrugControlWire.runStart());
        loop.server.onMessage(PLAYER, GrugControlWire.giveRequest("minecraft:stone", 64));
        loop.server.forgetQueuedGives();
        loop.server.applyClientWork();
        assertTrue(loop.given.isEmpty());
    }

    /**
     * The give queue with an {@code add} that holds the network thread inside it, so a test can run
     * a drain in the window between a give joining the queue and the flag that pays for a drain
     * being marked. The order of those two is what keeps a drain from taking the mark and finding
     * no give.
     */
    private static final class HeldAddQueue extends ConcurrentLinkedQueue<Object> {
        final CountDownLatch adding;
        final CountDownLatch release = new CountDownLatch(1);

        HeldAddQueue(int writers) {
            adding = new CountDownLatch(writers);
        }

        @Override
        public boolean add(Object give) {
            adding.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("the test never released the queue");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("interrupted while held inside the queue", e);
            }
            return super.add(give);
        }
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void aDrainThatRunsWhileAGiveArrivesStillAppliesItInOneCall() throws Exception {
        // A give joins the queue before it marks the drain, which is load-bearing: a drain that
        // reads the flag has to find the give, or it takes the mark and applies nothing, and the
        // give waits for an unrelated call to mark the flag again. The writers here are held inside
        // the queue's add, so every one of them is between the two while the drain runs. One drain
        // after they finish then has to apply all of them (#1288).
        HeldAddQueue queue = new HeldAddQueue(3);
        Loopback loop = new Loopback();
        loop.server = new GrugControlServer(loop, 1000, queue);
        loop.server.onMessage(PLAYER, GrugControlWire.runStart());

        String[] items = {"minecraft:stone", "minecraft:dirt", "minecraft:sand"};
        List<Thread> writers = new ArrayList<>();
        for (String item : items) {
            Thread writer =
                    new Thread(
                            () ->
                                    loop.server.onMessage(
                                            PLAYER, GrugControlWire.giveRequest(item, 1)));
            writers.add(writer);
            writer.start();
        }
        assertTrue(queue.adding.await(10, TimeUnit.SECONDS), "every writer reached the queue");

        // The drain a loader runs between two ticks, while the clients are still in the queue. No
        // give is in it yet, so this call must not pay one.
        loop.server.applyClientWork();
        assertEquals(0, loop.drained, "a drain is not paid before a give can be in the queue");
        assertTrue(loop.given.isEmpty(), "a give is not applied before it joins the queue");

        queue.release.countDown();
        for (Thread writer : writers) {
            writer.join();
        }

        // One call now has to apply every give that arrived.
        loop.server.applyClientWork();
        assertEquals(3, loop.given.size(), "one drain applies every queued give: " + loop.given);
        for (String item : items) {
            assertTrue(loop.given.contains(item + "x1"), item + " was applied: " + loop.given);
        }
    }

    @Test
    void anUnattributableGiveDoesNotFailTheCallInFlight() {
        // Nothing waits on a give, so one nobody can be held to is dropped. Failing the capture
        // already waiting for it would blame that capture for a message it never sent (#1288).
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        try {
            ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", png);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        Loopback sender =
                new Loopback() {
                    @Override
                    public boolean sendToStarter(Object starter, byte[] message) {
                        server.onMessage(null, GrugControlWire.giveRequest("minecraft:stone", 1));
                        for (byte[] answer : GrugControlWire.answerChunks(1, png.toByteArray())) {
                            server.onMessage(PLAYER, answer);
                        }
                        return true;
                    }
                };
        GrugControlServer server = new GrugControlServer(sender, 1000);
        sender.server = server;
        server.onMessage(PLAYER, GrugControlWire.runStart());

        BufferedImage captured = captureOrFail(server, 0, 0, 10, 10);
        assertEquals(10, captured.getWidth());
        assertTrue(sender.given.isEmpty(), "an unattributable give applies nothing");
    }

    @Test
    void aForwardedGiveMovesTheRevisionSoARememberedSettleAnswerCannotOutliveIt() throws Exception {
        Settled settled = new Settled();
        List<String> given = new ArrayList<>();
        ModLoaderAdapter adapter = giveAdapter(new Object(), given);
        Loopback loop =
                new Loopback() {
                    @Override
                    public void applyGive(String item, int count) {
                        GrugGiveCalls.giveOnServer(adapter, item, count);
                    }
                };
        loop.server = new GrugControlServer(loop, 1000);
        loop.client = new GrugControlClient(loop, solid(0), settled, -1, -1);
        loop.client.beginRun();
        settled.settled = true;

        // The world settles at this revision and the answer is remembered, so a poll reuses it.
        assertFalse(loop.server.worldSettled());
        assertTrue(loop.server.worldSettled());
        int asked = loop.toClient.size();
        assertTrue(loop.server.worldSettled());
        assertEquals(asked, loop.toClient.size(), "the answer holds while the world does not move");

        // The overlay's click names a give, and the drain applies it to the server's player. That
        // changed inventory is what the client has yet to draw, so the remembered answer is stale.
        loop.server.onMessage(PLAYER, GrugControlWire.giveRequest("grug:test", 1));
        loop.server.applyClientWork();
        assertEquals(1, given.size());
        settled.settled = false;
        assertFalse(loop.server.worldSettled());
        assertEquals(asked + 1, loop.toClient.size(), "the stale answer is not reused");
    }

    /** An adapter a give reaches: one named item by index and the test player to give it to. */
    private static ModLoaderAdapter giveAdapter(Object item, List<String> given) {
        return (ModLoaderAdapter)
                java.lang.reflect.Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "testPlayer":
                                    return PLAYER;
                                case "itemCount":
                                    return 1;
                                case "itemByIndex":
                                    return (Integer) args[0] == 0 ? item : null;
                                case "itemName":
                                    return "grug:test";
                                case "giveItemCountToPlayer":
                                    given.add("give");
                                    return null;
                                default:
                                    throw new AssertionError(
                                            "a give does not ask " + method.getName());
                            }
                        });
    }

    @Test
    void aClientNamesAGiveToTheServerOnlyWhileItsRunIsActive() {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        assertFalse(GrugControlClient.runActiveHere());
        assertThrows(
                IllegalStateException.class, () -> GrugControlClient.giveToServer("grug:test", 1));
        assertTrue(loop.toServer.isEmpty());

        loop.client.beginRun();
        assertTrue(GrugControlClient.runActiveHere());
        GrugControlClient.giveToServer("grug:test", 1);
        assertEquals(
                GrugControlWire.GIVE_REQUEST,
                GrugControlWire.decode(loop.toServer.get(loop.toServer.size() - 1)).type);
        GrugControlWire.Message give =
                GrugControlWire.decode(loop.toServer.get(loop.toServer.size() - 1));
        assertEquals("grug:test", give.text);
        assertEquals(1, give.x1);

        loop.client.endRun();
        assertFalse(GrugControlClient.runActiveHere());
    }

    @Test
    void aForwardedScreenCallIsAskedOfTheClientAndAnswered() throws Exception {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();
        GrugScreenCalls.Forwarded forwarded =
                new GrugScreenCalls.Forwarded(
                        () -> loop.server,
                        message -> {
                            throw new AssertionError(message);
                        });

        assertTrue(forwarded.screenOpen());
        assertEquals(176.0, forwarded.read(GrugScreenCalls.GUI_WIDTH));
        assertTrue(forwarded.pressScreenKey(75, true, true, false));
        assertFalse(forwarded.scrollScreen(10, 20, -1));
        assertFalse(forwarded.clickScreen(12, 34, 0));
        forwarded.openInventory();
        // The other side of each answer, so both a taken and a left-alone call are asked.
        screens.open = false;
        assertFalse(forwarded.screenOpen());
        screens.keyTaken = false;
        assertFalse(forwarded.pressScreenKey(75, false, false, true));
        screens.keyTaken = true;
        assertTrue(forwarded.pressScreenKeyAltgr(64));
        screens.scrollTaken = true;
        assertTrue(forwarded.scrollScreen(10, 20, 1));
        screens.clickTaken = true;
        assertTrue(forwarded.clickScreen(12, 34, 1));
        forwarded.closeScreen();
        assertTrue(screens.closed);
        assertEquals(
                List.of(
                        "screenOpen",
                        // One geometry batch answers the read: the client makes all seven adapter
                        // reads once, in the order the answer carries them.
                        "read gui_left",
                        "read gui_top",
                        "read gui_width",
                        "read gui_height",
                        "read screen_width",
                        "read screen_height",
                        "read gui_terminal_rows",
                        "key 75 true true false",
                        "scroll 10.0 20.0 -1.0",
                        "click 12.0 34.0 0",
                        "openInventory",
                        "screenOpen",
                        "key 75 false false true",
                        "altgr 64",
                        "scroll 10.0 20.0 1.0",
                        "click 12.0 34.0 1",
                        "close"),
                screens.seen);
    }

    @Test
    void oneScreenGeometryBatchAnswersEveryReadUntilSomethingCanMoveTheScreen() throws Exception {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();
        GrugControlServer server = loop.server;
        int sentBefore = loop.toClient.size();

        // The seven reads are answered by one message, and every value is the one its own read
        // would have made.
        assertEquals(71.0, server.screenRead(GrugScreenCalls.GUI_LEFT));
        assertEquals(40.0, server.screenRead(GrugScreenCalls.GUI_TOP));
        assertEquals(176.0, server.screenRead(GrugScreenCalls.GUI_WIDTH));
        assertEquals(166.0, server.screenRead(GrugScreenCalls.GUI_HEIGHT));
        assertEquals(320.0, server.screenRead(GrugScreenCalls.SCREEN_WIDTH));

        assertEquals(sentBefore + 1, loop.toClient.size(), "seven reads, one round trip");
        assertEquals(
                GrugControlWire.CALL_SCREEN_GEOMETRY,
                GrugControlWire.decode(loop.toClient.get(sentBefore)).call);
        assertEquals(
                List.of(
                        "read gui_left",
                        "read gui_top",
                        "read gui_width",
                        "read gui_height",
                        "read screen_width",
                        "read screen_height",
                        "read gui_terminal_rows"),
                screens.seen);

        // The batch holds the seven reads, each in the place its read names, so a server can answer
        // any of them from the one answer it has.
        assertArrayEquals(
                new double[] {71, 40, 176, 166, 320, 240, 3},
                GrugScreenCalls.geometry(screens::screenRead));

        // Nothing moved, so the next read costs no message at all.
        assertEquals(176.0, server.screenRead(GrugScreenCalls.GUI_WIDTH));
        assertEquals(sentBefore + 1, loop.toClient.size());
    }

    @Test
    void everyCallThatCanMoveTheScreenMakesTheNextReadAskAgain() throws Exception {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();
        GrugControlServer server = loop.server;

        // Each call that can move or replace the screen drops the batch before it sends, so the
        // read after it asks the client again and the read after that one does not.
        server.pressScreenKey(75, true, false, false);
        assertReasked(server, loop);
        server.scrollScreen(10, 20, 1);
        assertReasked(server, loop);
        server.clickScreen(12, 34, 0);
        assertReasked(server, loop);
        server.openInventory();
        assertReasked(server, loop);
        server.closeScreen();
        assertReasked(server, loop);

        // A world change can open or close the screen: bending a block opens its menu, and
        // removing a container's block closes one, so the next read asks again. This is also what
        // drops the answer at each test's start, because the runner rebuilds the room there.
        GrugWorldRevision.bump();
        assertReasked(server, loop);

        // The client that answered is gone when its run ends, so a later starter's screen is never
        // this one's.
        server.endRun();
        loop.client.beginRun();
        assertReasked(server, loop);

        // A screen that opened or closed since the last ask drops it, so a test that waits for the
        // screen it just opened cannot read the one before it.
        screens.open = true;
        assertTrue(server.screenOpen());
        assertReasked(server, loop);

        // A screen replaced by another one while the panel stayed open is a different screen, so
        // the measurements of the one that is gone cannot answer a read of the one that is up
        // (#1289).
        screens.identity = 8;
        assertTrue(server.screenOpen());
        assertReasked(server, loop);

        screens.open = false;
        assertFalse(server.screenOpen());
        assertReasked(server, loop);

        // A screen that is still there after a second ask changes nothing, so the answer stands.
        assertFalse(server.screenOpen());
        int stable = loop.toClient.size();
        assertEquals(176.0, server.screenRead(GrugScreenCalls.GUI_WIDTH));
        assertEquals(stable, loop.toClient.size(), "an unchanged screen keeps its answer");
    }

    /** A read after a screen change asks the client once, and the read after that one does not. */
    private static void assertReasked(GrugControlServer server, Loopback loop) throws Exception {
        int before = loop.toClient.size();
        assertEquals(176.0, server.screenRead(GrugScreenCalls.GUI_WIDTH));
        assertEquals(before + 1, loop.toClient.size(), "a read after a screen change asks again");
        assertEquals(176.0, server.screenRead(GrugScreenCalls.GUI_WIDTH));
        assertEquals(before + 1, loop.toClient.size(), "the answer is remembered");
    }

    @Test
    void aBatchIsOnlyRememberedWhileTheClientItWasAskedOfIsStillTheStarter() throws Exception {
        // A batch answer describes the screen of the client it was asked of, and that client is the
        // one that started the run. onDisconnect clears the cache from the network thread while a
        // batch can be in flight, so the answer may only be remembered while that same client is
        // still the starter: storing after it returned would put a gone client's screen back
        // (#1289). Both orders the two can reach the store in are here, and each is followed by a
        // read that would answer from the batch if it had been kept.
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();
        double[] values = {71, 40, 176, 166, 320};

        assertFalse(loop.server.rememberGeometry(null, values, GrugWorldRevision.current(), 0));
        assertFalse(
                loop.server.rememberGeometry(new Object(), values, GrugWorldRevision.current(), 0));
        assertReasked(loop.server, loop);

        assertTrue(loop.server.rememberGeometry(PLAYER, values, GrugWorldRevision.current(), 0));
        int sent = loop.toClient.size();
        assertEquals(71.0, loop.server.screenRead(GrugScreenCalls.GUI_LEFT));
        assertEquals(sent, loop.toClient.size(), "a batch the starter answered is kept");

        // The batch the client answered is dropped when it leaves, so a later starter's first read
        // asks its own client rather than answering the one that is gone.
        loop.server.onDisconnect(PLAYER);
        loop.client.beginRun();
        assertReasked(loop.server, loop);
    }

    @Test
    void aScreenOpenAnswerThatIsNotAScreenIdentityFailsTheCall() {
        List<byte[]> sent = java.util.Collections.synchronizedList(new ArrayList<>());
        GrugControlServer.Link link =
                new GrugControlServer.Link() {
                    @Override
                    public boolean sendToStarter(Object starter, byte[] message) {
                        sent.add(message);
                        return true;
                    }

                    @Override
                    public void flushWorld() {}

                    @Override
                    public void applyClientWork() {}

                    @Override
                    public boolean mayStartRun(Object sender) {
                        return true;
                    }
                };
        // The identity is a finite, whole, non-negative number, and 0 says no screen is open.
        // Each answer below breaks exactly one rule (it is negative, it is not whole, it is not
        // finite), so each check has its own case, and the call fails rather than remember a
        // number that may differ on the next ask (#1289).
        double[] answers = {-1, 0.5, Double.POSITIVE_INFINITY};
        String[] brokenRule = {"a negative", "a fractional", "an infinite"};
        for (int i = 0; i < answers.length; i++) {
            double answer = answers[i];
            String rule = brokenRule[i];
            GrugControlServer server = new GrugControlServer(link, 5000);
            server.onMessage(PLAYER, GrugControlWire.runStart());
            int before = sent.size();
            Thread answerer =
                    new Thread(
                            () -> {
                                awaitSent(sent, before + 1);
                                long id = GrugControlWire.decode(sent.get(sent.size() - 1)).id;
                                server.onMessage(PLAYER, GrugControlWire.answerNumber(id, answer));
                            });
            answerer.start();
            GrugControlServer.ControlException refused =
                    assertThrows(GrugControlServer.ControlException.class, server::screenOpen);
            assertTrue(
                    refused.getMessage().contains("not the identity of a screen"),
                    rule + " answer: " + refused.getMessage());
        }
    }

    @Test
    void aForwardedCameraReadIsAskedOfTheJoinedClientAndAnswered() {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();
        GrugTestCamera.Forwarded camera =
                new GrugTestCamera.Forwarded(
                        () -> loop.server,
                        message -> {
                            throw new AssertionError(message);
                        });

        assertEquals(new Vec3(70.62, 70.62, 70.62), camera.camera());
        assertEquals(List.of("camera 0", "camera 1", "camera 2"), screens.seen);

        // An axis the wire does not carry never leaves the server.
        GrugControlServer.clearFailure();
        assertThrows(GrugControlServer.ControlException.class, () -> loop.server.camera(3));
        assertTrue(GrugControlServer.failed());

        // A server nobody started a run on has no camera to ask for, and says so.
        List<String> failed = new ArrayList<>();
        Loopback none = wireCalls(1000, screens);
        GrugTestCamera.Forwarded withoutStarter =
                new GrugTestCamera.Forwarded(() -> none.server, failed::add);
        assertNull(withoutStarter.camera());
        assertEquals(1, failed.size());
        assertTrue(failed.get(0).contains("No client has started a run"), failed.get(0));
    }

    @Test
    void aForwardedSavedNumberIsAskedOfTheJoinedClientAndAnswered() {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();
        GrugClientSavedNumbers.Forwarded forwarded =
                new GrugClientSavedNumbers.Forwarded(
                        () -> loop.server,
                        message -> {
                            throw new AssertionError(message);
                        });

        assertEquals(5.0, forwarded.savedNumber(10, 64, 20, "frame_marker"));
        assertEquals(List.of("savedNumber 10.0 64.0 20.0 frame_marker"), screens.seen);

        // A name the wire cannot carry, or a position that is not one, never leaves the server.
        GrugControlServer.clearFailure();
        assertThrows(
                GrugControlServer.ControlException.class,
                () ->
                        loop.server.savedNumber(
                                10, 64, 20, "a".repeat(GrugControlWire.MAX_NAME + 1)));
        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.savedNumber(10, Double.NaN, 20, "frame_marker"));
        assertTrue(GrugControlServer.failed());

        // A read the client cannot answer is reported as the host function's error, not as a 0
        // that a test would take for a number the client holds.
        List<String> failed = new ArrayList<>();
        ScreenCalls broken = new ScreenCalls();
        broken.savedFails = true;
        Loopback failing = wireCalls(1000, broken);
        failing.client.beginRun();
        GrugClientSavedNumbers.Forwarded reports =
                new GrugClientSavedNumbers.Forwarded(() -> failing.server, failed::add);
        assertEquals(0.0, reports.savedNumber(10, 64, 20, "frame_marker"));
        assertEquals(1, failed.size());
        assertTrue(failed.get(0).contains("TestTickContext.client_saved_number"), failed.get(0));
        GrugControlServer.clearFailure();

        // A server nobody started a run on has no client to ask, and says so.
        List<String> noRun = new ArrayList<>();
        Loopback none = wireCalls(1000, screens);
        GrugClientSavedNumbers.Forwarded withoutStarter =
                new GrugClientSavedNumbers.Forwarded(() -> none.server, noRun::add);
        assertEquals(0.0, withoutStarter.savedNumber(10, 64, 20, "frame_marker"));
        assertEquals(1, noRun.size());
        assertTrue(noRun.get(0).contains("No client has started a run"), noRun.get(0));
    }

    @Test
    void aForwardedClientLightIsAskedOfTheJoinedClientAndAnswered()
            throws GrugControlServer.ControlException {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();

        assertEquals(12.0, loop.server.clientLightFingerprint(10, 68, 20));
        assertEquals(List.of("clientLightFingerprint 10.0 68.0 20.0"), screens.seen);

        // A position the wire cannot carry never leaves the server.
        GrugControlServer.clearFailure();
        assertThrows(
                GrugControlServer.ControlException.class,
                () -> loop.server.clientLightFingerprint(10, Double.NaN, 20));
        assertTrue(GrugControlServer.failed());
        GrugControlServer.clearFailure();
    }

    @Test
    void aForwardedLightCompareSeparatesAMatchingSectionFromNeverSentAndCannotVerify() {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();
        GrugClientLight.Forwarded light =
                new GrugClientLight.Forwarded(
                        () -> loop.server,
                        message -> {
                            throw new AssertionError(message);
                        });

        // The client holds the section the server asked about, so the copies agree. The ask names
        // the caller's own position rather than a section that happens to hold the same light, so
        // a forward that sent the wrong one would still be caught.
        assertTrue(light.lightApplied(10, 68, 20, 12));
        assertEquals(List.of("clientLightFingerprint 10.0 68.0 20.0"), screens.seen);
        // A different section is not applied yet, and the ask carries that position too.
        assertFalse(light.lightApplied(11, 69, 21, 13));
        assertEquals(
                List.of(
                        "clientLightFingerprint 10.0 68.0 20.0",
                        "clientLightFingerprint 11.0 69.0 21.0"),
                screens.seen);

        // -1 is the client saying it cannot verify its copy, which a loader whose client cannot
        // reproduce the server's light answers; the wait must not block on it forever.
        screens.light = GrugClientLight.CANNOT_VERIFY;
        assertTrue(light.lightApplied(12, 70, 22, 12));
        // -2 is a section the client was never sent, which cannot hold the world's light even when
        // the world's own section is empty and both copies would otherwise agree on 0.
        screens.light = GrugClientLight.NOT_RECEIVED;
        assertFalse(light.lightApplied(12, 70, 22, 0));
        assertEquals(
                List.of(
                        "clientLightFingerprint 10.0 68.0 20.0",
                        "clientLightFingerprint 11.0 69.0 21.0",
                        "clientLightFingerprint 12.0 70.0 22.0",
                        "clientLightFingerprint 12.0 70.0 22.0"),
                screens.seen);

        // An ask that cannot be answered is reported as the host function's error and treated as
        // applied, as the other forwarded reads do.
        List<String> failed = new ArrayList<>();
        Loopback none = wireCalls(1000, screens);
        GrugClientLight.Forwarded withoutStarter =
                new GrugClientLight.Forwarded(() -> none.server, failed::add);
        assertTrue(withoutStarter.lightApplied(10, 68, 20, 12));
        assertEquals(1, failed.size());
        assertTrue(failed.get(0).contains("TestTickContext.light_applied"), failed.get(0));
    }

    @Test
    void aCaptureWithoutAnEyeToDrawFromIsAnError() {
        Loopback loop = wire(1000, -1, solid(0));
        loop.client.beginRun();

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.capture(null, 0, 0, 10, 10));

        assertTrue(e.getMessage().contains("no test camera"), e.getMessage());
    }

    @Test
    void theWireRefusesACaptureWhoseEyeIsNotAPosition() {
        byte[] nan =
                java.nio.ByteBuffer.allocate(1 + 8 + 16 + 24)
                        .put(GrugControlWire.CAPTURE_REQUEST)
                        .putLong(1)
                        .putInt(0)
                        .putInt(0)
                        .putInt(10)
                        .putInt(10)
                        .putDouble(0.5)
                        .putDouble(Double.NaN)
                        .putDouble(0.5)
                        .array();
        assertThrows(IllegalArgumentException.class, () -> GrugControlWire.decode(nan));
    }

    @Test
    void onlyACallThatCanSendAPacketAsksTheLoaderToDrainTheConnection() throws Exception {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();
        GrugControlServer server = loop.server;

        // A read leaves the client nothing to send, so it costs no drain.
        server.screenOpen();
        server.screenRead(GrugScreenCalls.GUI_WIDTH);
        server.applyClientWork();
        assertEquals(0, loop.drained);

        // Each of the five calls that can send a packet marks the work once, and one drain clears
        // the mark for all of them.
        server.clickScreen(12, 34, 0);
        server.pressScreenKey(75, true, false, false);
        server.scrollScreen(10, 20, 1);
        server.closeScreen();
        server.openInventory();
        assertEquals(0, loop.drained);
        server.applyClientWork();
        assertEquals(1, loop.drained);

        // A drain with nothing new to apply does not touch the connection again.
        server.applyClientWork();
        server.applyClientWork();
        assertEquals(1, loop.drained);

        // A call that fails still marks the work: the client may have sent a packet before it
        // answered with the error.
        loop.client.endRun();
        assertThrows(GrugControlServer.ControlException.class, () -> server.clickScreen(1, 2, 0));
        server.applyClientWork();
        assertEquals(2, loop.drained);
    }

    @Test
    void aClickBarrierIsLeftToTheGameThreadSoItFollowsTheClickPacket() {
        // The barrier is the one message that must be read where the game's own click packet is
        // handled, so a loader's onRead has to leave it to the game thread rather than take it on
        // the connection's reader thread (#1393).
        assertFalse(GrugControlWire.handledOnRead(GrugControlWire.CLICK_WRITTEN));
        Loopback loop = wireCalls(1000, new ScreenCalls());
        assertFalse(loop.server.onRead(PLAYER, GrugControlWire.clickWritten()));

        // It carries nothing and is not an answer: a connection that read it hands the game thread
        // the barrier that says the click packet in front of it was handled.
        GrugControlWire.Message decoded = GrugControlWire.decode(GrugControlWire.clickWritten());
        assertEquals(GrugControlWire.CLICK_WRITTEN, decoded.type);
        assertFalse(GrugControlWire.isAnswer(GrugControlWire.CLICK_WRITTEN));
    }

    @Test
    void aClickDrainsPastTheBoundOfOnePassUntilTheBarrierBehindItIsHandled() throws Exception {
        // 300 packets the client wrote before the press, more than the 101 one pass of a1's own
        // connection tick handles, so the click packet and its barrier sit behind the bound of a
        // single drain. Without the loop the click would be handled after the next tick asserted.
        BoundedClickLink link = new BoundedClickLink(101, 300);
        link.client.beginRun();

        link.server.clickScreen(12, 34, 0);
        // The call returned with the barrier still queued, so nothing has applied the click yet.
        assertEquals(0, link.clicksApplied);
        assertFalse(link.barrierHandled);

        link.server.applyClientWork();

        // Three passes: 101 + 101 + the 98 ahead, the click and the barrier. The barrier can only
        // be reached after the click packet in front of it, so this is the click being applied
        // before the drain returns.
        assertEquals(3, link.drains);
        assertEquals(1, link.clicksApplied);
        assertTrue(link.barrierHandled);
        assertNull(GrugErrors.takeHostFunctionException());
    }

    @Test
    void twoClicksInOneTickDrainUntilBothBarriersAreHandled() throws Exception {
        // Two clicks in one tick are two click packets on the wire with a barrier behind each, so a
        // drain that ends at the first barrier leaves the second click's packet for the game's own
        // next tick, after the test has read the menu (#1774). The pass handles exactly one click
        // and its barrier, so it ends on that boundary: a single flag would end the drain here with
        // one click applied.
        BoundedClickLink link = new BoundedClickLink(2, 0);
        link.client.beginRun();

        link.server.clickScreen(12, 34, 0);
        link.server.clickScreen(12, 34, 0);
        assertEquals(0, link.clicksApplied);
        assertFalse(link.barrierHandled);

        link.server.applyClientWork();

        // The first pass took the first click and its barrier, which left the second still owed.
        assertEquals(2, link.drains);
        assertEquals(2, link.clicksApplied);
        assertTrue(link.barrierHandled);
        assertNull(GrugErrors.takeHostFunctionException());
    }

    @Test
    void aBarrierThatNeverArrivesIsReportedRatherThanLeftForTheNextTickToBlameTheClick()
            throws Exception {
        BoundedClickLink link = new BoundedClickLink(101, 0);
        link.client.beginRun();
        link.dropBarrier = true;
        GrugErrors.takeHostFunctionException();

        link.server.clickScreen(12, 34, 0);
        link.server.applyClientWork();

        // The drain paid its whole cap, applied the click packet, and never saw the barrier. That
        // is the ordering guarantee broken, which the runner reports as the test's error instead of
        // letting its next tick read a slot the click never filled.
        assertEquals(GrugControlServer.MAX_CLICK_DRAIN_PASSES, link.drains);
        assertEquals(1, link.clicksApplied);
        assertFalse(link.barrierHandled);
        String reported = GrugErrors.takeHostFunctionException();
        assertNotNull(reported);
        assertTrue(reported.contains("did not reach the server"), reported);
        assertTrue(reported.contains("#1393"), reported);

        // The report clears the mark, so a later drain does not report the same loss twice.
        link.server.applyClientWork();
        assertEquals(GrugControlServer.MAX_CLICK_DRAIN_PASSES, link.drains);
        assertNull(GrugErrors.takeHostFunctionException());
    }

    @Test
    void anUnknownCallIsAnsweredAsAnErrorRatherThanClosingTheScreen() {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        GrugControlWire.Message unknown =
                new GrugControlWire.Message(
                        GrugControlWire.CALL_REQUEST,
                        7,
                        new int[] {0, 0, 0, 0},
                        0,
                        0,
                        new byte[0],
                        "ui.button.click",
                        (byte) (GrugControlWire.CALL_INVENTORY_COUNT + 1),
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        (byte) 0,
                        0,
                        null);

        loop.client.perform(unknown);

        assertFalse(screens.closed, "an unknown call must not close the client's screen");
        assertEquals(1, loop.toServer.size());
        GrugControlWire.Message answer = GrugControlWire.decode(loop.toServer.get(0));
        assertEquals(GrugControlWire.ANSWER_ERROR, answer.type);
        assertEquals(7, answer.id);
        assertTrue(
                answer.text.contains("unknown call " + (GrugControlWire.CALL_INVENTORY_COUNT + 1)),
                answer.text);
    }

    @Test
    void aClientStillAnswersASingleScreenReadItIsAsked() {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        GrugControlWire.Message read =
                new GrugControlWire.Message(
                        GrugControlWire.CALL_REQUEST,
                        4,
                        new int[] {0, 0, 0, 0},
                        0,
                        0,
                        new byte[0],
                        GrugScreenCalls.GUI_WIDTH,
                        GrugControlWire.CALL_SCREEN_READ,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        (byte) 0,
                        0,
                        null);

        // A server reads a whole screen in one batch (#1277), and the wire still carries a single
        // read: a client answers it with the one measurement it names.
        loop.client.perform(read);

        GrugControlWire.Message answer = GrugControlWire.decode(loop.toServer.get(0));
        assertEquals(GrugControlWire.ANSWER_NUMBER, answer.type);
        assertEquals(4, answer.id);
        assertEquals(176.0, answer.number);
        assertEquals(List.of("read gui_width"), screens.seen);
    }

    @Test
    void screenCallArgumentsThatCannotBeSentAreRefused() {
        ScreenCalls screens = new ScreenCalls();
        Loopback loop = wireCalls(1000, screens);
        loop.client.beginRun();
        GrugControlServer server = loop.server;
        GrugControlServer.clearFailure();

        GrugControlServer.ControlException key =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.pressScreenKey(-1, false, false, false));
        assertTrue(key.getMessage().contains("whole number from 0 up"), key.getMessage());

        GrugControlServer.ControlException x =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.scrollScreen(Double.NaN, 0, 0));
        assertTrue(x.getMessage().contains("position has to be finite"), x.getMessage());
        GrugControlServer.ControlException y =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.scrollScreen(0, Double.POSITIVE_INFINITY, 0));
        assertTrue(y.getMessage().contains("position has to be finite"), y.getMessage());
        GrugControlServer.ControlException delta =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.scrollScreen(0, 0, Double.NEGATIVE_INFINITY));
        assertTrue(delta.getMessage().contains("delta has to be finite"), delta.getMessage());

        GrugControlServer.ControlException named =
                assertThrows(
                        GrugControlServer.ControlException.class, () -> server.screenRead("bogus"));
        assertTrue(named.getMessage().contains("no screen read named bogus"), named.getMessage());
        GrugControlServer.ControlException unnamed =
                assertThrows(
                        GrugControlServer.ControlException.class, () -> server.screenRead(null));
        assertTrue(unnamed.getMessage().contains("has no name"), unnamed.getMessage());

        GrugControlServer.ControlException clickX =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.clickScreen(Double.NaN, 0, 0));
        assertTrue(clickX.getMessage().contains("position has to be finite"), clickX.getMessage());
        GrugControlServer.ControlException clickY =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.clickScreen(0, Double.POSITIVE_INFINITY, 0));
        assertTrue(clickY.getMessage().contains("position has to be finite"), clickY.getMessage());
        GrugControlServer.ControlException clickButton =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server.clickScreen(0, 0, 3));
        assertTrue(clickButton.getMessage().contains("0 to 2"), clickButton.getMessage());

        assertTrue(loop.toClient.isEmpty());
        assertTrue(GrugControlServer.failed());
    }

    @Test
    void aForwardedScreenPressButtonIsTheLeftRightOrMiddleOne() {
        assertNull(GrugControlServer.callProblem(GrugControlWire.CALL_CLICK_SCREEN, "", 1, 2, 0));
        assertNull(GrugControlServer.callProblem(GrugControlWire.CALL_CLICK_SCREEN, "", 1, 2, 1));
        assertNull(GrugControlServer.callProblem(GrugControlWire.CALL_CLICK_SCREEN, "", 1, 2, 2));
        assertTrue(
                GrugControlServer.callProblem(GrugControlWire.CALL_CLICK_SCREEN, "", 1, 2, 3)
                        .contains("0 to 2"));
        assertTrue(
                GrugControlServer.callProblem(GrugControlWire.CALL_CLICK_SCREEN, "", 1, 2, -1)
                        .contains("0 to 2"));
        assertTrue(
                GrugControlServer.callProblem(GrugControlWire.CALL_CLICK_SCREEN, "", 1, 2, 256)
                        .contains("0 to 2"));
    }

    @Test
    void aCloseScreenAnswerThatIsNotTheAckFailsTheCall() {
        GrugControlServer[] server = new GrugControlServer[1];
        GrugControlServer.Link link =
                new GrugControlServer.Link() {
                    @Override
                    public boolean sendToStarter(Object starter, byte[] message) {
                        long id = GrugControlWire.decode(message).id;
                        server[0].onMessage(PLAYER, GrugControlWire.answerValue(id, (byte) 0));
                        return true;
                    }

                    @Override
                    public void flushWorld() {}

                    @Override
                    public void applyClientWork() {}

                    @Override
                    public boolean mayStartRun(Object sender) {
                        return true;
                    }
                };
        server[0] = new GrugControlServer(link, 1000);
        server[0].onMessage(PLAYER, GrugControlWire.runStart());
        GrugControlServer.clearFailure();

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class, () -> server[0].closeScreen());

        assertTrue(e.getMessage().contains("not the ack 1"), e.getMessage());
        assertTrue(GrugControlServer.failed());

        GrugControlServer.ControlException open =
                assertThrows(
                        GrugControlServer.ControlException.class, () -> server[0].openInventory());
        assertTrue(open.getMessage().contains("not the ack 1"), open.getMessage());
        assertTrue(GrugControlServer.failed());
    }

    @Test
    void aClientRefusesWhatTheHostFunctionWouldAndAnAdapterThatThrowsIsAnError() {
        Loopback loop =
                wireCalls(
                        1000,
                        new GrugControlClient.Caller() {
                            @Override
                            public boolean hasSound(String path) {
                                throw new IllegalStateException("no sound engine");
                            }

                            @Override
                            public void playUiSound(String path, double volume, double pitch) {
                                throw new AssertionError("a refused call must not be performed");
                            }

                            @Override
                            public boolean holdsBlocks(GrugBlockRegion.Expected expected) {
                                return true;
                            }

                            @Override
                            public boolean isWorldSettled() {
                                throw new AssertionError("no settle ask was expected");
                            }

                            @Override
                            public void forgetSettledFrames() {
                                throw new AssertionError("no settle ask was expected");
                            }

                            @Override
                            public long screenIdentity() {
                                throw new AssertionError("no screen call was expected");
                            }

                            @Override
                            public double screenRead(String read) {
                                throw new AssertionError("no screen call was expected");
                            }

                            @Override
                            public boolean pressScreenKey(
                                    int key, boolean ctrl, boolean shift, boolean release) {
                                throw new AssertionError("no screen call was expected");
                            }

                            @Override
                            public boolean pressScreenKeyAltgr(int key) {
                                throw new AssertionError("no screen call was expected");
                            }

                            @Override
                            public boolean scrollScreen(double x, double y, double delta) {
                                throw new AssertionError("no screen call was expected");
                            }

                            @Override
                            public void closeScreen() {
                                throw new AssertionError("no screen call was expected");
                            }

                            @Override
                            public double savedNumber(double x, double y, double z, String name) {
                                throw new AssertionError("no saved-number call was expected");
                            }

                            @Override
                            public boolean clientBlockEntityPresent(double x, double y, double z) {
                                throw new AssertionError(
                                        "no client block entity call was expected");
                            }

                            @Override
                            public long clientLightFingerprint(double x, double y, double z) {
                                throw new AssertionError("no light call was expected");
                            }

                            @Override
                            public double camera(int axis) {
                                throw new AssertionError("no camera call was expected");
                            }

                            @Override
                            public boolean clickScreen(double x, double y, int button) {
                                throw new AssertionError("no screen call was expected");
                            }

                            @Override
                            public void openInventory() {
                                throw new AssertionError("no screen call was expected");
                            }

                            @Override
                            public boolean overlaySupported() {
                                throw new AssertionError("no overlay call was expected");
                            }

                            @Override
                            public boolean overlayDrawn(String mod) {
                                throw new AssertionError("no overlay call was expected");
                            }

                            @Override
                            public boolean overlayFirstFrameCleared(String mod) {
                                throw new AssertionError("no overlay call was expected");
                            }

                            @Override
                            public boolean worldOverlaySupported() {
                                throw new AssertionError("no overlay call was expected");
                            }

                            @Override
                            public boolean worldOverlayDrawn(String mod) {
                                throw new AssertionError("no overlay call was expected");
                            }

                            @Override
                            public void pressWorldKey(String mod, int key, boolean ctrl) {
                                throw new AssertionError("no overlay call was expected");
                            }

                            @Override
                            public boolean miningCrack(double x, double y, double z) {
                                throw new AssertionError("no call was expected");
                            }

                            @Override
                            public void modFileState(String path, int stateIndex) {
                                throw new AssertionError("no call was expected");
                            }

                            @Override
                            public boolean normalization(int operation) {
                                throw new AssertionError("no call was expected");
                            }

                            @Override
                            public double inventoryCount(String itemName) {
                                return 0;
                            }

                            @Override
                            public double reloadCount(String path, boolean loaderReloads) {
                                throw new AssertionError("no call was expected");
                            }

                            @Override
                            public boolean blockSelectionContains(
                                    double x,
                                    double y,
                                    double z,
                                    double pointX,
                                    double pointY,
                                    double pointZ) {
                                throw new AssertionError("no call was expected");
                            }
                        });
        loop.client.beginRun();
        loop.toServer.clear();

        // A server that skipped its own checks still cannot make the client play this.
        for (byte[] bad :
                new byte[][] {
                    GrugControlWire.callRequest(
                            3,
                            GrugControlWire.CALL_PLAY_UI_SOUND,
                            "x",
                            Double.POSITIVE_INFINITY,
                            1,
                            0),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_PLAY_UI_SOUND, "x", 2, 1, 0),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_PLAY_UI_SOUND, "x", 1, 0.1, 0),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_HAS_SOUND, "Bad Name", 0, 0, 0),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_PRESS_SCREEN_KEY, "", 75, 2, 0),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_PRESS_SCREEN_KEY, "", 75, 0, 2),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_PRESS_SCREEN_KEY, "", 75, 0, 0, 2, 0, 0),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_PRESS_SCREEN_KEY, "", 75.5, 0, 0),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_PRESS_SCREEN_KEY, "", -1, 0, 0),
                    GrugControlWire.callRequest(
                            3,
                            GrugControlWire.CALL_PRESS_SCREEN_KEY,
                            "",
                            Double.POSITIVE_INFINITY,
                            0,
                            0),
                    GrugControlWire.callRequest(
                            3,
                            GrugControlWire.CALL_SCROLL_SCREEN,
                            "",
                            Double.POSITIVE_INFINITY,
                            0,
                            0),
                    GrugControlWire.callRequest(
                            3,
                            GrugControlWire.CALL_SCROLL_SCREEN,
                            "",
                            0,
                            Double.POSITIVE_INFINITY,
                            0),
                    GrugControlWire.callRequest(
                            3,
                            GrugControlWire.CALL_SCROLL_SCREEN,
                            "",
                            0,
                            0,
                            Double.NEGATIVE_INFINITY),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_CLICK_SCREEN, "", Double.NaN, 0, 0),
                    GrugControlWire.callRequest(
                            3,
                            GrugControlWire.CALL_CLICK_SCREEN,
                            "",
                            0,
                            Double.POSITIVE_INFINITY,
                            0),
                    GrugControlWire.callRequest(
                            3,
                            GrugControlWire.CALL_CLICK_SCREEN,
                            "",
                            0,
                            0,
                            Double.POSITIVE_INFINITY),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_CLICK_SCREEN, "", 0, 0, 1.5),
                    GrugControlWire.callRequest(3, GrugControlWire.CALL_CLICK_SCREEN, "", 0, 0, -1),
                    GrugControlWire.callRequest(
                            3, GrugControlWire.CALL_SCREEN_READ, "bogus", 0, 0, 0)
                }) {
            loop.client.onMessage(bad);
            GrugControlWire.Message answer =
                    GrugControlWire.decode(loop.toServer.get(loop.toServer.size() - 1));
            assertEquals(GrugControlWire.ANSWER_ERROR, answer.type);
            assertTrue(answer.text.startsWith("refused: "), answer.text);
        }

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> loop.server.hasSound("random.click"));
        assertTrue(e.getMessage().contains("the client's call failed"), e.getMessage());
        assertTrue(e.getMessage().contains("no sound engine"), e.getMessage());
        assertTrue(GrugControlServer.failed());
    }

    @Test
    void anAnswerValueOutsideTheAgreedOnesFailsTheCall() {
        int[] reply = {0};
        GrugControlServer[] server = new GrugControlServer[1];
        GrugControlServer.Link link =
                new GrugControlServer.Link() {
                    @Override
                    public boolean sendToStarter(Object starter, byte[] message) {
                        long id = GrugControlWire.decode(message).id;
                        server[0].onMessage(
                                PLAYER, GrugControlWire.answerValue(id, (byte) reply[0]));
                        return true;
                    }

                    @Override
                    public void flushWorld() {}

                    @Override
                    public void applyClientWork() {}

                    @Override
                    public boolean mayStartRun(Object sender) {
                        return true;
                    }
                };
        server[0] = new GrugControlServer(link, 1000);
        server[0].onMessage(PLAYER, GrugControlWire.runStart());

        GrugControlServer.clearFailure();
        reply[0] = 1;
        try {
            assertTrue(server[0].hasSound("random.click"));
            server[0].playUiSound("random.click", 1, 1);
            reply[0] = 0;
            assertFalse(server[0].hasSound("random.click"));
        } catch (GrugControlServer.ControlException e) {
            throw new AssertionError(e);
        }
        assertFalse(GrugControlServer.failed());

        reply[0] = 2;
        GrugControlServer.ControlException has =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server[0].hasSound("random.click"));
        assertTrue(has.getMessage().contains("not 0 or 1"), has.getMessage());
        assertTrue(GrugControlServer.failed());

        GrugControlServer.clearFailure();
        reply[0] = 0;
        GrugControlServer.ControlException play =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server[0].playUiSound("random.click", 1, 1));
        assertTrue(play.getMessage().contains("not the ack 1"), play.getMessage());
    }

    @Test
    void aForwardedSettleAskIsAnsweredAndRememberedUntilTheWorldChanges() throws Exception {
        Settled settled = new Settled();
        Loopback loop = wireCalls(1000, settled);
        loop.client.beginRun();
        settled.settled = true;

        // A revision this client has not answered is never settled: it forgets the frames counted
        // so far, so the answer waits for frames drawn after the server flushed its changes.
        assertFalse(loop.server.worldSettled());
        assertTrue(loop.flushed);
        assertEquals(1, settled.forgotten);
        int asked = loop.toClient.size();

        // The same revision, now that the client has drawn: settled, and the ask went out once
        // more. Its changes were flushed by the first ask, so this one sends nothing again.
        loop.flushed = false;
        assertTrue(loop.server.worldSettled());
        assertEquals(asked + 1, loop.toClient.size());
        assertEquals(1, settled.forgotten);
        assertFalse(loop.flushed);

        // A settled answer holds for its revision, so a wait that polls does not freeze the world.
        loop.flushed = false;
        assertTrue(loop.server.worldSettled());
        assertEquals(asked + 1, loop.toClient.size());
        assertFalse(loop.flushed);

        // A change makes the remembered answer stale, and the client says so.
        GrugWorldRevision.bump();
        settled.settled = false;
        assertFalse(loop.server.worldSettled());
        assertEquals(2, settled.forgotten);
        assertTrue(loop.flushed);
        // An unsettled answer is not remembered as one, so the next ask is a fresh question, and
        // its revision's changes were already flushed.
        loop.flushed = false;
        assertFalse(loop.server.worldSettled());
        assertFalse(loop.flushed);
    }

    @Test
    void aScreenThatMovedAsksTheClientForTheWorldAgain() throws Exception {
        Settled settled = new Settled();
        Loopback loop = wireCalls(1000, settled);
        loop.client.beginRun();
        settled.settled = true;
        settled.screen = 41;

        // The client has drawn frames with the screen up, and the world has settled.
        assertTrue(loop.server.screenOpen());
        assertFalse(loop.server.worldSettled());
        assertTrue(loop.server.worldSettled());
        int asked = settled.askedSettled;

        // Neither the world nor the screen moved, so a poll is answered from the cache.
        assertTrue(loop.server.worldSettled());
        assertEquals(asked, settled.askedSettled);

        // Escape closed the screen. The world has not moved, but the remembered answer was given
        // for frames the screen was drawn over, which say nothing about the world behind it, so the
        // client is asked again and its answer is the new one (#2071).
        settled.screen = 0;
        settled.settled = false;
        assertFalse(loop.server.screenOpen());
        assertFalse(loop.server.worldSettled());
        assertEquals(asked + 1, settled.askedSettled);

        // The closed world has drawn now, and its answer is remembered for that screen.
        settled.settled = true;
        assertTrue(loop.server.worldSettled());
        assertEquals(asked + 2, settled.askedSettled);
        assertTrue(loop.server.worldSettled());
        assertEquals(asked + 2, settled.askedSettled);
    }

    @Test
    void aNewRunAsksTheClientAgainEvenAtTheSameRevision() throws Exception {
        Settled settled = new Settled();
        Loopback loop = wireCalls(1000, settled);
        loop.client.beginRun();
        settled.settled = true;
        assertFalse(loop.server.worldSettled());
        assertTrue(loop.server.worldSettled());
        assertTrue(loop.server.worldSettled());

        loop.server.endRun();
        loop.client.beginRun();
        settled.settled = true;
        assertFalse(loop.server.worldSettled());
    }

    @Test
    void aDisconnectForgetsTheAnswerSoALaterStarterIsAskedAgain() throws Exception {
        Settled settled = new Settled();
        Loopback loop = wireCalls(1000, settled);
        loop.client.beginRun();
        settled.settled = true;
        assertFalse(loop.server.worldSettled());
        assertTrue(loop.server.worldSettled());
        // The answer is remembered now, so the same revision is answered without a freeze.
        assertTrue(loop.server.worldSettled());

        // The player who started the run left, and a new run starts at the same revision.
        loop.server.onDisconnect(PLAYER);
        loop.client.beginRun();
        settled.settled = true;

        // The remembered answer belonged to the client that left, so it must not answer for this
        // one: the client is asked, and its first answer at a new run is unsettled.
        assertFalse(loop.server.worldSettled());
        assertEquals(2, settled.forgotten);
    }

    @Test
    void aSettleAskWithoutAStarterIsAnErrorAndNothingIsFrozen() {
        Loopback loop = wireCalls(1000, new Settled());

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class, () -> loop.server.worldSettled());

        assertTrue(e.getMessage().contains("No client has started a run"), e.getMessage());
        assertFalse(loop.flushed);
        assertTrue(loop.toClient.isEmpty());
    }

    @Test
    void aSettleAskAClientThatNeverStartedRefusesIsAnError() {
        // The server has a starter, as if a malicious client had sent the start for it, but this
        // client's own player did not start anything, so the answer is a refusal.
        Loopback loop = wireCalls(1000, new Settled());
        loop.server.onMessage(PLAYER, GrugControlWire.runStart());
        GrugControlServer.clearFailure();

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class, () -> loop.server.worldSettled());

        assertTrue(e.getMessage().contains("refused"), e.getMessage());
        assertTrue(GrugControlServer.failed());
    }

    @Test
    void aSettleAnswerOutsideTheAgreedOnesFailsTheCall() {
        GrugControlServer[] server = new GrugControlServer[1];
        GrugControlServer.Link link =
                new GrugControlServer.Link() {
                    @Override
                    public boolean sendToStarter(Object starter, byte[] message) {
                        long id = GrugControlWire.decode(message).id;
                        server[0].onMessage(PLAYER, GrugControlWire.answerValue(id, (byte) 3));
                        return true;
                    }

                    @Override
                    public void flushWorld() {}

                    @Override
                    public void applyClientWork() {}

                    @Override
                    public boolean mayStartRun(Object sender) {
                        return true;
                    }
                };
        server[0] = new GrugControlServer(link, 1000);
        server[0].onMessage(PLAYER, GrugControlWire.runStart());
        GrugControlServer.clearFailure();

        GrugControlServer.ControlException e =
                assertThrows(
                        GrugControlServer.ControlException.class,
                        () -> server[0].worldSettledState(""));

        assertTrue(e.getMessage().contains("not 0, 1 or 2"), e.getMessage());
        assertTrue(GrugControlServer.failed());
    }

    /** A server link of a loader that gives to whoever asks, which records what it was asked. */
    private static class PlayerGiveLink extends Loopback {
        final List<String> told = new ArrayList<>();
        final List<Object> scheduled = new ArrayList<>();
        final List<Runnable> tasks = new ArrayList<>();
        final List<Object> runStarts = new ArrayList<>();
        final List<String> order = new ArrayList<>();
        final List<Object> ended = new ArrayList<>();
        boolean playerPresent = true;

        @Override
        public boolean sendToStarter(Object starter, byte[] message) {
            if (message[0] == GrugControlWire.RUN_END) {
                ended.add(starter);
            }
            return true;
        }

        @Override
        public boolean givesToSender() {
            return true;
        }

        @Override
        public Object playerOfSender(Object sender) {
            return playerPresent ? "player of " + sender : null;
        }

        @Override
        public void tell(Object sender, String message) {
            told.add(sender + ": " + message);
        }

        @Override
        public void runOnServerThread(Runnable task) {
            tasks.add(task);
        }

        @Override
        public void onRunStarted(Object starter) {
            runStarts.add(starter);
            order.add("grant " + starter);
        }

        void runTasks() {
            List<Runnable> now = new ArrayList<>(tasks);
            tasks.clear();
            now.forEach(Runnable::run);
        }
    }

    /**
     * Runs {@code body} with the game's adapter set to {@code adapter}, and puts the old one back.
     */
    private static void withAdapter(ModLoaderAdapter adapter, Runnable body) throws Exception {
        java.lang.reflect.Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        Object before = field.get(null);
        field.set(null, adapter);
        try {
            body.run();
        } finally {
            field.set(null, before);
        }
    }

    /** An adapter whose only operator is {@code operators}, giving to the players it is shown. */
    private static ModLoaderAdapter playerGiveAdapter(
            Object item, List<String> given, java.util.Set<Object> operators) {
        return (ModLoaderAdapter)
                java.lang.reflect.Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "isOperator":
                                    return operators.contains(args[0]);
                                case "itemCount":
                                    return 1;
                                case "itemByIndex":
                                    return (Integer) args[0] == 0 ? item : null;
                                case "itemName":
                                    return "grug:test";
                                case "giveItemCountToPlayer":
                                    given.add(args[0] + " x" + args[2]);
                                    return null;
                                default:
                                    throw new AssertionError(
                                            "a give does not ask " + method.getName());
                            }
                        });
    }

    @Test
    void aPlayerWhoStartedNoRunGetsTheirOwnGiveFromTheServerThreadIfTheyAreAnOperator()
            throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        List<String> given = new ArrayList<>();
        ModLoaderAdapter adapter =
                playerGiveAdapter(new Object(), given, java.util.Set.of("player of bob"));

        // Nobody started a run, and bob is not the starter anyway: his give is queued and a task is
        // scheduled for the server thread, which applies it.
        loop.server.onMessage("bob", GrugControlWire.giveRequest("grug:test", 5));
        assertTrue(given.isEmpty(), "the network thread applies nothing");
        assertEquals(1, loop.tasks.size());

        withAdapter(adapter, loop::runTasks);

        assertEquals(List.of("player of bob x5"), given);
        assertTrue(loop.told.isEmpty());
    }

    @Test
    void aPlayerWhoIsNotAnOperatorIsToldSoAndGivenNothing() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        List<String> given = new ArrayList<>();
        ModLoaderAdapter adapter = playerGiveAdapter(new Object(), given, java.util.Set.of());

        loop.server.onMessage("bob", GrugControlWire.giveRequest("grug:test", 1));
        withAdapter(adapter, loop::runTasks);

        assertTrue(given.isEmpty());
        assertEquals(List.of("bob: You must be an operator to give yourself items."), loop.told);
    }

    @Test
    void eachSendersGiveIsCheckedAgainstThatSender() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        List<String> given = new ArrayList<>();
        ModLoaderAdapter adapter =
                playerGiveAdapter(new Object(), given, java.util.Set.of("player of carol"));

        loop.server.onMessage("bob", GrugControlWire.giveRequest("grug:test", 1));
        loop.server.onMessage("carol", GrugControlWire.giveRequest("grug:test", 2));
        withAdapter(adapter, loop::runTasks);

        assertEquals(List.of("player of carol x2"), given);
        assertEquals(1, loop.told.size());
        assertTrue(loop.told.get(0).startsWith("bob: "));
    }

    @Test
    void aGiveOfAPlayerWhoLeftBeforeItWasAppliedIsDropped() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        List<String> given = new ArrayList<>();
        ModLoaderAdapter adapter =
                playerGiveAdapter(new Object(), given, java.util.Set.of("player of bob"));

        loop.server.onMessage("bob", GrugControlWire.giveRequest("grug:test", 1));
        loop.playerPresent = false;
        withAdapter(adapter, loop::runTasks);

        assertTrue(given.isEmpty());
        assertTrue(loop.told.isEmpty());
    }

    @Test
    void aRunsOwnDrainAppliesAPlayersGiveToo() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        List<String> given = new ArrayList<>();
        ModLoaderAdapter adapter =
                playerGiveAdapter(new Object(), given, java.util.Set.of("player of bob"));

        loop.server.onMessage("bob", GrugControlWire.giveRequest("grug:test", 1));
        withAdapter(adapter, loop.server::applyClientWork);
        withAdapter(adapter, loop::runTasks);

        assertEquals(
                List.of("player of bob x1"), given, "applied once, by whichever drain came first");
    }

    @Test
    void aStartedRunTellsTheLoaderWhoStartedItOnceTheyAreJudgedAnOperator() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        ModLoaderAdapter adapter =
                playerGiveAdapter(
                        new Object(), new ArrayList<>(), java.util.Set.of("player of bob"));

        loop.server.onMessage("bob", GrugControlWire.runStart());
        loop.server.onMessage("carol", GrugControlWire.runStart());
        assertTrue(loop.runStarts.isEmpty(), "the network thread grants nothing");
        assertFalse(loop.server.hasStarter(), "and no one is the starter before the judgement");
        withAdapter(adapter, loop::runTasks);

        assertEquals(List.of("bob"), loop.runStarts, "an ignored start is not a start");
        assertEquals("bob", loop.server.starter());
        assertTrue(loop.told.isEmpty());
    }

    @Test
    void aStartFromAPlayerWhoIsNotAnOperatorIsRefusedToldAndEndedForThem() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        ModLoaderAdapter adapter =
                playerGiveAdapter(new Object(), new ArrayList<>(), java.util.Set.of());

        loop.server.onMessage("bob", GrugControlWire.runStart());
        withAdapter(adapter, loop::runTasks);

        assertFalse(loop.server.hasStarter());
        assertEquals(List.of("bob: You must be an operator to run tests."), loop.told);
        assertEquals(1, loop.ended.size(), "the client is told the run is over");
        assertEquals("bob", loop.ended.get(0));
    }

    @Test
    void aRefusedStartLeavesTheRunToTheNextOperator() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        ModLoaderAdapter adapter =
                playerGiveAdapter(
                        new Object(), new ArrayList<>(), java.util.Set.of("player of carol"));

        loop.server.onMessage("bob", GrugControlWire.runStart());
        loop.server.onMessage("carol", GrugControlWire.runStart());
        withAdapter(adapter, loop::runTasks);

        assertEquals("carol", loop.server.starter());
        assertEquals(1, loop.told.size());
        assertTrue(loop.told.get(0).startsWith("bob: "));
    }

    @Test
    void aStartFromAPlayerWhoLeftBeforeItWasJudgedIsDropped() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        ModLoaderAdapter adapter =
                playerGiveAdapter(
                        new Object(), new ArrayList<>(), java.util.Set.of("player of bob"));

        loop.server.onMessage("bob", GrugControlWire.runStart());
        loop.playerPresent = false;
        withAdapter(adapter, loop::runTasks);

        assertFalse(loop.server.hasStarter());
        assertTrue(loop.told.isEmpty());
        assertTrue(loop.runStarts.isEmpty());
    }

    @Test
    void aStartFromAPlayerWhoHasNotFinishedLoginIsIgnoredAtOnce() {
        PlayerGiveLink loop =
                new PlayerGiveLink() {
                    @Override
                    public boolean mayStartRun(Object sender) {
                        return false;
                    }
                };
        loop.server = new GrugControlServer(loop, 1000);

        loop.server.onMessage("bob", GrugControlWire.runStart());

        assertTrue(loop.tasks.isEmpty(), "nothing is queued to judge");
        assertFalse(loop.server.hasStarter());
    }

    @Test
    void aStartWithTheStarterAlreadyChosenIsIgnoredWhenJudged() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        ModLoaderAdapter adapter =
                playerGiveAdapter(
                        new Object(),
                        new ArrayList<>(),
                        java.util.Set.of("player of bob", "player of carol"));

        loop.server.onMessage("bob", GrugControlWire.runStart());
        withAdapter(adapter, loop::runTasks);
        loop.server.onMessage("carol", GrugControlWire.runStart());
        withAdapter(adapter, loop::runTasks);

        assertEquals("bob", loop.server.starter());
        assertEquals(List.of("bob"), loop.runStarts);
        assertTrue(loop.told.isEmpty(), "an ignored start is not a refusal");
        assertEquals(List.of("carol"), loop.ended, "but its client is told to end its run");
    }

    @Test
    void theStartersGrantIsMadeBeforeTheirFirstGiveIsJudged() throws Exception {
        PlayerGiveLink loop = new PlayerGiveLink();
        loop.server = new GrugControlServer(loop, 1000);
        List<String> given = new ArrayList<>();
        java.util.Set<Object> operators = new java.util.HashSet<>();
        ModLoaderAdapter adapter = playerGiveAdapter(new Object(), given, operators);
        // The grant makes the player an operator, as a CI server's does, so a give judged first
        // would be refused.
        PlayerGiveLink granting =
                new PlayerGiveLink() {
                    @Override
                    public void onRunStarted(Object starter) {
                        super.onRunStarted(starter);
                        operators.add("player of " + starter);
                    }
                };
        granting.server = new GrugControlServer(granting, 1000);

        granting.server.onMessage("bob", GrugControlWire.runStart());
        granting.server.onMessage("bob", GrugControlWire.giveRequest("grug:test", 1));
        // The runner's own drain comes first, before the scheduled tasks.
        withAdapter(adapter, granting.server::applyClientWork);

        assertEquals(List.of("player of bob x1"), given);
        assertTrue(granting.told.isEmpty());
    }

    @Test
    void theDefaultLinkGivesToNobodyButTheStarterAndStartsNothing() {
        Loopback loop = new Loopback();
        loop.server = new GrugControlServer(loop, 1000);
        assertFalse(loop.givesToSender());
        assertNull(loop.playerOfSender("bob"));
        loop.tell("bob", "ignored");
        loop.onRunStarted("bob");
        int[] ran = {0};
        loop.runOnServerThread(() -> ran[0]++);
        assertEquals(1, ran[0]);
    }
}
