package net.minecraft.network;

class Connection$62556030 extends Thread {
    Connection$62556030(Connection connection, String string) {
        super(string);
        this.f_07639014 = connection;
    }

    @Override
    public void run() {
        synchronized (Connection.LOCK) {
            Connection.WRITE_THREAD_COUNTER++;
        }

        try {
            while (Connection.m_39452111(this.f_07639014)) {
                Connection.m_58966385(this.f_07639014);
            }
        } finally {
            synchronized (Connection.LOCK) {
                Connection.WRITE_THREAD_COUNTER--;
            }
        }
    }
}
