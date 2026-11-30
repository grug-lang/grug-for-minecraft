package net.minecraft.client;

import net.minecraft.util.crash.CrashReport;

import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.Component;

public class MinecraftApplet$71402804 extends Minecraft {
    public MinecraftApplet$71402804(
            MinecraftApplet minecraftApplet,
            Component component,
            Canvas canvas,
            MinecraftApplet minecraftApplet2,
            int i,
            int j,
            boolean bl) {
        super(component, canvas, minecraftApplet2, i, j, bl);
        this.f_68983579 = minecraftApplet;
    }

    @Override
    public void handleCrash(CrashReport report) {
        this.f_68983579.removeAll();
        this.f_68983579.setLayout(new BorderLayout());
        this.f_68983579.add(new CrashReportPanel(report), "Center");
        this.f_68983579.validate();
    }
}
