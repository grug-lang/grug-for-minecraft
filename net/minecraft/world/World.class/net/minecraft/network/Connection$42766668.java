package net.minecraft.network;

class Connection$42766668 extends Thread {
    Connection$42766668(Connection connection) {
        this.f_50445497 = connection;
    }

    @Override
    public void run() {
        try {
            Thread.sleep(5000L);
            if (Connection.m_65068072(this.f_50445497).isAlive()) {
                try {
                    Connection.m_65068072(this.f_50445497).stop();
                } catch (Throwable var3) {
                }
            }

            if (Connection.m_27421435(this.f_50445497).isAlive()) {
                try {
                    Connection.m_27421435(this.f_50445497).stop();
                } catch (Throwable var2) {
                }
            }
        } catch (InterruptedException var4) {
            var4.printStackTrace();
        }
    }
}
