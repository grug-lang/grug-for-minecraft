package net.minecraft.client;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public final class Minecraft$35989700 extends WindowAdapter {
    public Minecraft$35989700(Minecraft minecraft, Thread thread) {
        this.f_21856592 = minecraft;
        this.f_20288307 = thread;
    }

    @Override
    public void windowClosing(WindowEvent windowEvent) {
        this.f_21856592.stop();

        try {
            this.f_20288307.join();
        } catch (InterruptedException var3) {
            var3.printStackTrace();
        }

        System.exit(0);
    }
}
