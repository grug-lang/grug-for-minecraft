package net.minecraft.client;

public class Minecraft$32171470 extends Thread {
    public Minecraft$32171470(Minecraft minecraft, String string) {
        super(string);
        this.f_05607121 = minecraft;
        this.setDaemon(true);
        this.start();
    }

    @Override
    public void run() {
        while (this.f_05607121.running) {
            try {
                Thread.sleep(2147483647L);
            } catch (InterruptedException var2) {
            }
        }
    }
}
