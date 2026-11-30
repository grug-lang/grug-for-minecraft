package net.minecraft.client;

import java.applet.Applet;
import java.awt.BorderLayout;
import java.awt.Canvas;

public class MinecraftApplet extends Applet {
    private Canvas canvas;
    private Minecraft minecraft;
    private Thread thread = null;

    @Override
    public void init() {
        this.canvas = new MinecraftApplet$72207753(this);
        boolean var1 = false;
        if (this.getParameter("fullscreen") != null) {
            var1 = this.getParameter("fullscreen").equalsIgnoreCase("true");
        }

        this.minecraft =
                new MinecraftApplet$71402804(
                        this, this, this.canvas, this, this.getWidth(), this.getHeight(), var1);
        this.minecraft.hostAddress = this.getDocumentBase().getHost();
        if (this.getDocumentBase().getPort() > 0) {
            this.minecraft.hostAddress =
                    this.minecraft.hostAddress + ":" + this.getDocumentBase().getPort();
        }

        if (this.getParameter("username") != null && this.getParameter("sessionid") != null) {
            this.minecraft.session =
                    new Session(this.getParameter("username"), this.getParameter("sessionid"));
            System.out.println(
                    "Setting user: "
                            + this.minecraft.session.username
                            + ", "
                            + this.minecraft.session.id);
            if (this.getParameter("mppass") != null) {
                this.minecraft.session.password = this.getParameter("mppass");
            }
        } else {
            this.minecraft.session = new Session("Player", "");
        }

        if (this.getParameter("loadmap_user") != null && this.getParameter("loadmap_id") != null) {
            this.minecraft.loadmapUser = this.getParameter("loadmap_user");
            this.minecraft.loadmapId = Integer.parseInt(this.getParameter("loadmap_id"));
        } else if (this.getParameter("server") != null && this.getParameter("port") != null) {
            this.minecraft.setStartupServer(
                    this.getParameter("server"), Integer.parseInt(this.getParameter("port")));
        }

        this.minecraft.appletMode = true;
        this.setLayout(new BorderLayout());
        this.add(this.canvas, "Center");
        this.canvas.setFocusable(true);
        this.validate();
    }

    public void startThread() {
        if (this.thread == null) {
            this.thread = new Thread(this.minecraft, "Minecraft main thread");
            this.thread.start();
        }
    }

    @Override
    public void start() {
        if (this.minecraft != null) {
            this.minecraft.paused = false;
        }
    }

    @Override
    public void stop() {
        if (this.minecraft != null) {
            this.minecraft.paused = true;
        }
    }

    @Override
    public void destroy() {
        this.stopThread();
    }

    public void stopThread() {
        if (this.thread != null) {
            this.minecraft.stop();

            try {
                this.thread.join(10000L);
            } catch (InterruptedException var4) {
                try {
                    this.minecraft.shutdown();
                } catch (Exception var3) {
                    var3.printStackTrace();
                }
            }

            this.thread = null;
        }
    }

    public void clearMemory() {
        this.canvas = null;
        this.minecraft = null;
        this.thread = null;

        try {
            this.removeAll();
            this.validate();
        } catch (Exception var2) {
        }
    }
}
