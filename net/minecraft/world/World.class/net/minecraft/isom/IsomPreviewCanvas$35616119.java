package net.minecraft.isom;

class IsomPreviewCanvas$35616119 extends Thread {
    IsomPreviewCanvas$35616119(IsomPreviewCanvas isomPreviewCanvas) {
        this.f_14720528 = isomPreviewCanvas;
    }

    @Override
    public void run() {
        while (IsomPreviewCanvas.m_22540322(this.f_14720528)) {
            this.f_14720528.render();

            try {
                Thread.sleep(1L);
            } catch (Exception var2) {
            }
        }
    }
}
