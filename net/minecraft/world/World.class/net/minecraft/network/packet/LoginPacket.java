package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class LoginPacket extends Packet {
    public int gameVersion;
    public String username;
    public String password;

    public LoginPacket() {}

    public LoginPacket(String username, String password, int gameVersion) {
        this.username = username;
        this.password = password;
        this.gameVersion = gameVersion;
    }

    @Override
    public void read(DataInputStream input) {
        this.gameVersion = input.readInt();
        this.username = input.readUTF();
        this.password = input.readUTF();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.gameVersion);
        output.writeUTF(this.username);
        output.writeUTF(this.password);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleLogin(this);
    }

    @Override
    public int getSize() {
        return 4 + this.username.length() + this.password.length() + 4;
    }
}
