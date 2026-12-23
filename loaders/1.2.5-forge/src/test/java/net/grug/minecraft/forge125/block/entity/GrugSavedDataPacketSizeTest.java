package net.grug.minecraft.forge125.block.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Random;

/** The game's own NBT packet field stops at 32767 compressed bytes (#3184). */
class GrugSavedDataPacketSizeTest {

    @Test
    void savedDataLargerThanAShortSurvivesTheWire() throws IOException {
        byte[] bytes = new byte[100000];
        new Random(3184).nextBytes(bytes);
        GrugSavedDataPacket sent = new GrugSavedDataPacket();
        sent.data.setByteArray("big", bytes);

        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        sent.writePacketData(new DataOutputStream(wire));
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(wire.toByteArray()));
        GrugSavedDataPacket received = new GrugSavedDataPacket();
        received.readPacketData(in);

        assertEquals(0, in.available());
        assertEquals(sent.data, received.data);
    }
}
