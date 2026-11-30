package net.minecraft.client.gui.screen;

class TitleScreen$LetterBlock {
    public double y;
    public double lastY;
    public double deltaY;

    public TitleScreen$LetterBlock(TitleScreen titleScreen, int y, int x) {
        this.f_20633361 = titleScreen;
        this.y = this.lastY = 10 + x + TitleScreen.m_33193980().nextDouble() * 32.0 + y;
    }

    public void tick() {
        this.lastY = this.y;
        if (this.y > 0.0) {
            this.deltaY -= 0.6;
        }

        this.y = this.y + this.deltaY;
        this.deltaY *= 0.9;
        if (this.y < 0.0) {
            this.y = 0.0;
            this.deltaY = 0.0;
        }
    }
}
