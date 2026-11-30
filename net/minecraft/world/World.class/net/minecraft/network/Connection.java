package net.minecraft.network;

import net.minecraft.network.packet.Packet;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

public class Connection {
    public static final Object LOCK = new Object();
    public static int READ_THREAD_COUNTER;
    public static int WRITE_THREAD_COUNTER;
    private Object lock = new Object();
    private Socket socket;
    private DataInputStream input;
    private DataOutputStream output;
    private boolean open = true;
    private List readQueue = Collections.synchronizedList(new LinkedList());
    private List sendQueue = Collections.synchronizedList(new LinkedList());
    private List delayedSendQueue = Collections.synchronizedList(new LinkedList());
    private PacketHandler listener;
    private boolean closed = false;
    private Thread writer;
    private Thread reader;
    private boolean disconnected = false;
    private String disconnectReason = "";
    private int timeout = 0;
    private int sendQueueSize = 0;
    private int delay = 0;

    public Connection(Socket socket, String name, PacketHandler listener) {
        this.socket = socket;
        this.listener = listener;
        socket.setTrafficClass(24);
        this.input = new DataInputStream(socket.getInputStream());
        this.output = new DataOutputStream(socket.getOutputStream());
        this.reader = new Connection$99036743(this, name + " read thread");
        this.writer = new Connection$62556030(this, name + " write thread");
        this.reader.start();
        this.writer.start();
    }

    public void send(Packet packet) {
        if (!this.closed) {
            synchronized (this.lock) {
                this.sendQueueSize = this.sendQueueSize + packet.getSize() + 1;
                if (packet.shouldDelay) {
                    this.delayedSendQueue.add(packet);
                } else {
                    this.sendQueue.add(packet);
                }
            }
        }
    }

    private void write() {
        try {
            boolean var1 = true;
            if (!this.sendQueue.isEmpty()) {
                var1 = false;
                Packet var2;
                synchronized (this.lock) {
                    var2 = (Packet) this.sendQueue.remove(0);
                    this.sendQueueSize = this.sendQueueSize - (var2.getSize() + 1);
                }

                Packet.serialize(var2, this.output);
            }

            if ((var1 || this.delay-- <= 0) && !this.delayedSendQueue.isEmpty()) {
                var1 = false;
                Packet var10;
                synchronized (this.lock) {
                    var10 = (Packet) this.delayedSendQueue.remove(0);
                    this.sendQueueSize = this.sendQueueSize - (var10.getSize() + 1);
                }

                Packet.serialize(var10, this.output);
                this.delay = 50;
            }

            if (var1) {
                Thread.sleep(10L);
            }
        } catch (InterruptedException var8) {
        } catch (Exception var9) {
            if (!this.disconnected) {
                this.handleException(var9);
            }
        }
    }

    private void read() {
        try {
            Packet var1 = Packet.deserialize(this.input);
            if (var1 != null) {
                this.readQueue.add(var1);
            } else {
                this.close("End of stream");
            }
        } catch (Exception var2) {
            if (!this.disconnected) {
                this.handleException(var2);
            }
        }
    }

    private void handleException(Exception exception) {
        exception.printStackTrace();
        this.close("Internal exception: " + exception.toString());
    }

    public void close(String reason) {
        if (this.open) {
            this.disconnected = true;
            this.disconnectReason = reason;
            new Connection$42766668(this).start();
            this.open = false;

            try {
                this.input.close();
            } catch (Throwable var5) {
            }

            try {
                this.output.close();
            } catch (Throwable var4) {
            }

            try {
                this.socket.close();
            } catch (Throwable var3) {
            }
        }
    }

    public void tick() {
        if (this.sendQueueSize > 1048576) {
            this.close("Send buffer overflow");
        }

        if (this.readQueue.isEmpty()) {
            if (this.timeout++ == 1200) {
                this.close("Timed out");
            }
        } else {
            this.timeout = 0;
        }

        int var1 = 100;

        while (!this.readQueue.isEmpty() && var1-- >= 0) {
            Packet var2 = (Packet) this.readQueue.remove(0);
            var2.handle(this.listener);
        }

        if (this.disconnected && this.readQueue.isEmpty()) {
            this.listener.onDisconnect(this.disconnectReason);
        }
    }
}
