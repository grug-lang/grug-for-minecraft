package net.minecraft.network;

class Connection$99036743 extends Thread {
    Connection$99036743(Connection connection, String string) {
        super(string);
        this.f_60832637 = connection;
    }

    @Override
    public void run() {
        synchronized (Connection.LOCK) {
            Connection.READ_THREAD_COUNTER++;
        }

        try {
            while (Connection.m_39452111(this.f_60832637)
                    && !Connection.m_25456175(this.f_60832637)) {
                Connection.m_62816318(this.f_60832637);
            }
        } finally {
            synchronized (Connection.LOCK) {
                Connection.READ_THREAD_COUNTER--;
            }
        }
    }
}
