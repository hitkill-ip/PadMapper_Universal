package com.padmapper.universal;

interface IGamepadService {
    void destroy() = 16777114;
    String listDevices() = 1;
    boolean start(String nameHint, String ranges, String profile) = 2;
    void stop() = 3;
    String status() = 4;
}
