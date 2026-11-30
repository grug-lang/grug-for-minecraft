package com.jcraft.jorbis;

import com.jcraft.jogg.Buffer;

class Time0 extends FuncTime {
    @Override
    void pack(Object object, Buffer buffer) {}

    @Override
    Object unpack(Info info, Buffer buffer) {
        return "";
    }

    @Override
    Object look(DspState dspState, InfoMode infoMode, Object object) {
        return "";
    }

    @Override
    void free_info(Object object) {}

    @Override
    void free_look(Object object) {}

    @Override
    int inverse(Block block, Object object, float[] fs, float[] gs) {
        return 0;
    }
}
