package net.minecraft.isom;

import java.applet.Applet;
import java.awt.BorderLayout;

public class IsomPreviewApplet extends Applet {
    private IsomPreviewCanvas canvas = new IsomPreviewCanvas();

    public IsomPreviewApplet() {
        this.setLayout(new BorderLayout());
        this.add(this.canvas, "Center");
    }

    @Override
    public void start() {
        this.canvas.start();
    }

    @Override
    public void stop() {
        this.canvas.stop();
    }
}
