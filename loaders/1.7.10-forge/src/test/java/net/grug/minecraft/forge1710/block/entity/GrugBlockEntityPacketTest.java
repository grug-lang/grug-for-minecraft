package net.grug.minecraft.forge1710.block.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.grug.GrugPower;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;

import org.junit.jupiter.api.Test;

import java.util.Collections;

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
        S35PacketUpdateTileEntity packet = new GrugBlockEntity().savedDataPacket(false);
        assertFalse(packet.getNbtCompound().getBoolean("GrugRedraw"));
    }
}
