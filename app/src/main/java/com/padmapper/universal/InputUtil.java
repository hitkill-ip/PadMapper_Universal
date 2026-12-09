package com.padmapper.universal;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class InputUtil {
    private InputUtil() {}

    /** Eixos varridos no SCAN (inclui AXIS_GENERIC_1..16). */
    static final int[] SCAN_AXES;

    static {
        List<Integer> l = new ArrayList<>();
        int[] base = {
                MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z,
                MotionEvent.AXIS_RX, MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ,
                MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
                MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS,
                MotionEvent.AXIS_THROTTLE, MotionEvent.AXIS_RUDDER, MotionEvent.AXIS_WHEEL,
                MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y};
        for (int a : base) l.add(a);
        for (int i = 0; i < 16; i++) l.add(MotionEvent.AXIS_GENERIC_1 + i);
        SCAN_AXES = new int[l.size()];
        for (int i = 0; i < SCAN_AXES.length; i++) SCAN_AXES[i] = l.get(i);
    }

    static boolean isPadSource(int s) {
        return (s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (s & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    /** Qualquer tecla que venha de um controle (BUTTON_1..32, A/B/X/Y, DPAD, etc). */
    static boolean isScanKey(KeyEvent e) {
        if (e.getDeviceId() == -1) return false;
        int k = e.getKeyCode();
        return isPadSource(e.getSource())
                || KeyEvent.isGamepadButton(k)
                || (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT)
                || (k >= KeyEvent.KEYCODE_BUTTON_1 && k <= KeyEvent.KEYCODE_BUTTON_16 + 16);
    }

    static List<InputDevice> pads() {
        List<InputDevice> out = new ArrayList<>();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual()) continue;
            if (isPadSource(d.getSources())) out.add(d);
        }
        return out;
    }

    static InputDevice firstPad() {
        List<InputDevice> l = pads();
        return l.isEmpty() ? null : l.get(0);
    }

    static String describe(InputDevice d) {
        return String.format(Locale.US, "%s  (vid:pid %04x:%04x, id %d)",
                d.getName(), d.getVendorId(), d.getProductId(), d.getId());
    }

    /** "androidAxis:min:max;..." */
    static String rangesString(InputDevice d) {
        StringBuilder sb = new StringBuilder();
        for (InputDevice.MotionRange r : d.getMotionRanges()) {
            if ((r.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) continue;
            sb.append(r.getAxis()).append(':').append((int) r.getMin()).append(':')
                    .append((int) r.getMax()).append(';');
        }
        return sb.toString();
    }
}
