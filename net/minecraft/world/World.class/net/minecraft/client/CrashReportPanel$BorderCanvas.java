package net.minecraft.client;

import java.awt.Canvas;
import java.awt.Dimension;

class CrashReportPanel$BorderCanvas extends Canvas {
    public CrashReportPanel$BorderCanvas(int size) {
        this.setPreferredSize(new Dimension(size, size));
        this.setMinimumSize(new Dimension(size, size));
    }
}
