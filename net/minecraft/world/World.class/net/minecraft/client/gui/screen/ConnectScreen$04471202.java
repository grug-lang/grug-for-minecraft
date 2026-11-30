package net.minecraft.client.gui.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.network.packet.HandshakePacket;

import java.net.ConnectException;
import java.net.UnknownHostException;

class ConnectScreen$04471202 extends Thread {
    ConnectScreen$04471202(ConnectScreen connectScreen, Minecraft minecraft, String string, int i) {
        this.f_42681527 = connectScreen;
        this.f_26747153 = minecraft;
        this.f_86280704 = string;
        this.f_76917871 = i;
    }

    @Override
    public void run() {
        try {
            ConnectScreen.m_48258290(
                    this.f_42681527,
                    new ClientNetworkHandler(this.f_26747153, this.f_86280704, this.f_76917871));
            if (ConnectScreen.m_64422629(this.f_42681527)) {
                return;
            }

            ConnectScreen.m_92869440(this.f_42681527)
                    .sendPacket(new HandshakePacket(this.f_26747153.session.username));
        } catch (UnknownHostException var2) {
            if (ConnectScreen.m_64422629(this.f_42681527)) {
                return;
            }

            this.f_26747153.openScreen(
                    new DisconnectedScreen(
                            "Failed to connect to the server",
                            "Unknown host '" + this.f_86280704 + "'"));
        } catch (ConnectException var3) {
            if (ConnectScreen.m_64422629(this.f_42681527)) {
                return;
            }

            this.f_26747153.openScreen(
                    new DisconnectedScreen("Failed to connect to the server", var3.getMessage()));
        } catch (Exception var4) {
            if (ConnectScreen.m_64422629(this.f_42681527)) {
                return;
            }

            var4.printStackTrace();
            this.f_26747153.openScreen(
                    new DisconnectedScreen("Failed to connect to the server", var4.toString()));
        }
    }
}
