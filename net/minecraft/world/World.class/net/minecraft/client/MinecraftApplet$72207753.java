package net.minecraft.client;

import java.awt.Canvas;

public class MinecraftApplet$72207753 extends Canvas {
    public MinecraftApplet$72207753(MinecraftApplet minecraftApplet) {
        this.f_75896559 = minecraftApplet;
    }

    @Override
    public synchronized void addNotify() {
        super.addNotify();
        this.f_75896559.startThread();
    }

    @Override
    public synchronized void removeNotify() {
        this.f_75896559.stopThread();
        super.removeNotify();
    }
}
