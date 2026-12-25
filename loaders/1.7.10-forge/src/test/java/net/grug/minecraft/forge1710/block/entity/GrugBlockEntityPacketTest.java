package net.grug.minecraft.forge1710.block.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;

import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.grug.GrugPower;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * What a 1.7.10 server sends a joined client's copy of a grug block entity (#3117). No 1.7.10 leg
 * has a joined client, so the packet's contents are pinned here.
 */
class GrugBlockEntityPacketTest {

    @Test
    void descriptionPacketGivesTheClientCopyTheSavedData() {
        GrugBlockEntity server = new GrugBlockEntity();
        GrugSavedNumbers.replace(server, Collections.singletonMap("progress", 7.0));
        GrugSavedStrings.replace(server, Collections.singletonMap("owner", "grug"));
        GrugPower.load(server, 40.0);

        S35PacketUpdateTileEntity packet =
                (S35PacketUpdateTileEntity) server.getDescriptionPacket();
        assertNotNull(packet);
        NBTTagCompound nbt = packet.getNbtCompound();
        assertTrue(nbt.getBoolean("GrugRedraw"));

        GrugBlockEntity client = new GrugBlockEntity();
        GrugSavedDataSync.clientCopyCreated(client, true);
        client.readSavedData(nbt);

        assertFalse(GrugSavedDataSync.awaitingFirstData(client));
        assertEquals(Collections.singletonMap("progress", 7.0), GrugSavedNumbers.snapshot(client));
        assertEquals(Collections.singletonMap("owner", "grug"), GrugSavedStrings.snapshot(client));
        assertEquals(40.0, GrugPower.stored(client));
    }

    @Test
    void aChangeSendAsksForNoRedraw() {
        S35PacketUpdateTileEntity packet = new GrugBlockEntity().savedDataPackets(false).get(0);
        assertFalse(packet.getNbtCompound().getBoolean("GrugRedraw"));
    }

    @Test
    void onlyADescriptionPacketRedrawsTheClientCopy() {
        GrugBlockEntity server = new GrugBlockEntity();
        final int[] redraws = {0};
        GrugBlockEntity client =
                new GrugBlockEntity() {
                    @Override
                    public void redraw() {
                        redraws[0]++;
                    }
                };

        client.onDataPacket(null, server.savedDataPackets(false).get(0));
        assertEquals(0, redraws[0]);
        client.onDataPacket(null, (S35PacketUpdateTileEntity) server.getDescriptionPacket());
        assertEquals(1, redraws[0]);
    }

    /**
     * The game writes a packet's compressed NBT length as a signed short (#3184), so this runs each
     * packet through the game's own encode and decode.
     */
    @Test
    void savedDataTooLargeForOnePacketStillReachesTheClientCopy() throws IOException {
        Random random = new Random(3184);
        Map<String, String> strings = new HashMap<String, String>();
        for (int i = 0; i < 4; i++) {
            char[] text = new char[20000];
            for (int j = 0; j < text.length; j++) {
                text[j] = (char) ('!' + random.nextInt(94));
            }
            strings.put("text" + i, new String(text));
        }
        GrugBlockEntity server = new GrugBlockEntity();
        GrugSavedStrings.replace(server, strings);

        List<S35PacketUpdateTileEntity> packets = server.savedDataPackets(false);
        assertTrue(packets.size() > 1);
        assertClientCopyReceives(strings, packets);
        // The game asks for one description packet, which cannot hold this.
        assertNull(server.getDescriptionPacket());
    }

    /**
     * The game also refuses to read more than 2 MiB of NBT from a packet, however well it packs.
     */
    @Test
    void compressibleDataPastTheReadLimitStillReachesTheClientCopy() throws IOException {
        char[] text = new char[60000];
        Arrays.fill(text, 'a');
        Map<String, String> strings = new HashMap<String, String>();
        for (int i = 0; i < 20; i++) {
            strings.put("text" + i, new String(text));
        }
        GrugBlockEntity server = new GrugBlockEntity();
        GrugSavedStrings.replace(server, strings);

        assertClientCopyReceives(strings, server.savedDataPackets(false));
    }

    private static void assertClientCopyReceives(
            Map<String, String> strings, List<S35PacketUpdateTileEntity> packets)
            throws IOException {
        GrugBlockEntity client = new GrugBlockEntity();
        GrugSavedDataSync.clientCopyCreated(client, true);
        for (S35PacketUpdateTileEntity packet : packets) {
            assertTrue(GrugSavedDataSync.awaitingFirstData(client));
            PacketBuffer wire = new PacketBuffer(Unpooled.buffer());
            packet.writePacketData(wire);
            S35PacketUpdateTileEntity received = new S35PacketUpdateTileEntity();
            received.readPacketData(wire);
            assertEquals(0, wire.readableBytes());
            client.onDataPacket(null, received);
        }

        assertFalse(GrugSavedDataSync.awaitingFirstData(client));
        assertEquals(strings, GrugSavedStrings.snapshot(client));
    }
}
