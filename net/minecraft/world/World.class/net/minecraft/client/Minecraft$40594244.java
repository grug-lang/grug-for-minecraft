package net.minecraft.client;

import net.minecraft.util.crash.CrashReport;

import java.awt.Canvas;
import java.awt.Component;
import java.awt.Frame;

public final class Minecraft$40594244 extends Minecraft {
    public Minecraft$40594244(
            Component component,
            Canvas canvas,
            MinecraftApplet minecraftApplet,
            int i,
            int j,
            boolean bl,
            Frame frame) {
        super(component, canvas, minecraftApplet, i, j, bl);
        this.f_74816953 = frame;
    }

    @Override
    public void handleCrash(CrashReport report) {
        this.f_74816953.removeAll();
        this.f_74816953.add(new CrashReportPanel(report), "Center");
        this.f_74816953.validate();
    }
}
